package com.music.bitchord.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.MornyeSpringToken
import com.music.bitchord.ui.motion.PROGRESS_VISIBILITY_THRESHOLD
import com.music.bitchord.ui.motion.rememberMotionPace
import com.music.bitchord.ui.motion.rememberReduceMotion
import kotlinx.coroutines.delay

/**
 * Pure latched-popup motion geometry shared across player and control popups.
 */
object KaraokePopupMotion {
    const val POPUP_ENTER_INITIAL_SCALE = 0.88f
    const val POPUP_EXIT_TARGET_SCALE = 0.90f
    const val UNMOUNT_EXIT_MS = 260L

    fun popupScale(progress: Float, opening: Boolean): Float {
        val p = progress.coerceIn(0f, 1.15f)
        val anchorScale = if (opening) POPUP_ENTER_INITIAL_SCALE else POPUP_EXIT_TARGET_SCALE
        return lerp(anchorScale, 1f, p)
    }

    fun popupTransformOrigin(
        alignEnd: Boolean,
        belowAnchor: Boolean,
        isRtl: Boolean,
    ): TransformOrigin {
        val effectiveEnd = if (isRtl) !alignEnd else alignEnd
        return TransformOrigin(
            pivotFractionX = if (effectiveEnd) 1f else 0f,
            pivotFractionY = if (belowAnchor) 0f else 1f,
        )
    }

    fun shouldUnmount(wantPopup: Boolean, progress: Float): Boolean =
        !wantPopup && progress <= PROGRESS_VISIBILITY_THRESHOLD

    fun unmountDelayMs(pace: Float, reduceMotion: Boolean): Long =
        if (reduceMotion) {
            MornyeMotion.OVERLAY_REDUCED_FADE_MS.toLong()
        } else {
            com.music.bitchord.ui.motion.scaleMillis(UNMOUNT_EXIT_MS.toInt(), pace).toLong()
        }
}

/**
 * Keeps the last non-null popup payload latched through its exit curve without collapsing layout
 * bounds, disables pointer interaction as soon as [item] becomes null (`interactive = wantPopup`),
 * and notifies [onDismissComplete] after settling closed.
 */
@Composable
fun <T : Any> LatchedPopupContainer(
    item: T?,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    scrimColor: Color = Color.Black.copy(alpha = 0.45f),
    alignment: Alignment = Alignment.Center,
    alignEnd: Boolean = false,
    belowAnchor: Boolean = true,
    useAnchorOrigin: Boolean = false,
    enterToken: MornyeSpringToken = MornyeMotion.FAST,
    onDismissComplete: (() -> Unit)? = null,
    content: @Composable BoxScope.(item: T, interactive: Boolean, progress: Float) -> Unit,
) {
    var latched by remember { mutableStateOf<T?>(null) }
    if (item != null && latched != item) {
        SideEffect { latched = item }
    }
    val current = item ?: latched ?: return
    val wantPopup = item != null
    var openingDir by remember { mutableStateOf(wantPopup) }
    if (wantPopup) {
        openingDir = true
    }

    val pace = rememberMotionPace()
    val reduceMotion = rememberReduceMotion()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val origin = remember(useAnchorOrigin, alignEnd, belowAnchor, isRtl) {
        if (useAnchorOrigin) {
            KaraokePopupMotion.popupTransformOrigin(
                alignEnd = alignEnd,
                belowAnchor = belowAnchor,
                isRtl = isRtl,
            )
        } else {
            TransformOrigin.Center
        }
    }

    val progress = remember { Animatable(0f) }
    LaunchedEffect(wantPopup, pace, reduceMotion) {
        if (wantPopup) {
            openingDir = true
            val enterSpec: FiniteAnimationSpec<Float> = if (reduceMotion) {
                MornyeMotion.overlayFadeInSpec(pace = pace, reduceMotion = true)
            } else {
                MornyeMotion.progressSpringSpec(enterToken, pace = pace, reduceMotion = false)
            }
            progress.animateTo(1f, enterSpec)
        } else {
            openingDir = false
            progress.animateTo(
                0f,
                MornyeMotion.overlayFadeOutSpec(pace = pace, reduceMotion = reduceMotion),
            )
            latched = null
            onDismissComplete?.invoke()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val p = progress.value.coerceIn(0f, 1f)
                if (p > 0f && scrimColor.alpha > 0f) {
                    drawRect(scrimColor.copy(alpha = scrimColor.alpha * p))
                }
            }
            .then(
                if (wantPopup) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = alignment,
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                val p = progress.value
                alpha = p.coerceIn(0f, 1f)
                transformOrigin = origin
                if (!reduceMotion) {
                    val s = KaraokePopupMotion.popupScale(p, opening = openingDir)
                    scaleX = s
                    scaleY = s
                }
            },
        ) {
            content(current, wantPopup, progress.value)
        }
    }
}

@Composable
fun rememberLatchedDismissVisible(
    requestedVisible: Boolean,
    pace: Float,
    reduceMotion: Boolean,
    onFullyDismissed: () -> Unit,
): Boolean {
    var mounted by remember { mutableStateOf(requestedVisible) }
    LaunchedEffect(requestedVisible, pace, reduceMotion) {
        if (requestedVisible) {
            mounted = true
        } else if (mounted) {
            delay(KaraokePopupMotion.unmountDelayMs(pace = pace, reduceMotion = reduceMotion))
            mounted = false
            onFullyDismissed()
        }
    }
    return requestedVisible || mounted
}
