package com.music.bitchord.playback.audio

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class DirectAudioProbeCacheTest {

    @Before
    fun clearBefore() {
        DirectAudioProbe.invalidate()
    }

    @After
    fun clearAfter() {
        DirectAudioProbe.invalidate()
    }

    private fun sampleSupport(rate: Int) = DirectAudioProbe.DirectSupport(
        isDirectSupported = true,
        isOffloadSupported = false,
        supportsFloat = true,
        supportsPcm24 = false,
        supportsPcm16 = true,
        description = "Direct @ $rate Hz",
    )

    @Test
    fun `reuses cached probe result within TTL for matching key`() {
        val probes = AtomicInteger(0)
        val key = DirectAudioProbe.ProbeCacheKey(
            managerId = 1,
            deviceId = 7,
            deviceType = 22,
            sampleRateHz = 48_000,
            channelCount = 2,
        )
        val expected = sampleSupport(48_000)

        val first = DirectAudioProbe.probeDirectSupportCached(key, nowMs = 1_000L) {
            probes.incrementAndGet()
            expected
        }
        val second = DirectAudioProbe.probeDirectSupportCached(key, nowMs = 2_500L) {
            probes.incrementAndGet()
            sampleSupport(48_000)
        }

        assertEquals(1, probes.get())
        assertSame(expected, first)
        assertSame(expected, second)
    }

    @Test
    fun `separates cache entries by sample rate and device and refreshes after TTL`() {
        val probes = AtomicInteger(0)
        val key48 = DirectAudioProbe.ProbeCacheKey(1, 7, 22, 48_000, 2)
        val key96 = DirectAudioProbe.ProbeCacheKey(1, 7, 22, 96_000, 2)

        DirectAudioProbe.probeDirectSupportCached(key48, nowMs = 1_000L, ttlMs = 3_000L) {
            probes.incrementAndGet()
            sampleSupport(48_000)
        }
        DirectAudioProbe.probeDirectSupportCached(key96, nowMs = 1_050L, ttlMs = 3_000L) {
            probes.incrementAndGet()
            sampleSupport(96_000)
        }
        assertEquals(2, probes.get())

        val refreshed = DirectAudioProbe.probeDirectSupportCached(key48, nowMs = 4_000L, ttlMs = 3_000L) {
            probes.incrementAndGet()
            sampleSupport(48_000)
        }
        assertEquals(3, probes.get())
        assertEquals("Direct @ 48000 Hz", refreshed.description)
    }

    @Test
    fun `invalidate clears entries and ignores in-flight probe from stale generation`() {
        val key = DirectAudioProbe.ProbeCacheKey(1, 7, 22, 48_000, 2)
        val stale = sampleSupport(44_100)
        val fresh = sampleSupport(48_000)

        DirectAudioProbe.probeDirectSupportCached(key, nowMs = 1_000L) {
            // Simulate device disconnect/invalidate happening while IPC probe is in flight.
            DirectAudioProbe.invalidate()
            stale
        }

        val probes = AtomicInteger(0)
        val result = DirectAudioProbe.probeDirectSupportCached(key, nowMs = 1_010L) {
            probes.incrementAndGet()
            fresh
        }

        assertEquals(1, probes.get())
        assertSame(fresh, result)
    }
}
