package com.music.bitchord.data.tidal

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.sources.SourceRegistry
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/**
 * The pool of hifi-api instances behind the Tidal Hi-Fi source: the
 * primary URL first, then live community instances.
 *
 * Instances are volunteers' servers and rotate regularly, so nothing here is
 * trusted until probed from this device: [endpoints] health-checks on a
 * cached pass and the source walks whatever answered.
 */
object TidalInstances {

    private const val TAG = "BitChord"

    @Serializable
    data class Entry(val url: String, val label: String = "", val verified: Boolean = false)

    /** Bundled fallback endpoints for Tracks and hifi-api v2 protocols. */
    val BUNDLED = listOf(
        Entry("https://tracks.monochrome.st", "Monochrome Tracks", verified = true),
        Entry("https://api.monochrome.tf", "Monochrome (official)"),
        Entry("https://wolf.qqdl.site", "Lucida / QQDL"),
        Entry("https://maus.qqdl.site", "Lucida / QQDL"),
        Entry("https://vogel.qqdl.site", "Lucida / QQDL"),
        Entry("https://katze.qqdl.site", "Lucida / QQDL"),
        Entry("https://hund.qqdl.site", "Lucida / QQDL"),
        Entry("https://tidal.kinoplus.online", "Kinoplus"),
    )

    private const val FILE = "bitchord_tidal"
    private const val KEY_PUBLIC_JSON = "tidal_public_json"
    private const val KEY_LAST_FETCH = "tidal_last_fetch"
    private const val KEY_AUTO_UPDATE = "tidal_auto_update"

    private const val HEALTH_TTL_MS = 30 * 60 * 1000L

    private lateinit var prefs: SharedPreferences

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var known = BUNDLED

    private val _autoUpdate = MutableStateFlow(true)
    val autoUpdate: StateFlow<Boolean> = _autoUpdate.asStateFlow()

    /** Last known reachability per instance URL; null means never probed. */
    private val _health = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val health: StateFlow<Map<String, Boolean>> = _health.asStateFlow()

    private var healthAt = 0L
    private val lock = Any()

    /** Test hook: overrides the candidate pool when non-null. */
    internal var endpointsOverride: List<Entry>? = null

    @Synchronized
    fun init(context: Context) {
        if (this::prefs.isInitialized) return
        prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        _autoUpdate.value = prefs.getBoolean(KEY_AUTO_UPDATE, true)
        val cached = prefs.getString(KEY_PUBLIC_JSON, null)?.let(TidalServerList::decode)
        known = cached ?: BUNDLED
        // Never hold up startup or the playback resolver for a network request.
        scope.launch {
            var lastSuccess = if (cached == null) 0L else prefs.getLong(KEY_LAST_FETCH, 0L)
            TidalServerList.watch(autoUpdate, AppSettings.streamingAvailable, SourceRegistry.configs, { lastSuccess }) {
                val updated = refresh()
                if (updated != null) lastSuccess = updated
                updated != null
            }
        }
    }

    @Synchronized
    fun setAutoUpdate(value: Boolean) {
        _autoUpdate.value = value
        if (this::prefs.isInitialized) prefs.edit().putBoolean(KEY_AUTO_UPDATE, value).apply()
    }

    @Synchronized
    internal fun resetForTests() {
        endpointsOverride = null
        synchronized(lock) {
            _health.value = emptyMap()
            healthAt = 0L
        }
    }

    /** Keep serving the last usable list while offline, disabled or refreshing. */
    fun public(): List<Entry> = endpointsOverride ?: known

    private suspend fun refresh(): Long? {
        val fetched = try {
            TidalServerList.fetch()
        } catch (_: IOException) {
            null
        }
        currentCoroutineContext().ensureActive()
        if (fetched == null) {
            TrackLog.d(TAG, "Tidal server list unavailable, keeping ${known.size} known")
            return null
        }
        val raw = TidalServerList.encode(fetched)
        synchronized(this) {
            if (!TidalServerList.enabled(autoUpdate.value, AppSettings.streamingAvailable.value, SourceRegistry.configs.value)) {
                return null
            }
            val now = System.currentTimeMillis()
            prefs.edit().putString(KEY_PUBLIC_JSON, raw).putLong(KEY_LAST_FETCH, now).apply()
            if (known != fetched) {
                known = fetched
                synchronized(lock) {
                    _health.value = emptyMap()
                    healthAt = 0L
                }
            }
            return now
        }
    }

    private fun buildPool(primaryRaw: String): List<String> {
        val primary = TidalApi.normalize(primaryRaw)
        return (listOfNotNull(primary) + public().mapNotNull { TidalApi.normalize(it.url) }).distinct()
    }

    /**
     * Endpoints to try, in order: the primary URL first, then the public
     * pool minus the primary. Unreachable instances are filtered by a cached
     * health pass so a dead volunteer doesn't cost a timeout per track.
     */
    suspend fun endpoints(primaryRaw: String): List<String> {
        val pool = buildPool(primaryRaw)
        if (pool.size <= 1) return pool
        return probeAll(pool).filter { it.second }.map { it.first }
            .takeIf { it.isNotEmpty() } ?: pool
    }

    /**
     * Probes [primaryRaw] and its failover pool in parallel and returns the
     * first live endpoint, or null when every candidate is unreachable.
     */
    suspend fun firstLiveEndpoint(primaryRaw: String): String? {
        val pool = buildPool(primaryRaw)
        if (pool.isEmpty()) return null
        return probeAll(pool).firstOrNull { it.second }?.first
    }

    private suspend fun probeAll(urls: List<String>): List<Pair<String, Boolean>> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            synchronized(lock) {
                if (now - healthAt < HEALTH_TTL_MS && _health.value.keys.containsAll(urls)) {
                    return@withContext urls.map { it to (_health.value[it] ?: false) }
                }
            }
            val results = urls.map { url ->
                async {
                    val ok = runCatching { TidalApi.isLive(url) }.getOrDefault(false)
                    url to ok
                }
            }.awaitAll()
            synchronized(lock) {
                _health.value = _health.value + results.toMap()
                healthAt = now
            }
            TrackLog.d(TAG, "tidal health: ${results.count { it.second }} of ${results.size} instances live")
            results
        }
}
