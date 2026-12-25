package com.music.bitchord.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.components.LocalUiMotion
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Visibility threshold for normalized 0..1 spring animations so settling never pops visually. */
const val PROGRESS_VISIBILITY_THRESHOLD = 0.0005f

private const val FAST_LEAVING_K = 7.2f
private val FAST_LEAVING_DENOM = 1f - (1f + FAST_LEAVING_K) * exp(-FAST_LEAVING_K)

/**
 * UI animation speed multiplier provided at the app root (Settings -> Appearance -> Animation speed).
 * Never applied to playback clocks, seekbars, lyrics timestamps, or active drags.
 */
val LocalMotionPace = compositionLocalOf { 1.0f }

/**
 * Explicit reduced-motion override combined with [SystemMotion.reduceMotion] and [LocalUiMotion].
 */
val LocalReducedMotion = compositionLocalOf<Boolean?> { null }

/**
 * Converts a SwiftUI-style `(durationMs, bounce)` spring definition into a
 * pace-invariant Compose spring specification.
 */
data class MornyeSpringToken(
    val durationMs: Int,
    val bounce: Float = 0f,
) {
    val baseStiffness: Float = ((2.0 * PI) / (durationMs / 1000.0)).let { (it * it).toFloat() }
    val dampingRatio: Float = (1f - bounce).coerceAtLeast(0.05f)

    fun stiffnessFor(pace: Float): Float {
        val p = sanitizeMotionPace(pace)
        return baseStiffness * p * p
    }

    /** Keep a critically damped handoff moving toward its target without crossing it. */
    fun settleVelocity(distance: Float, velocity: Float, pace: Float): Float {
        if (!distance.isFinite() || !velocity.isFinite()) return 0f
        val limit = distance * sqrt(stiffnessFor(pace))
        return velocity.coerceIn(minOf(0f, limit), maxOf(0f, limit))
    }

    fun <T> spec(
        pace: Float = 1f,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> = spring(
        dampingRatio = dampingRatio,
        stiffness = stiffnessFor(pace),
        visibilityThreshold = visibilityThreshold,
    )
}

fun sanitizeMotionPace(pace: Float): Float =
    if (pace.isFinite() && pace > 0f) pace else 1f

/** Critically damped analytical curve powering fast exit transitions. */
val FastLeavingEasing: Easing = Easing { fraction ->
    val t = fraction.coerceIn(0f, 1f)
    when {
        t <= 0f -> 0f
        t >= 1f -> 1f
        else -> ((1f - (1f + FAST_LEAVING_K * t) * exp(-FAST_LEAVING_K * t)) / FAST_LEAVING_DENOM)
            .coerceIn(0f, 1f)
    }
}

/** Scales a millisecond duration inversely by [pace], maintaining at least 1 ms. */
fun scaleMillis(baseMs: Int, pace: Float): Int =
    (baseMs / sanitizeMotionPace(pace)).roundToInt().coerceAtLeast(1)

/** Shared Mornye spring presets and transition helpers. */
object MornyeMotion {
    val FAST = MornyeSpringToken(durationMs = 250, bounce = 0f)
    val STANDARD = MornyeSpringToken(durationMs = 350, bounce = 0f)
    val SLOW = MornyeSpringToken(durationMs = 500, bounce = 0f)
    // Keep touch and travel distinct in speed. Both settle at the target
    // without reversing, even on surfaces large enough to show a small bounce.
    val SNAPPY = MornyeSpringToken(durationMs = 350)
    val CARRY = MornyeSpringToken(durationMs = 480)
    val LANDING = MornyeSpringToken(durationMs = 500)
    val GLASS_PRESS = MornyeSpringToken(durationMs = 300)
    val GLASS_MORPH = MornyeSpringToken(durationMs = 480)
    val EFFECTS_FAST = MornyeSpringToken(durationMs = 150, bounce = 0f)
    val EFFECTS = MornyeSpringToken(durationMs = 250, bounce = 0f)

    const val OVERLAY_REDUCED_FADE_MS = 110

    // A new tap reverses from the current value without inheriting the previous tap's velocity.
    private val controlEasing = CubicBezierEasing(0.2f, 0f, 0.2f, 1f)

    fun controlSpec(durationMs: Int, pace: Float, reduceMotion: Boolean): FiniteAnimationSpec<Float> =
        if (reduceMotion) snap() else tween(scaleMillis(durationMs, pace), easing = controlEasing)

    // Give the visible resize most of the duration. A critically damped spring spends
    // much of its tail below the point where the destination has already faded out.
    private val returnEasing = CubicBezierEasing(0.35f, 0f, 0.35f, 1f)

    fun morphReturnSpec(
        pace: Float,
        durationMs: Int = STANDARD.durationMs,
    ): FiniteAnimationSpec<Float> = tween(
        durationMillis = scaleMillis(durationMs, pace),
        easing = returnEasing,
    )

    fun <T> springSpec(
        token: MornyeSpringToken,
        pace: Float = 1f,
        reduceMotion: Boolean = false,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else token.spec(pace = pace, visibilityThreshold = visibilityThreshold)

    fun progressSpringSpec(
        token: MornyeSpringToken,
        pace: Float = 1f,
        reduceMotion: Boolean = false,
    ): FiniteAnimationSpec<Float> =
        if (reduceMotion) snap() else token.spec(pace = pace, visibilityThreshold = PROGRESS_VISIBILITY_THRESHOLD)

    fun <T> fastSpring(
        pace: Float = 1f,
        reduceMotion: Boolean = false,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> = springSpec(FAST, pace, reduceMotion, visibilityThreshold)

    fun <T> standardSpring(
        pace: Float = 1f,
        reduceMotion: Boolean = false,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> = springSpec(STANDARD, pace, reduceMotion, visibilityThreshold)

    fun <T> slowSpring(
        pace: Float = 1f,
        reduceMotion: Boolean = false,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> = springSpec(SLOW, pace, reduceMotion, visibilityThreshold)

    fun <T> snappySpring(
        pace: Float = 1f,
        reduceMotion: Boolean = false,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> = springSpec(SNAPPY, pace, reduceMotion, visibilityThreshold)

    fun <T> carrySpring(
        pace: Float = 1f,
        reduceMotion: Boolean = false,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> = springSpec(CARRY, pace, reduceMotion, visibilityThreshold)

    fun <T> landingSpring(
        pace: Float = 1f,
        reduceMotion: Boolean = false,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> = springSpec(LANDING, pace, reduceMotion, visibilityThreshold)

    fun <T> glassPressSpring(
        pace: Float = 1f,
        reduceMotion: Boolean = false,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> = springSpec(GLASS_PRESS, pace, reduceMotion, visibilityThreshold)

    fun <T> glassMorphSpring(
        pace: Float = 1f,
        reduceMotion: Boolean = false,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> = springSpec(GLASS_MORPH, pace, reduceMotion, visibilityThreshold)

    fun <T> effectsFastSpring(
        pace: Float = 1f,
        reduceMotion: Boolean = false,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> = springSpec(EFFECTS_FAST, pace, reduceMotion, visibilityThreshold)

    fun <T> effectsSpring(
        pace: Float = 1f,
        reduceMotion: Boolean = false,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> = springSpec(EFFECTS, pace, reduceMotion, visibilityThreshold)

    fun <T> fastLeavingSpec(
        pace: Float = 1f,
        reduceMotion: Boolean = false,
    ): FiniteAnimationSpec<T> = if (reduceMotion) {
        snap()
    } else {
        tween(durationMillis = scaleMillis(FAST.durationMs, pace), easing = FastLeavingEasing)
    }

    fun overlayFadeInSpec(
        pace: Float = 1f,
        reduceMotion: Boolean = false,
        fast: Boolean = false,
    ): FiniteAnimationSpec<Float> = if (reduceMotion) {
        tween(durationMillis = OVERLAY_REDUCED_FADE_MS, easing = LinearEasing)
    } else {
        val token = if (fast) EFFECTS_FAST else EFFECTS
        token.spec(pace = pace, visibilityThreshold = PROGRESS_VISIBILITY_THRESHOLD)
    }

    fun overlayFadeOutSpec(
        pace: Float = 1f,
        reduceMotion: Boolean = false,
    ): FiniteAnimationSpec<Float> = if (reduceMotion) {
        tween(durationMillis = OVERLAY_REDUCED_FADE_MS, easing = LinearEasing)
    } else {
        tween(durationMillis = scaleMillis(FAST.durationMs, pace), easing = FastLeavingEasing)
    }
}

@Composable
fun rememberReduceMotion(): Boolean {
    val systemReduced = SystemMotion.reduceMotion.collectAsStateWithLifecycle().value
    val explicit = LocalReducedMotion.current
    val uiMotion = LocalUiMotion.current
    return (explicit ?: !uiMotion) || systemReduced
}

@Composable
fun rememberMotionPace(): Float = sanitizeMotionPace(LocalMotionPace.current)

@Composable
fun rememberMornyeIconPopScale(
    triggerKey: Any?,
    popScale: Float = 1.06f,
    settledScale: Float = 1f,
    peakDurationMs: Int = 115,
): Float {
    val pace = rememberMotionPace()
    val reduceMotion = rememberReduceMotion()
    if (reduceMotion) return settledScale
    val scale = remember { Animatable(settledScale) }
    var mounted by remember { mutableStateOf(false) }
    LaunchedEffect(triggerKey) {
        if (!mounted) {
            mounted = true
            return@LaunchedEffect
        }
        scale.animateTo(
            popScale,
            tween(durationMillis = scaleMillis(peakDurationMs, pace), easing = FastOutSlowInEasing),
        )
        scale.animateTo(settledScale, MornyeMotion.controlSpec(220, pace, reduceMotion))
    }
    return scale.value
}
