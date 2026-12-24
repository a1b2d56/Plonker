package com.music.bitchord

import android.content.SharedPreferences
import com.music.bitchord.auth.AuthStore
import com.music.bitchord.auth.GoogleAccountSession
import com.music.bitchord.auth.SessionPreferences
import com.music.bitchord.auth.YouTubeProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthStoreCacheTest {

    private class CountingPrefs : SharedPreferences {
        private val values = mutableMapOf<String, Any?>()
        var sessionsReadCount = 0
        var writes = 0

        override fun getAll(): MutableMap<String, *> = values.toMutableMap()

        override fun getString(key: String?, defValue: String?): String? {
            if (key == "google_account_sessions_v2") sessionsReadCount++
            return (values[key] as? String) ?: defValue
        }

        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String?, defValue: Int): Int = (values[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (values[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (values[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (values[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = values.containsKey(key)

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?) = apply {
                if (key != null) pending[key] = value
            }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = this
            override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
            override fun remove(key: String?) = apply { if (key != null) pending[key] = null }
            override fun clear() = apply { clearAll = true }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                writes++
                if (clearAll) values.clear()
                pending.forEach { (k, v) -> if (v == null) values.remove(k) else values[k] = v }
                pending.clear()
                clearAll = false
            }
        }

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }

    @Test
    fun `sessions are parsed once and updated in memory without rereading prefs`() {
        val prefs = CountingPrefs()
        val store = AuthStore(prefs)

        val sessionA = GoogleAccountSession(
            accountId = "acct-a",
            cookie = "SAPISID=secret1; SID=s1",
            profiles = listOf(YouTubeProfile("p1", "Personal")),
            activeProfileId = "p1",
        )
        store.upsertSession(sessionA)

        // Fresh AuthStore reading existing persisted JSON should decode prefs only once across repeated accesses.
        val reloaded = AuthStore(prefs)
        val baselineReads = prefs.sessionsReadCount
        assertEquals(1, reloaded.sessions.size)
        assertEquals("acct-a", reloaded.activeSession?.accountId)
        assertTrue(reloaded.isSignedIn)
        assertEquals(1, reloaded.sessions.size)
        assertEquals(baselineReads + 1, prefs.sessionsReadCount)

        // Updates keep cache coherent without reading JSON back from prefs.
        val sessionB = GoogleAccountSession(
            accountId = "acct-b",
            cookie = "SAPISID=secret2; SID=s2",
            profiles = listOf(YouTubeProfile("p2", "Brand")),
            activeProfileId = "p2",
        )
        reloaded.selectChannel("old-page", "old-channel", "Previous")
        val writes = prefs.writes
        reloaded.upsertSession(sessionB)
        assertEquals(writes + 1, prefs.writes)
        assertEquals(sessionB.cookie, reloaded.cookie)
        assertEquals(sessionB.activeProfileId, reloaded.activeProfileId)
        assertNull(reloaded.channelDataSyncId)
        assertNull(reloaded.channelPageId)
        assertNull(reloaded.channelName)
        assertEquals(2, reloaded.sessions.size)
        assertEquals("acct-b", reloaded.activeSession?.accountId)
        assertEquals(baselineReads + 1, prefs.sessionsReadCount)
    }

    @Test
    fun `onNewSession migrates legacy cookie even after empty sessions read`() {
        val prefs = CountingPrefs()
        val store = AuthStore(prefs)

        assertTrue(store.sessions.isEmpty())
        store.onNewSession("SAPISID=migrated; SID=1")

        assertEquals(1, store.sessions.size)
        assertTrue(store.isSignedIn)
    }

    @Test
    fun `session only writes never persist new values or acknowledge a durable migration`() {
        val legacy = CountingPrefs()
        val store = AuthStore(SessionPreferences(legacy))
        store.setSecret("service", "temporary")
        assertEquals("temporary", store.secret("service"))
        assertFalse(store.migrateSecret("another", "existing"))
        assertTrue(legacy.all.isEmpty())
        assertNull(AuthStore(SessionPreferences(legacy)).secret("service"))
    }

    @Test
    fun `session only edits retire replaced and removed values without touching other services`() {
        val legacy = CountingPrefs()
        legacy.edit().putString("first", "old").putString("second", "old").putString("third", "keep").apply()
        val memory = SessionPreferences(legacy)
        memory.edit().putString("first", "new").remove("second").apply()
        assertEquals("new", memory.getString("first", null))
        assertFalse(memory.contains("second"))
        assertEquals(mapOf("third" to "keep"), legacy.all)
    }
}
