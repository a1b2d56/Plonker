package com.music.bitchord.ui.graphics

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals

class FadeCurveTest {

    @Test
    fun `precomputed black smootherstep fade stops match smootherStep formula`() {
        assertEquals(FADE_CURVE_STOPS + 1, BLACK_SMOOTHER_STEP_IN_STOPS.size)
        assertEquals(FADE_CURVE_STOPS + 1, BLACK_SMOOTHER_STEP_OUT_STOPS.size)

        assertEquals(0f, BLACK_SMOOTHER_STEP_IN_STOPS.first().first, 0f)
        assertEquals(0f, BLACK_SMOOTHER_STEP_IN_STOPS.first().second.alpha, 0f)
        assertEquals(1f, BLACK_SMOOTHER_STEP_IN_STOPS.last().first, 0f)
        assertEquals(1f, BLACK_SMOOTHER_STEP_IN_STOPS.last().second.alpha, 0f)

        assertEquals(1f, BLACK_SMOOTHER_STEP_OUT_STOPS.first().second.alpha, 0f)
        assertEquals(0f, BLACK_SMOOTHER_STEP_OUT_STOPS.last().second.alpha, 0f)

        for (i in 0..FADE_CURVE_STOPS) {
            val t = i / FADE_CURVE_STOPS.toFloat()
            val expected = smootherStep(t)
            assertEquals(t, BLACK_SMOOTHER_STEP_IN_STOPS[i].first, 1e-6f)
            assertEquals(Color.Black.copy(alpha = expected), BLACK_SMOOTHER_STEP_IN_STOPS[i].second)
            assertEquals(Color.Black.copy(alpha = 1f - expected), BLACK_SMOOTHER_STEP_OUT_STOPS[i].second)
        }
    }
}
