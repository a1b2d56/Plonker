package com.music.bitchord.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MornyeDialogOverlayTest {

    @Test
    fun `dialog frame style scales from 0_92f and reaches full alpha by 56pct progress`() {
        val start = computeMornyeDialogFrameStyle(progress = 0f, reduceMotion = false)
        assertEquals(MORNYE_DIALOG_MIN_SCALE, start.cardScale, 0.0001f)
        assertEquals(0f, start.cardAlpha, 0.0001f)
        assertEquals(0f, start.scrimAlphaFactor, 0.0001f)

        val fastFull = computeMornyeDialogFrameStyle(progress = 0.56f, reduceMotion = false)
        assertEquals(1f, fastFull.cardAlpha, 0.0001f)
        assertEquals(1f, fastFull.scrimAlphaFactor, 0.0001f)
        assertTrue(fastFull.cardScale in 0.96f..0.97f)

        val end = computeMornyeDialogFrameStyle(progress = 1f, reduceMotion = false)
        assertEquals(1f, end.cardScale, 0.0001f)
    }

    @Test
    fun `reduce motion keeps dialog scale flat at 1f and follows linear opacity`() {
        val mid = computeMornyeDialogFrameStyle(progress = 0.5f, reduceMotion = true)
        assertEquals(1f, mid.cardScale, 0.0001f)
        assertEquals(0.5f, mid.cardAlpha, 0.0001f)
        assertEquals(0.5f, mid.scrimAlphaFactor, 0.0001f)
    }

    @Test
    fun `blocking overlay registry locks while any token is active`() {
        val registry = BlockingOverlayRegistry()
        val a = Any()
        val b = Any()
        assertFalse(registry.hasBlockingOverlay)
        registry.acquire(a)
        assertTrue(registry.hasBlockingOverlay)
        registry.acquire(b)
        registry.release(a)
        assertTrue(registry.hasBlockingOverlay)
        registry.release(b)
        assertFalse(registry.hasBlockingOverlay)
    }
}
