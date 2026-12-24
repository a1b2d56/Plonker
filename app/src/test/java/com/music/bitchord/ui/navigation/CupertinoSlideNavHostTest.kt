package com.music.bitchord.ui.navigation

import com.music.bitchord.ui.player.playerSlideVelocity
import com.music.bitchord.ui.screens.computeArtistHeroPose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CupertinoSlideNavHostTest {

    @Test
    fun `decideTransitionKind picks INSTANT CARD_ZOOM HORIZONTAL and FADE accurately`() {
        assertEquals(
            CupertinoNavTransitionKind.INSTANT,
            decideTransitionKind("tab:0", "tab:0", initialIsTab = true, targetIsTab = true, depthDelta = 0, reduceMotion = false, hasCardZoomSource = true),
        )
        assertEquals(
            CupertinoNavTransitionKind.INSTANT,
            decideTransitionKind("tab:0", "tab:1", initialIsTab = true, targetIsTab = true, depthDelta = 0, reduceMotion = false, hasCardZoomSource = false),
        )
        assertEquals(
            CupertinoNavTransitionKind.FADE,
            decideTransitionKind("tab:0", "detail:1", initialIsTab = true, targetIsTab = false, depthDelta = 1, reduceMotion = true, hasCardZoomSource = true),
        )
        assertEquals(
            CupertinoNavTransitionKind.CARD_ZOOM,
            decideTransitionKind("tab:0", "detail:1", initialIsTab = true, targetIsTab = false, depthDelta = 1, reduceMotion = false, hasCardZoomSource = true),
        )
        assertEquals(
            CupertinoNavTransitionKind.HORIZONTAL,
            decideTransitionKind("tab:0", "detail:1", initialIsTab = true, targetIsTab = false, depthDelta = 1, reduceMotion = false, hasCardZoomSource = false),
        )
    }

    @Test
    fun `edge swipe pop commits on 35pct distance or 900dp per second fling`() {
        assertFalse(shouldCommitEdgePop(dragFraction = 0.25f, inwardVelocityPxPerSec = 500f, flingThresholdPxPerSec = 1800f))
        assertTrue(shouldCommitEdgePop(dragFraction = 0.35f, inwardVelocityPxPerSec = 0f, flingThresholdPxPerSec = 1800f))
        assertTrue(shouldCommitEdgePop(dragFraction = 0.10f, inwardVelocityPxPerSec = 1850f, flingThresholdPxPerSec = 1800f))
    }

    @Test
    fun `artist hero pose stretches up to 18pct on overscroll and blurs up to 18dp on scroll up`() {
        val rest = computeArtistHeroPose(pullDownPx = 0f, scrollOffsetPx = 0f, artHeightPx = 1000f, allowBlur = true)
        assertEquals(1f, rest.scale, 0.0001f)
        assertEquals(0f, rest.blurRadiusDp, 0.0001f)

        val stretched = computeArtistHeroPose(pullDownPx = 1000f, scrollOffsetPx = 0f, artHeightPx = 1000f, allowBlur = true)
        assertEquals(1.18f, stretched.scale, 0.0001f)

        val scrolled = computeArtistHeroPose(pullDownPx = 0f, scrollOffsetPx = 700f, artHeightPx = 1000f, allowBlur = true)
        assertEquals(18f, scrolled.blurRadiusDp, 0.0001f)

        val reducedBlur = computeArtistHeroPose(pullDownPx = 0f, scrollOffsetPx = 700f, artHeightPx = 1000f, allowBlur = false)
        assertEquals(0f, reducedBlur.blurRadiusDp, 0.0001f)
    }

    @Test
    fun `player release keeps velocity only toward the chosen endpoint`() {
        assertEquals(400f, playerSlideVelocity(1000f, 400f, 1f), 0f)
        assertEquals(-400f, playerSlideVelocity(-1000f, -400f, 1f), 0f)
        assertEquals(0f, playerSlideVelocity(1000f, -400f, 1f), 0f)
        assertEquals(0f, playerSlideVelocity(-1000f, 400f, 1f), 0f)
        assertEquals(0f, playerSlideVelocity(0f, 400f, 1f), 0f)
    }
}
