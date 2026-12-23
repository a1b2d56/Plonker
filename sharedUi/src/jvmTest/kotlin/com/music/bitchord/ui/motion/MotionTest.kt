package com.music.bitchord.ui.motion

import kotlin.test.Test
import kotlin.test.assertEquals

class MotionTest {
    @Test
    fun squashFromVelocityIsUnitAtRestAndSymmetricAndClamped() {
        assertEquals(1f, squashFromVelocity(0f), 0.0001f)
        assertEquals(1.21f, squashFromVelocity(6f, max = 0.42f), 0.0001f)
        assertEquals(1.21f, squashFromVelocity(-6f, max = 0.42f), 0.0001f)
        assertEquals(1.42f, squashFromVelocity(12f, max = 0.42f), 0.0001f)
        assertEquals(1.42f, squashFromVelocity(50f, max = 0.42f), 0.0001f)
        assertEquals(1.42f, squashFromVelocity(-50f, max = 0.42f), 0.0001f)
    }

    @Test
    fun revealDelayMsStaggersFirstScreenfulAndStartsLaterItemsImmediately() {
        assertEquals(0L, revealDelayMs(-1))
        assertEquals(0L, revealDelayMs(0))
        assertEquals(45L, revealDelayMs(1))
        assertEquals(270L, revealDelayMs(6))
        assertEquals(0L, revealDelayMs(7))
        assertEquals(0L, revealDelayMs(20))
    }
}
