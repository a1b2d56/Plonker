package com.music.bitchord.ui.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.LocalUiMotion
import kotlinx.coroutines.delay

/**
 * Overlapping crossfade for loading-to-content handoffs. Honors reduced motion
 * and [LocalMotionPace].
 */
@Composable
fun <T> MotionCrossfade(
    targetState: T,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") enterMillis: Int = 240,
    @Suppress("UNUSED_PARAMETER") exitMillis: Int = 180,
    content: @Composable (T) -> Unit,
) {
    val reduceMotion = rememberReduceMotion()
    val pace = rememberMotionPace()
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            if (reduceMotion) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                fadeIn(
                    animationSpec = MornyeMotion.effectsSpring(pace = pace),
                ) togetherWith fadeOut(
                    animationSpec = MornyeMotion.effectsFastSpring(pace = pace),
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

// The navigation host saves a tab while it is covered. Restore its visible shelves
// at full opacity so a returning card never lands on an empty, fading-in list.
private val revealedSectionsSaver = listSaver<MutableSet<Any>, Any>(
    save = { it.toList() },
    restore = { it.toMutableSet() },
)

@Composable
internal fun rememberRevealedSections(): MutableSet<Any> =
    rememberSaveable(saver = revealedSectionsSaver) { mutableSetOf() }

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
    val reduceMotion = rememberReduceMotion()
    val pace = rememberMotionPace()
    val alreadySeen = remember(key, seen) { key != null && seen != null && key in seen }
    if (!enabled || reduceMotion || alreadySeen) return@composed this
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key, pace) {
        // A tap may navigate away before the spring finishes settling.
        if (key != null) seen?.add(key)
        val wait = scaleMillis(revealDelayMs(index).toInt(), pace).toLong()
        if (wait > 0L) delay(wait)
        progress.animateTo(1f, MornyeMotion.progressSpringSpec(MornyeMotion.STANDARD, pace = pace))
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

private const val MAX_STAGGERED = 6
private const val STAGGER_MS = 45L
