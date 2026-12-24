package com.music.bitchord.auth

import android.content.Context
import android.content.SharedPreferences

/** Accounts and integration secrets share one device-local store. See [EncryptedPrefs]. */
class AuthStore internal constructor(private val prefs: SharedPreferences) {

    constructor(context: Context) : this(
        EncryptedPrefs.open(context.applicationContext, "bitchord_auth", "bitchord_auth_plain"),
    )

    private val sessionLock = Any()

    @Volatile
    private var cachedSessions: List<GoogleAccountSession>? = null

    val cookie: String?
        get() = prefs.getString(KEY_COOKIE, null)

    /**
     * The durable account registry. Credentials remain in this encrypted store;
     * the old single-cookie entry is migrated lazily so an update never logs a
     * listener out.
     */
    var sessions: List<GoogleAccountSession>
        get() {
            cachedSessions?.let { return it }
            return synchronized(sessionLock) {
                cachedSessions?.let { return it }
                val saved = sessionsFromJson(prefs.getString(KEY_SESSIONS, null))
                if (saved.isNotEmpty()) {
                    cachedSessions = saved
                    return saved
                }
                val legacy = cookie ?: return emptyList<GoogleAccountSession>().also {
                    cachedSessions = it
                }
                val profile = YouTubeProfile(
                    profileId = profileId(channelPageId, channelDataSyncId, channelName ?: "Personal"),
                    name = channelName ?: "Personal",
                    pageId = channelPageId,
                    dataSyncId = channelDataSyncId,
                    authUser = channelAuthUser,
                    isBrandAccount = channelPageId != null,
                )
                val migrated = listOf(
                    GoogleAccountSession(
                        accountId = sessionId(legacy, channelDataSyncId),
                        cookie = legacy,
                        profiles = listOf(profile),
                        activeProfileId = profile.profileId,
                    ),
                )
                replaceSessionsLocked(migrated)
                migrated
            }
        }
        set(value) = replaceSessions(value)

    val activeAccountId: String?
        get() = prefs.getString(KEY_ACTIVE_ACCOUNT, null)

    val activeProfileId: String?
        get() = prefs.getString(KEY_ACTIVE_PROFILE, null)

    val activeSession: GoogleAccountSession?
        get() {
            val all = sessions
            val activeId = activeAccountId
            return all.firstOrNull { it.accountId == activeId } ?: all.firstOrNull()
        }

    fun replaceSessions(value: List<GoogleAccountSession>) {
        synchronized(sessionLock) {
            replaceSessionsLocked(value)
        }
    }

    private fun replaceSessionsLocked(value: List<GoogleAccountSession>, active: GoogleAccountSession? = null) {
        val snapshot = value.toList()
        val edit = prefs.edit().putString(KEY_SESSIONS, snapshot.toJson())
        if (active != null) edit.activate(active)
        cachedSessions = snapshot
        edit.apply()
    }

    fun upsertSession(session: GoogleAccountSession, activate: Boolean = true) {
        synchronized(sessionLock) {
            val existing = sessions
            val index = existing.indexOfFirst { it.accountId == session.accountId }
            val next = if (index >= 0) {
                existing.toMutableList().also { it[index] = session }
            } else {
                existing + session
            }
            replaceSessionsLocked(next, if (activate) session else null)
        }
    }

    /** Bring old installs' playback cookie and selected profile in sync at startup. */
    internal fun restoreActiveSession(): GoogleAccountSession? = synchronized(sessionLock) {
        val session = activeSession ?: return@synchronized null
        if (activeAccountId != session.accountId || activeProfileId != session.activeProfileId || cookie != session.cookie) {
            prefs.edit().activate(session).apply()
        }
        session
    }

    private fun SharedPreferences.Editor.activate(session: GoogleAccountSession) = removeChannel()
        .putString(KEY_COOKIE, session.cookie)
        .putString(KEY_ACTIVE_ACCOUNT, session.accountId)
        .putString(KEY_ACTIVE_PROFILE, session.activeProfileId)

