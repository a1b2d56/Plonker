package com.music.bitchord

import com.music.bitchord.data.settings.InterfaceScale
import org.junit.Assert.assertEquals
import org.junit.Test

class InterfaceScaleTest {
    @Test
    fun defaultPreservesSystemAccessibilityAndDisplaySettings() {
        for (scale in InterfaceScale.entries) {
            assertEquals(1.35f, scale.applyTo(1.35f, InterfaceScale.DEFAULT), 0f)
            assertEquals(2.75f, scale.applyTo(2.75f, InterfaceScale.DEFAULT), 0f)
            assertEquals(5, (scale.range.last - scale.range.first) / (scale.steps + 1))
        }
        assertEquals(1.56f, InterfaceScale.TEXT.applyTo(1.2f, 130), 0.0001f)
        assertEquals(2.7f, InterfaceScale.DISPLAY.applyTo(3f, 90), 0.0001f)
    }

    @Test
    fun restoredPercentagesStayInRangeAndOnTheSameDetentsAsTheSlider() {
        assertEquals(80, InterfaceScale.TEXT.normalize(Int.MIN_VALUE))
        assertEquals(135, InterfaceScale.TEXT.normalize(Int.MAX_VALUE))
        assertEquals(90, InterfaceScale.DISPLAY.normalize(0))
        assertEquals(110, InterfaceScale.DISPLAY.normalize(900))
        for (scale in InterfaceScale.entries) {
            assertEquals(95, scale.normalize(97))
            assertEquals(100, scale.normalize(98))
            for (percent in scale.range step 5) assertEquals(percent, scale.normalize(percent))
        }
    }
}
