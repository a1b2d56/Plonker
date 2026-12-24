package com.music.bitchord.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayUnderlayTest {

    @Test
    fun `zero depth returns unclipped identity transform`() {
        val t = computeOverlayUnderlayTransform(depth = 0f, statusBarTopPx = 96f)
        assertEquals(1f, t.scale, 0.0001f)
        assertEquals(0f, t.translationY, 0.0001f)
        assertEquals(0f, t.cornerRadiusDp, 0.0001f)
        assertEquals(0f, t.scrimAlpha, 0.0001f)
        assertFalse(t.shouldClip)
    }

    @Test
    fun `full depth matches Mornye scale corner scrim and status bar translation`() {
        val t = computeOverlayUnderlayTransform(depth = 1f, statusBarTopPx = 100f)
        assertEquals(UNDERLAY_MIN_SCALE, t.scale, 0.0001f)
        assertEquals(100f, t.translationY, 0.0001f)
        assertEquals(UNDERLAY_MAX_CORNER_DP, t.cornerRadiusDp, 0.0001f)
        assertEquals(UNDERLAY_MAX_SCRIM_ALPHA, t.scrimAlpha, 0.0001f)
        assertTrue(t.shouldClip)
    }

    @Test
    fun `controller aggregates maximum depth across overlapping overlays`() {
        val controller = OverlayUnderlayController()
        controller.registerDepthProvider("settings") { 0.35f }
        controller.registerDepthProvider("sheet") { 0.72f }
        assertEquals(0.72f, controller.liveDepthProgress(), 0.0001f)
        controller.unregisterDepthProvider("sheet")
        assertEquals(0.35f, controller.liveDepthProgress(), 0.0001f)
        controller.unregisterDepthProvider("settings")
        assertEquals(0f, controller.liveDepthProgress(), 0.0001f)
    }
}