    fun removeAccount(accountId: String): GoogleAccountSession? = synchronized(sessionLock) {
        val current = activeSession
        val remaining = sessions.filterNot { it.accountId == accountId }
        if (remaining.size == sessions.size) return@synchronized current
        val removedActive = current?.accountId == accountId
        val fallback = if (removedActive) remaining.firstOrNull() else current
        // All identity fields change together, including the legacy cookie
        // that older installations use to bootstrap their first session.
        val edit = prefs.edit()
        if (remaining.isEmpty()) edit.remove(KEY_SESSIONS)
        else edit.putString(KEY_SESSIONS, remaining.toJson())
        if (removedActive) {
            if (fallback == null) edit.clearGoogleIdentity() else edit.activate(fallback)
        }
        edit.apply()
        cachedSessions = remaining
        BrowserSession.clearGoogleCookies()
        fallback
    }

    val isSignedIn: Boolean
        get() = activeSession?.cookie?.let { hasApiSid(it) } == true

    /** The Discord account's bearer token. See DiscordRPC for why a user token. */
    var discordToken: String?
        get() = prefs.getString(KEY_DISCORD_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_DISCORD_TOKEN, value).apply()

    /**
     * The WebDAV server password. Encrypted like every other credential here:
     * a backup export carries the server URL and username in plain prefs, but
     * never this.
     */
    var webdavPassword: String?
        get() = prefs.getString(KEY_WEBDAV_PASSWORD, null)
        set(value) = prefs.edit().putString(KEY_WEBDAV_PASSWORD, value).apply()

    /**
     * The SMB share password. Encrypted like every other credential here:
     * exports carry the server, share and username in plain prefs, but never
     * this.
     */
    var smbPassword: String?
        get() = prefs.getString(KEY_SMB_PASSWORD, null)
        set(value) = prefs.edit().putString(KEY_SMB_PASSWORD, value).apply()

    /**
     * A service credential the settings own: a scrobbler session key, the
     * Spotify cookie, an API key. Kept here rather than in the plain settings
     * file because that file is in Android's cloud backup and device transfer,
     * and this store is excluded from both.
     */
    fun secret(name: String): String? = prefs.getString(SECRET_PREFIX + name, null)

    /** Legacy settings can be retired only after the protected copy is durable. */
    internal fun migrateSecret(name: String, value: String): Boolean {
        val key = SECRET_PREFIX + name
        return try {
            prefs.edit().putString(key, value).commit() && prefs.getString(key, null) == value
        } catch (_: SecurityException) {
            // Keep the existing copy for another attempt on the next launch.
            false
        }
    }

    /** Stores [value] under [name]; null or empty forgets it. */
    fun setSecret(name: String, value: String?) {
        val edit = prefs.edit()
        if (value.isNullOrEmpty()) edit.remove(SECRET_PREFIX + name) else edit.putString(SECRET_PREFIX + name, value)
        edit.apply()
    }

    /**
     * The channel the listener chose to act as, if they chose one.
     *
     * Stored beside the cookie rather than in the plain settings because it is
     * only meaningful with that cookie and must not outlive it: a `dataSyncId`
     * from one login, replayed under another, is answered with 401 on every
     * request. [signOut] and [onNewSession] both clear it for that reason.
     *
     * A null [channelPageId] with a [channelDataSyncId] set is a real state,
     * not an absent one — it is the account's own channel, deliberately chosen
     * over a brand channel the web player would otherwise default to.
     */
    val channelPageId: String? get() = prefs.getString(KEY_CHANNEL_PAGE_ID, null)
    val channelDataSyncId: String? get() = prefs.getString(KEY_CHANNEL_DATASYNC_ID, null)

    /** The chosen channel's display name, for the settings row. */
    val channelName: String? get() = prefs.getString(KEY_CHANNEL_NAME, null)

    /** Which Google account in the jar it belongs to; null means "as the shell says". */
    val channelAuthUser: String? get() = prefs.getString(KEY_CHANNEL_AUTH_USER, null)

