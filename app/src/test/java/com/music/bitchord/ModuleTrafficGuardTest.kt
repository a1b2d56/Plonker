package com.music.bitchord

import com.music.bitchord.data.sources.module.ModuleTrafficGuard
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

class ModuleTrafficGuardTest {

    @After
    fun tearDown() {
        ModuleTrafficGuard.clear()
    }

    @Test
    fun `parses numeric Retry-After seconds clamped to bounds`() {
        val now = 1_700_000_000_000L
        assertEquals(60_000L, ModuleTrafficGuard.parseRetryAfterMs(null, now))
        assertEquals(60_000L, ModuleTrafficGuard.parseRetryAfterMs("   ", now))
        assertEquals(60_000L, ModuleTrafficGuard.parseRetryAfterMs("invalid", now))
        assertEquals(1_000L, ModuleTrafficGuard.parseRetryAfterMs("0", now))
        assertEquals(1_000L, ModuleTrafficGuard.parseRetryAfterMs("-5", now))
        assertEquals(12_000L, ModuleTrafficGuard.parseRetryAfterMs(" 12 ", now))
        assertEquals(86_400_000L, ModuleTrafficGuard.parseRetryAfterMs("999999", now))
    }

    @Test
    fun `parses RFC-1123 Retry-After dates clamped to bounds`() {
        val now = 1_700_000_000_000L
        val format = DateTimeFormatter.RFC_1123_DATE_TIME
        val in30s = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now + 30_000L), ZoneOffset.UTC).format(format)
        val inPast = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now - 10_000L), ZoneOffset.UTC).format(format)
        val inTwoDays = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now + 172_800_000L), ZoneOffset.UTC).format(format)

        assertEquals(30_000L, ModuleTrafficGuard.parseRetryAfterMs(in30s, now))
        assertEquals(1_000L, ModuleTrafficGuard.parseRetryAfterMs(inPast, now))
        assertEquals(86_400_000L, ModuleTrafficGuard.parseRetryAfterMs(inTwoDays, now))
    }

    @Test
    fun `cooldown is scoped per module and lowercased host and expires`() {
        val now = 1_000_000L
        ModuleTrafficGuard.recordResponse("mod-a", "API.Example.com", 429, "10", now)

        assertTrue(ModuleTrafficGuard.isCooling("mod-a", "api.example.com", now + 9_999L))
        assertFalse(ModuleTrafficGuard.isCooling("mod-b", "api.example.com", now + 1_000L))
        assertFalse(ModuleTrafficGuard.isCooling("mod-a", "other.example.com", now + 1_000L))
        assertFalse(ModuleTrafficGuard.isCooling("mod-a", "api.example.com", now + 10_000L))
    }

    @Test
    fun `non-429 responses do not start cooldown and shorter 429 does not shrink existing deadline`() {
        val now = 1_000_000L
        ModuleTrafficGuard.recordResponse("mod-a", "api.example.com", 200, "120", now)
        assertFalse(ModuleTrafficGuard.isCooling("mod-a", "api.example.com", now))

        ModuleTrafficGuard.recordResponse("mod-a", "api.example.com", 429, "60", now)
        ModuleTrafficGuard.recordResponse("mod-a", "api.example.com", 429, "5", now)
        assertTrue(ModuleTrafficGuard.isCooling("mod-a", "api.example.com", now + 59_000L))
    }

    @Test
    fun `caps stored cooldown entries and evicts expired entries first`() {
        val now = 1_000_000L
        ModuleTrafficGuard.recordResponse("mod-a", "expired.example.com", 429, "1", now)
        for (i in 1..256) {
            ModuleTrafficGuard.recordResponse("mod-a", "host-$i.example.com", 429, "60", now + 2_000L)
        }
        assertFalse(ModuleTrafficGuard.isCooling("mod-a", "expired.example.com", now + 2_000L))
        assertTrue(ModuleTrafficGuard.isCooling("mod-a", "host-1.example.com", now + 2_000L))
        assertTrue(ModuleTrafficGuard.isCooling("mod-a", "host-256.example.com", now + 2_000L))
    }

    @Test
    fun `detects HTTPS to HTTP redirect downgrades while allowing upgrades and same-scheme redirects`() {
        val httpsUrl = "https://api.example.com/v1/search".toHttpUrl()
        val httpUrl = "http://api.example.com/v1/search".toHttpUrl()

        assertTrue(ModuleTrafficGuard.isHttpsDowngradeRedirect(httpsUrl, 302, "http://cdn.example.com/file"))
        assertTrue(ModuleTrafficGuard.isHttpsDowngradeRedirect(httpsUrl, 301, "HTTP://cdn.example.com/file"))
        assertTrue(ModuleTrafficGuard.isHttpsDowngradeRedirect(httpsUrl, 307, "//cdn.example.com/file".let { "http:$it" }))
        assertFalse(ModuleTrafficGuard.isHttpsDowngradeRedirect(httpsUrl, 302, "https://cdn.example.com/file"))
        assertFalse(ModuleTrafficGuard.isHttpsDowngradeRedirect(httpsUrl, 302, "/v2/search"))
        assertFalse(ModuleTrafficGuard.isHttpsDowngradeRedirect(httpsUrl, 200, "http://cdn.example.com/file"))
        assertFalse(ModuleTrafficGuard.isHttpsDowngradeRedirect(httpUrl, 302, "https://cdn.example.com/file"))
        assertFalse(ModuleTrafficGuard.isHttpsDowngradeRedirect(httpsUrl, 302, null))
    }
}
