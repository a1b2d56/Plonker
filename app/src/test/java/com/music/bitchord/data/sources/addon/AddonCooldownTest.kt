package com.music.bitchord.data.sources.addon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AddonCooldownTest {
    private var now = 0L
    private val cooldown = AddonCooldown { now }

    @Test fun longCooldownSurvivesFailoverAndShorterSiblingResponses() {
        cooldown.record("45", 0)
        assertThrows(AddonUnavailable::class.java) { cooldown.waitMs(AddonCooldown.MAX_WAIT_MS) }
        now = 5_000
        cooldown.record("1", 0)
        assertThrows(AddonUnavailable::class.java) { cooldown.waitMs(AddonCooldown.MAX_WAIT_MS) }
        now = 43_000
        assertEquals(2_000L, cooldown.waitMs(8_000))
        now = 45_000
        assertEquals(0L, cooldown.waitMs(8_000))
    }

    @Test fun concurrentExtensionRespectsRemainingCallBudget() {
        cooldown.record("5", 0)
        val waited = cooldown.waitMs(8_000)
        now = 4_000
        cooldown.record("6", 1)
        now = waited
        assertThrows(AddonUnavailable::class.java) { cooldown.waitMs(8_000 - waited) }
        cooldown.clear()
        assertEquals(0L, cooldown.waitMs(0))
    }

    @Test fun acceptsServerDatesFractionsAndBoundedFallbacks() {
        assertEquals(10_000L, AddonCooldown.retryDelayMs("Thu, 01 Jan 1970 00:00:10 GMT", 0, 0))
        assertEquals(1_500L, AddonCooldown.retryDelayMs("1.5", 0))
        assertEquals(500L, AddonCooldown.retryDelayMs(null, 0))
        assertEquals(1_000L, AddonCooldown.retryDelayMs("bad, date", 1))
        assertEquals(60_000L, AddonCooldown.retryDelayMs("999999999", 1))
    }
}
