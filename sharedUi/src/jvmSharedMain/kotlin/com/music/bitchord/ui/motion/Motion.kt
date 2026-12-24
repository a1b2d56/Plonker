package com.music.bitchord.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlin.math.abs

/**
 * Shared spring presets and velocity helpers for interactive controls.
 */
object Motion {
    val snappy: FiniteAnimationSpec<Float> = MornyeMotion.SNAPPY.spec()
    val gentle: FiniteAnimationSpec<Float> = MornyeMotion.STANDARD.spec()
    val knob: FiniteAnimationSpec<Float> = MornyeMotion.GLASS_PRESS.spec()

    val drain: FiniteAnimationSpec<Float> = tween(durationMillis = 220)

    val pillLeading: FiniteAnimationSpec<Float> = MornyeMotion.CARRY.spec()

    val pillTrailing: FiniteAnimationSpec<Float> = MornyeMotion.STANDARD.spec()

    fun pillLeadingSpec(pace: Float, reduceMotion: Boolean): FiniteAnimationSpec<Float> =
        MornyeMotion.carrySpring(pace = pace, reduceMotion = reduceMotion)

    fun pillTrailingSpec(pace: Float, reduceMotion: Boolean): FiniteAnimationSpec<Float> =
        MornyeMotion.standardSpring(pace = pace, reduceMotion = reduceMotion)
}

/**
 * Horizontal stretch factor derived from a travelling control's spring velocity:
 * `1f` at rest, widest mid-travel, clamped to `1f + max`.
 */
fun squashFromVelocity(velocity: Float, max: Float = 0.42f): Float =
    1f + (abs(velocity) / 12f).coerceIn(0f, 1f) * max

/**
 * Spring animation exposing both current position and velocity so draw-phase
 * modifiers can react to speed without recomposing on each frame.
 */
@Composable
fun rememberTravel(
    target: Float,
    spec: FiniteAnimationSpec<Float> = MornyeMotion.snappySpring(
        pace = rememberMotionPace(),
        reduceMotion = rememberReduceMotion(),
    ),
): Travel {
    val reduceMotion = rememberReduceMotion()
    val animatable = remember { Animatable(target) }
    LaunchedEffect(target, reduceMotion) {
        if (animatable.value != target) {
            animatable.animateTo(target, if (reduceMotion) snap() else spec)
        }
    }
    return remember(animatable) { Travel(animatable) }
}

class Travel internal constructor(private val animatable: Animatable<Float, AnimationVector1D>) {
    val value: Float get() = animatable.value
    val velocity: Float get() = animatable.velocity
}
