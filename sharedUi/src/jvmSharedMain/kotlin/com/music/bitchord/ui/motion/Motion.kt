package com.music.bitchord.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlin.math.abs

/**
 * Shared spring presets and velocity helpers for interactive controls.
 */
object Motion {
    val snappy: FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.72f,
        stiffness = 620f,
    )

    val gentle: FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.86f,
        stiffness = 320f,
    )

    val bouncy: FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.55f,
        stiffness = 480f,
    )

    val knob: FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.62f,
        stiffness = 700f,
    )

    val drain: FiniteAnimationSpec<Float> = tween(durationMillis = 220)

    val pillLeading: FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.78f,
        stiffness = 780f,
    )

    val pillTrailing: FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.9f,
        stiffness = 420f,
    )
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
    spec: FiniteAnimationSpec<Float> = Motion.knob,
): Travel {
    val animatable = remember { Animatable(target) }
    LaunchedEffect(target) {
        if (animatable.value != target) animatable.animateTo(target, spec)
    }
    return remember(animatable) { Travel(animatable) }
}

class Travel internal constructor(private val animatable: Animatable<Float, AnimationVector1D>) {
    val value: Float get() = animatable.value
    val velocity: Float get() = animatable.velocity
}
