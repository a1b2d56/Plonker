package com.music.bitchord.ui.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.LocalUiMotion
import kotlinx.coroutines.delay

/**
 * Overlapping crossfade for loading-to-content handoffs. Honors [LocalUiMotion]
 * by switching immediately when reduced motion is active.
 */
@Composable
fun <T> MotionCrossfade(
    targetState: T,
    modifier: Modifier = Modifier,
    enterMillis: Int = 240,
    exitMillis: Int = 180,
    content: @Composable (T) -> Unit,
) {
    val motionEnabled = LocalUiMotion.current
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            if (!motionEnabled) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                fadeIn(
                    animationSpec = tween(
                        durationMillis = enterMillis,
                        delayMillis = 70,
                        easing = FastOutSlowInEasing,
                    ),
                ) togetherWith fadeOut(
                    animationSpec = tween(durationMillis = exitMillis),
                )
            }
        },
        label = "motion-crossfade",
    ) { state -> content(state) }
}

/**
 * Stagger delay for section arrivals. Items past [MAX_STAGGERED] start immediately
 * so content scrolled into view later does not pause behind an initial page load.
 */
internal fun revealDelayMs(index: Int): Long =
    if (index in 1..MAX_STAGGERED) index * STAGGER_MS else 0L

/**
 * Draw-phase fade and rise for a section entering for the first time.
 * Supplying [seen] prevents lazy-list items from replaying when scrolled back into view.
 */
@Composable
fun Modifier.motionReveal(
    key: Any?,
    index: Int = 0,
    enabled: Boolean = LocalUiMotion.current,
    distance: Dp = 10.dp,
    seen: MutableSet<Any>? = null,
): Modifier = composed {
    if (!enabled || (key != null && seen != null && key in seen)) return@composed this
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        val wait = revealDelayMs(index)
        if (wait > 0L) delay(wait)
        progress.animateTo(1f, REVEAL_SPRING)
        if (key != null) seen?.add(key)
    }
    graphicsLayer {
        val value = progress.value
        alpha = value
        translationY = (1f - value) * distance.toPx()
    }
}

@Composable
fun Reveal(
    key: Any?,
    index: Int = 0,
    enabled: Boolean = LocalUiMotion.current,
    seen: MutableSet<Any>? = null,
    content: @Composable () -> Unit,
) {
    Box(Modifier.motionReveal(key = key, index = index, enabled = enabled, seen = seen)) {
        content()
    }
}

private val REVEAL_SPRING = spring<Float>(dampingRatio = 0.82f, stiffness = 420f)
private const val MAX_STAGGERED = 6
private const val STAGGER_MS = 45L