    fun selectChannel(
        pageId: String?,
        dataSyncId: String?,
        name: String?,
        authUser: String? = null,
    ) = prefs.edit()
        .putString(KEY_CHANNEL_PAGE_ID, pageId)
        .putString(KEY_CHANNEL_DATASYNC_ID, dataSyncId)
        .putString(KEY_CHANNEL_NAME, name)
        .putString(KEY_CHANNEL_AUTH_USER, authUser)
        .apply()

    /**
     * The chosen channel's name, once something knows it.
     *
     * Separate from [selectChannel] because the two are learned at different
     * times: a channel picked in the in-app browser is identified by ids the
     * moment it is picked, and named only after the next account fetch comes
     * back to say what it is called.
     */
    fun setChannelName(name: String?) =
        prefs.edit().putString(KEY_CHANNEL_NAME, name).apply()

    /** Back to whichever channel YouTube Music serves by default. */
    fun clearChannel() = prefs.edit().removeChannel().apply()

    private fun SharedPreferences.Editor.removeChannel() = this
        .remove(KEY_CHANNEL_PAGE_ID)
        .remove(KEY_CHANNEL_DATASYNC_ID)
        .remove(KEY_CHANNEL_NAME)
        .remove(KEY_CHANNEL_AUTH_USER)

    private fun SharedPreferences.Editor.clearGoogleIdentity() = removeChannel()
        .remove(KEY_COOKIE)
        .remove(KEY_ACTIVE_ACCOUNT)
        .remove(KEY_ACTIVE_PROFILE)

    /**
     * A fresh login lands here. The cookie is new, so any channel chosen under
     * the old one names an identity this session cannot act as.
     */
    fun onNewSession(cookie: String) {
        synchronized(sessionLock) {
            prefs.edit().removeChannel().putString(KEY_COOKIE, cookie).apply()
            cachedSessions = null
        }
    }

    /**
     * Signs out of YouTube Music only — the Discord login is a separate account.
     */
    fun signOut() {
        synchronized(sessionLock) {
            cachedSessions = emptyList()
            prefs.edit().clearGoogleIdentity().remove(KEY_SESSIONS).apply()
        }
        // The in-app browser keeps its own copy of the Google login, and a
        // sign-out that leaves it in place is not one: the next sign-in is
        // waved straight through as the account just signed out of, with no
        // opportunity to choose another. See [BrowserSession].
        BrowserSession.clearGoogleCookies()
    }

    companion object {
        /**
         * Whether a cookie header carries a secret Innertube requests can be
         * signed with.
         *
         * Matched on the cookie *name*, which reads as pedantry and is not. The
         * test used to be `cookie.contains("SAPISID")`, and `__Secure-3PAPISID`
         * contains "SAPISID" — so a jar holding only the `__Secure-` forms, which
         * is what a partitioned-cookie login produces, passed a check for a
         * cookie it did not have. The app then declared itself signed in and made
         * every request unsigned, which Google answers as a stranger. Library
         * reads degraded quietly and history was never written at all.
         */
        fun hasApiSid(cookieHeader: String): Boolean =
            cookieHeader.split(';').any { entry ->
                val name = entry.substringBefore('=').trim()
                val value = entry.substringAfter('=', "").trim()
                name in API_SID_NAMES && value.isNotEmpty()
            }

        private val API_SID_NAMES =
            setOf("SAPISID", "__Secure-3PAPISID", "__Secure-1PAPISID")

        private const val SECRET_PREFIX = "secret_"
        private const val KEY_COOKIE = "cookie"
        private const val KEY_SESSIONS = "google_account_sessions_v2"
        private const val KEY_ACTIVE_ACCOUNT = "active_google_account_id_v2"
        private const val KEY_ACTIVE_PROFILE = "active_youtube_profile_id_v2"
        private const val KEY_CHANNEL_PAGE_ID = "channel_page_id"
        private const val KEY_CHANNEL_DATASYNC_ID = "channel_datasync_id"
        private const val KEY_CHANNEL_NAME = "channel_name"
        private const val KEY_CHANNEL_AUTH_USER = "channel_auth_user"
        private const val KEY_DISCORD_TOKEN = "discord_token"
        private const val KEY_WEBDAV_PASSWORD = "webdav_password"
        private const val KEY_SMB_PASSWORD = "smb_password"
    }
}
