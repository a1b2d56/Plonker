package com.music.bitchord.ui.components

import androidx.compose.ui.graphics.TransformOrigin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KaraokePopupMotionTest {

    @Test
    fun enterAndExitScaleStayWithinNonCollapsingBounds() {
        assertEquals(KaraokePopupMotion.POPUP_ENTER_INITIAL_SCALE, KaraokePopupMotion.popupScale(0f, opening = true), 0.0001f)
        assertEquals(KaraokePopupMotion.POPUP_EXIT_TARGET_SCALE, KaraokePopupMotion.popupScale(0f, opening = false), 0.0001f)
        assertEquals(1f, KaraokePopupMotion.popupScale(1f, opening = true), 0.0001f)
        assertEquals(1f, KaraokePopupMotion.popupScale(1f, opening = false), 0.0001f)
    }

    @Test
    fun transformOriginMirrorsHorizontallyInRtlLayouts() {
        val ltrOrigin = KaraokePopupMotion.popupTransformOrigin(
            alignEnd = true,
            belowAnchor = true,
            isRtl = false,
        )
        assertEquals(TransformOrigin(1f, 0f), ltrOrigin)

        val rtlOrigin = KaraokePopupMotion.popupTransformOrigin(
            alignEnd = true,
            belowAnchor = true,
            isRtl = true,
        )
        assertEquals(TransformOrigin(0f, 0f), rtlOrigin)

        val aboveAnchor = KaraokePopupMotion.popupTransformOrigin(
            alignEnd = false,
            belowAnchor = false,
            isRtl = false,
        )
        assertEquals(TransformOrigin(0f, 1f), aboveAnchor)
    }

    @Test
    fun unmountThresholdAndDelayRespectPaceAndReduceMotion() {
        assertFalse(KaraokePopupMotion.shouldUnmount(wantPopup = true, progress = 0f))
        assertFalse(KaraokePopupMotion.shouldUnmount(wantPopup = false, progress = 0.05f))
        assertTrue(KaraokePopupMotion.shouldUnmount(wantPopup = false, progress = 0f))

        assertEquals(260L, KaraokePopupMotion.unmountDelayMs(pace = 1.0f, reduceMotion = false))
        assertEquals(520L, KaraokePopupMotion.unmountDelayMs(pace = 0.5f, reduceMotion = false))
        assertEquals(130L, KaraokePopupMotion.unmountDelayMs(pace = 2.0f, reduceMotion = false))
        assertEquals(110L, KaraokePopupMotion.unmountDelayMs(pace = 0.5f, reduceMotion = true))
    }
}
