package com.music.bitchord.ui.motion

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MornyeMotionTest {

    @Test
    fun springPresetsMatchSpecifiedDurationsAndBounces() {
        val presets = listOf(
            MornyeMotion.FAST to (250 to 0f),
            MornyeMotion.STANDARD to (350 to 0f),
            MornyeMotion.SLOW to (500 to 0f),
            MornyeMotion.SNAPPY to (350 to 0f),
            MornyeMotion.CARRY to (480 to 0f),
            MornyeMotion.LANDING to (500 to 0f),
            MornyeMotion.GLASS_PRESS to (300 to 0f),
            MornyeMotion.GLASS_MORPH to (480 to 0f),
            MornyeMotion.EFFECTS_FAST to (150 to 0f),
            MornyeMotion.EFFECTS to (250 to 0f),
        )
        presets.forEach { (token, expected) ->
            assertEquals(expected.first, token.durationMs)
            assertEquals(expected.second, token.bounce, 0.0001f)
            assertEquals((1f - expected.second).coerceAtLeast(0.05f), token.dampingRatio, 0.0001f)
            assertTrue(token.baseStiffness > 0f)
        }
    }

    @Test
    fun releaseVelocityRespectsDirectionDistanceAndSpeed() {
        val token = MornyeMotion.STANDARD
        assertEquals(0f, token.settleVelocity(-1f, 3f, 1f))
        assertEquals(0f, token.settleVelocity(0f, -3f, 1f))
        assertEquals(-2f, token.settleVelocity(-1f, -2f, 1f))
        val limit = token.settleVelocity(0.1f, 100f, 1f)
        assertTrue(limit in 1.79f..1.80f)
        assertEquals(-limit, token.settleVelocity(-0.2f, -100f, 0.5f), 0.0001f)
    }

    @Test
    fun stiffnessScalesQuadraticallyWithPaceAndMillisScaleInversely() {
        val token = MornyeMotion.STANDARD
        val s1 = token.stiffnessFor(1.0f)
        val s2 = token.stiffnessFor(2.0f)
        val sHalf = token.stiffnessFor(0.5f)
        assertEquals(s1 * 4f, s2, s1 * 0.001f)
        assertEquals(s1 * 0.25f, sHalf, s1 * 0.001f)

        assertEquals(500, scaleMillis(250, 0.5f))
        assertEquals(250, scaleMillis(250, 1.0f))
        assertEquals(125, scaleMillis(250, 2.0f))
        assertEquals(1, scaleMillis(1, 100f))
    }

    @Test
    fun sanitizeMotionPaceRejectsInvalidValues() {
        assertEquals(1f, sanitizeMotionPace(0f), 0.0001f)
        assertEquals(1f, sanitizeMotionPace(-1.5f), 0.0001f)
        assertEquals(1f, sanitizeMotionPace(Float.NaN), 0.0001f)
        assertEquals(1f, sanitizeMotionPace(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(1.5f, sanitizeMotionPace(1.5f), 0.0001f)
    }

    @Test
    fun fastLeavingEasingIsNormalizedMonotonicAndFrontLoaded() {
        assertEquals(0f, FastLeavingEasing.transform(0f), 0.0001f)
        assertEquals(1f, FastLeavingEasing.transform(1f), 0.0001f)
        var prev = 0f
        for (i in 1..20) {
            val t = i / 20f
            val v = FastLeavingEasing.transform(t)
            assertTrue(v >= prev && abs(v - prev) >= 0f, "Expected monotonic rise at t=$t")
            prev = v
        }
        assertTrue(FastLeavingEasing.transform(0.5f) > 0.85f)
    }
}
