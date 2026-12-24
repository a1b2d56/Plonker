package com.music.bitchord.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerCoverTest {
    @Test
    fun videoHandsOffToItsStillBeforeTheEdgesSeparate() {
        assertEquals(0f, PlayerCoverKind.Video.flightAlpha(1f))
        assertEquals(0.5f, PlayerCoverKind.Video.flightAlpha(0.96f), 0.001f)
        assertEquals(1f, PlayerCoverKind.Video.flightAlpha(0.9f))
        assertEquals(1f, PlayerCoverKind.Video.flightAlpha(0f))
    }

    @Test
    fun bannerDissolvesWithTheSurfaceWhileTheSleeveStaysOpaque() {
        assertEquals(0f, PlayerCoverKind.Banner.flightAlpha(0.8f))
        assertEquals(0.5f, PlayerCoverKind.Banner.flightAlpha(0.6f), 0.001f)
        assertEquals(1f, PlayerCoverKind.Banner.flightAlpha(0.4f))
        assertEquals(1f, PlayerCoverKind.Sleeve.flightAlpha(0.95f))
        assertEquals(1f, PlayerCoverKind.Sleeve.flightAlpha(0.05f))
    }
}
