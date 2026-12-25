package com.music.bitchord.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.rememberMotionPace
import com.music.bitchord.ui.motion.rememberReduceMotion

/**
 * Provides the parent modal AnimatedVisibilityScope to child alerts and dialogs
 * so they automatically animate their entrance and exit without needing manual wiring.
 */
val LocalIosModalScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Authentic Apple iOS motion curves, physics, and transitions.
 */
object IosMotion {
    const val SPRING_DAMPING = CardSpring.DAMPING
    const val SPRING_STIFFNESS = CardSpring.STIFFNESS

    /**
     * Navigation push/pop: a touch firmer than the card spring, so a page
     * travelling the full width settles without a visible overshoot.
     */
    const val NAV_DAMPING = 1f
    const val NAV_STIFFNESS = 400f
    private const val NAV_FADE_MS = 180

    /** The shared card spring, for any value that should move like a modal card. */
    fun <T> cardSpring(pace: Float = 1f, reduceMotion: Boolean = false): FiniteAnimationSpec<T> =
        MornyeMotion.glassMorphSpring(pace = pace, reduceMotion = reduceMotion)

    /** For [androidx.compose.animation.animateContentSize] on expanding cards and rows. */
    fun contentSizeSpec(pace: Float = 1f, reduceMotion: Boolean = false): FiniteAnimationSpec<IntSize> =
        MornyeMotion.glassMorphSpring(pace = pace, reduceMotion = reduceMotion)

    private fun navOffsetSpec(pace: Float = 1f, reduceMotion: Boolean = false): FiniteAnimationSpec<IntOffset> =
        MornyeMotion.standardSpring(pace = pace, reduceMotion = reduceMotion)

    /**
     * Forward navigation: the new page slides in from the end while the
     * previous page shifts by 33% under a soft parallax spring.
     */
    fun navPush(pace: Float = 1f, reduceMotion: Boolean = false): ContentTransform =
        if (reduceMotion) {
            navCrossfade(pace = pace, reduceMotion = true)
        } else {
            (
                slideInHorizontally(navOffsetSpec(pace)) { it } +
                    fadeIn(MornyeMotion.effectsSpring(pace = pace))
                ) togetherWith (
                slideOutHorizontally(navOffsetSpec(pace)) { -it / 3 } +
                    fadeOut(MornyeMotion.effectsFastSpring(pace = pace))
                )
        }

    /** The exact reverse of [navPush]: the page leaves toward the trailing edge. */
    fun navPop(pace: Float = 1f, reduceMotion: Boolean = false): ContentTransform =
        if (reduceMotion) {
            navCrossfade(pace = pace, reduceMotion = true)
        } else {
            (
                slideInHorizontally(navOffsetSpec(pace)) { -it / 3 } +
                    fadeIn(MornyeMotion.effectsSpring(pace = pace))
                ) togetherWith (
                slideOutHorizontally(navOffsetSpec(pace)) { it } +
                    fadeOut(MornyeMotion.effectsFastSpring(pace = pace))
                )
        }

    /** Clean crossfade for contextual swaps or reduced-motion transitions. */
    fun navCrossfade(pace: Float = 1f, reduceMotion: Boolean = false): ContentTransform =
        if (reduceMotion) {
            EnterTransition.None togetherWith ExitTransition.None
        } else {
            fadeIn(MornyeMotion.effectsSpring(pace = pace)) togetherWith
                fadeOut(MornyeMotion.effectsFastSpring(pace = pace))
        }

    /** Modal scrim background enter transition. */
    fun modalScrimEnter(pace: Float = 1f, reduceMotion: Boolean = false): EnterTransition =
        fadeIn(animationSpec = MornyeMotion.overlayFadeInSpec(pace = pace, reduceMotion = reduceMotion))

    /** Modal scrim background exit transition. */
    fun modalScrimExit(pace: Float = 1f, reduceMotion: Boolean = false): ExitTransition =
        fadeOut(animationSpec = MornyeMotion.overlayFadeOutSpec(pace = pace, reduceMotion = reduceMotion))

    /** Dialog spring scale-up on entry (`0.92f -> 1f`). */
    fun modalCardEnter(reduceMotion: Boolean = false, pace: Float = 1f): EnterTransition {
        return if (reduceMotion) {
            fadeIn(MornyeMotion.overlayFadeInSpec(pace = pace, reduceMotion = true, fast = true))
        } else {
            scaleIn(
                initialScale = 0.92f,
                animationSpec = MornyeMotion.glassMorphSpring(pace = pace),
            ) + fadeIn(MornyeMotion.effectsSpring(pace = pace * 1.8f))
        }
    }

    /** Dialog scale-down and fast-leaving fade on exit. */
    fun modalCardExit(reduceMotion: Boolean = false, pace: Float = 1f): ExitTransition {
        return if (reduceMotion) {
            fadeOut(MornyeMotion.overlayFadeOutSpec(pace = pace, reduceMotion = true))
        } else {
            scaleOut(
                targetScale = 0.92f,
                animationSpec = MornyeMotion.fastLeavingSpec(pace = pace),
            ) + fadeOut(MornyeMotion.fastLeavingSpec(pace = pace))
        }
    }
}

@Composable
fun IosModalContainer(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    MornyeDialogOverlay(
        visible = visible,
        onDismiss = onDismiss,
        modifier = modifier,
        content = content,
    )
}

/**
 * [IosModalContainer] for a modal that is open *on* something — a config being
 * edited, a mode being confirmed. Shown while [item] is non-null, and keeps
 * drawing the last non-null value through the exit animation, so the card
 * doesn't empty out the moment the caller clears its slot.
 */
@Composable
fun <T : Any> IosModalContainer(
    item: T?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    MornyeDialogOverlay(
        item = item,
        onDismiss = onDismiss,
        modifier = modifier,
        content = content,
    )
}

/**
 * Applies iOS subtle button bounce / press scale feedback to any composable.
 *
 * With [onClick] it is the click target itself. Without one it only *watches*
 * the pointer (on the initial pass, consuming nothing), so it can sit on a
 * row or card whose own `clickable` / `combinedClickable` handles the tap —
 * and it lets go as soon as the gesture turns into a scroll, the way a UIKit
 * highlight does. Off under "Reduce animation".
 */
@Composable
fun Modifier.iosTouchFeedback(
    pressedScale: Float = TILE_PRESS_SCALE,
    onClick: (() -> Unit)? = null,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val clickPressed by interactionSource.collectIsPressedAsState()
    var watchedPressed by remember { mutableStateOf(false) }
    // The same give, spring and Reduce animation check as every tile's —
    // see [pressBounce].
    val scale = animatePressScale(clickPressed || watchedPressed, pressedScale)
    // Read inside the layer block so a press animates on the draw phase alone.
    val base = this.pressScaleLayer(scale)
    return if (onClick != null) {
        base.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
    } else {
        base.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                watchedPressed = true
                try {
                    while (true) {
                        // Final pass: by now a scrollable parent has had its
                        // say, and a consumed move means the touch became a drag.
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val scrolled = event.changes.any { it.isConsumed && it.position != it.previousPosition }
                        if (scrolled || event.changes.none { it.pressed }) break
                    }
                } finally {
                    watchedPressed = false
                }
            }
        }
    }
}
