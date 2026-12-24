package com.music.bitchord.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.util.lerp
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.PROGRESS_VISIBILITY_THRESHOLD
import com.music.bitchord.ui.motion.STEADY_WAIT_DIALOG_MS
import com.music.bitchord.ui.motion.awaitSteadyTransitionStart
import com.music.bitchord.ui.motion.rememberMotionPace
import com.music.bitchord.ui.motion.rememberReduceMotion
import dev.chrisbanes.haze.HazeState

internal const val MORNYE_DIALOG_MIN_SCALE = 0.92f
internal const val MORNYE_DIALOG_FADE_RATE_MULTIPLIER = 1.8f

@Immutable
internal data class MornyeDialogFrameStyle(
    val cardScale: Float,
    val cardAlpha: Float,
    val scrimAlphaFactor: Float,
)

/**
 * Computes card scale (`0.92f -> 1f` on the shared glass spring) and the
 * `1.8x` faster opacity curve for both scrim and card surfaces.
 */
internal fun computeMornyeDialogFrameStyle(
    progress: Float,
    reduceMotion: Boolean,
): MornyeDialogFrameStyle {
    if (reduceMotion) {
        val alpha = progress.coerceIn(0f, 1f)
        return MornyeDialogFrameStyle(
            cardScale = 1f,
            cardAlpha = alpha,
            scrimAlphaFactor = alpha,
        )
    }
    val fastAlpha = (progress * MORNYE_DIALOG_FADE_RATE_MULTIPLIER).coerceIn(0f, 1f)
    return MornyeDialogFrameStyle(
        cardScale = lerp(MORNYE_DIALOG_MIN_SCALE, 1f, progress),
        cardAlpha = fastAlpha,
        scrimAlphaFactor = fastAlpha,
    )
}

/**
 * Tracks active child dialogs/alerts opened over a parent modal sheet (e.g. `SettingsSheetHost`)
 * so the sheet suppresses root Predictive Back and swipe dismissal while a dialog is present.
 */
@Stable
class BlockingOverlayRegistry {
    private val activeTokens = mutableStateMapOf<Any, Boolean>()

    val hasBlockingOverlay: Boolean
        get() = activeTokens.isNotEmpty()

    fun acquire(token: Any) {
        activeTokens[token] = true
    }

    fun release(token: Any) {
        activeTokens.remove(token)
    }
}

val LocalBlockingOverlayRegistry = compositionLocalOf<BlockingOverlayRegistry?> { null }
val LocalPageHazeState = compositionLocalOf<HazeState?> { null }
val LocalEffectiveDialogHazeState = compositionLocalOf<HazeState?> { null }
val LocalMornyeDialogOwned = compositionLocalOf { false }
val LocalMornyeDialogCardModifier = compositionLocalOf<Modifier> { Modifier }

@Stable
class MornyeDialogPortalState {
    internal class Entry(
        val hazeState: HazeState?,
        val content: @Composable () -> Unit,
    )

    internal val entries = mutableStateMapOf<Any, Entry>()
}

val LocalMornyeDialogPortal = compositionLocalOf<MornyeDialogPortalState?> { null }

@Composable
fun MornyeDialogPortalHost(
    portalState: MornyeDialogPortalState,
    modifier: Modifier = Modifier,
) {
    val entries = portalState.entries.toList()
    if (entries.isEmpty()) return
    Box(modifier = modifier.fillMaxSize()) {
        for ((token, entry) in entries) {
            key(token) {
                CompositionLocalProvider(
                    LocalEffectiveDialogHazeState provides (entry.hazeState ?: LocalEffectiveDialogHazeState.current),
                ) {
                    entry.content()
                }
            }
        }
    }
}

@Composable
fun RegisterBlockingOverlay(active: Boolean = true) {
    val registry = LocalBlockingOverlayRegistry.current
    val token = remember { Any() }
    DisposableEffect(registry, active, token) {
        if (registry != null && active) {
            registry.acquire(token)
        }
        onDispose {
            registry?.release(token)
        }
    }
}

/**
 * Presents a dialog overlay with Mornye's `60ms` SteadyStart stabilization, `0.92f -> 1.0f`
 * `glassMorphSpring` card entrance, `fastLeavingSpec` dismissal, `1.8x` faster scrim/card fades,
 * and automatic parent-sheet back-gesture suppression via [LocalBlockingOverlayRegistry].
 */
@Composable
fun MornyeDialogOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    scrimColor: Color = SCRIM_COLOR,
    drawScrim: Boolean = true,
    dismissOnScrimTap: Boolean = true,
    registerBlocking: Boolean = true,
    content: @Composable () -> Unit,
) {
    val reduceMotion = rememberReduceMotion()
    val pace = rememberMotionPace()
    val portal = LocalMornyeDialogPortal.current
    val callerHazeState = LocalEffectiveDialogHazeState.current ?: LocalPageHazeState.current
    val token = remember { Any() }

    var retainedVisible by remember { mutableStateOf(visible) }
    if (visible) retainedVisible = true

    val progress = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            awaitSteadyTransitionStart(
                maxWaitMs = STEADY_WAIT_DIALOG_MS,
                reduceMotion = reduceMotion,
            )
            progress.animateTo(
                targetValue = 1f,
                animationSpec = if (reduceMotion) {
                    MornyeMotion.overlayFadeInSpec(pace = pace, reduceMotion = true, fast = true)
                } else {
                    MornyeMotion.glassMorphSpring(
                        pace = pace,
                        reduceMotion = false,
                        visibilityThreshold = PROGRESS_VISIBILITY_THRESHOLD,
                    )
                },
            )
        } else {
            if (progress.value > 0.001f) {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = if (reduceMotion) {
                        MornyeMotion.overlayFadeOutSpec(pace = pace, reduceMotion = true)
                    } else {
                        MornyeMotion.fastLeavingSpec(pace = pace)
                    },
                )
            }
            retainedVisible = false
        }
    }

    val activeInTree = retainedVisible || visible
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestContent by rememberUpdatedState(content)

    if (!activeInTree) {
        DisposableEffect(portal, token) {
            portal?.entries?.remove(token)
            onDispose { portal?.entries?.remove(token) }
        }
        return
    }

    val overlayContent = @Composable {
        if (registerBlocking) {
            RegisterBlockingOverlay(active = true)
        }

        BackHandler(enabled = visible, onBack = { latestOnDismiss() })

        val cardModifier = Modifier.graphicsLayer {
            val style = computeMornyeDialogFrameStyle(progress.value, reduceMotion)
            scaleX = style.cardScale
            scaleY = style.cardScale
            alpha = style.cardAlpha
        }

        val scrimModifier = if (drawScrim) {
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val style = computeMornyeDialogFrameStyle(progress.value, reduceMotion)
                    val effectiveAlpha = scrimColor.alpha * style.scrimAlphaFactor
                    if (effectiveAlpha > 0.001f) {
                        drawRect(scrimColor.copy(alpha = effectiveAlpha))
                    }
                }
                .then(
                    if (dismissOnScrimTap) {
                        Modifier.clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = { latestOnDismiss() },
                        )
                    } else {
                        Modifier
                    },
                )
        } else {
            Modifier.fillMaxSize()
        }

        Box(modifier = modifier.then(scrimModifier)) {
            CompositionLocalProvider(
                LocalMornyeDialogOwned provides true,
                LocalMornyeDialogCardModifier provides cardModifier,
                LocalIosModalScope provides null,
            ) {
                latestContent()
            }
        }
    }

    if (portal != null) {
        SideEffect {
            portal.entries[token] = MornyeDialogPortalState.Entry(
                hazeState = callerHazeState,
                content = overlayContent,
            )
        }
        DisposableEffect(portal, token) {
            onDispose {
                portal.entries.remove(token)
            }
        }
    } else {
        overlayContent()
    }
}

/** Item-latched variant keeping the last non-null [item] intact through exit animations. */
@Composable
fun <T : Any> MornyeDialogOverlay(
    item: T?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    scrimColor: Color = SCRIM_COLOR,
    drawScrim: Boolean = true,
    dismissOnScrimTap: Boolean = true,
    registerBlocking: Boolean = true,
    content: @Composable (T) -> Unit,
) {
    var retained by remember { mutableStateOf(item) }
    if (item != null && item != retained) retained = item
    MornyeDialogOverlay(
        visible = item != null,
        onDismiss = onDismiss,
        modifier = modifier,
        scrimColor = scrimColor,
        drawScrim = drawScrim,
        dismissOnScrimTap = dismissOnScrimTap,
        registerBlocking = registerBlocking,
    ) {
        retained?.let { content(it) }
    }
}

/**
 * Provides Mornye's animated scale + fade modifier for window-level `Dialog`s (e.g. `ArtistPickerDialog`,
 * `SongInfoDialog`) that sit in their own Android window rather than inside `MainActivity`'s overlay tree.
 */
@Composable
fun rememberStandaloneMornyeCardModifier(): Modifier {
    val reduceMotion = rememberReduceMotion()
    val pace = rememberMotionPace()
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        awaitSteadyTransitionStart(
            maxWaitMs = STEADY_WAIT_DIALOG_MS,
            reduceMotion = reduceMotion,
        )
        progress.animateTo(
            targetValue = 1f,
            animationSpec = if (reduceMotion) {
                MornyeMotion.overlayFadeInSpec(pace = pace, reduceMotion = true, fast = true)
            } else {
                MornyeMotion.glassMorphSpring(
                    pace = pace,
                    reduceMotion = false,
                    visibilityThreshold = PROGRESS_VISIBILITY_THRESHOLD,
                )
            },
        )
    }

    return Modifier.graphicsLayer {
        val style = computeMornyeDialogFrameStyle(progress.value, reduceMotion)
        scaleX = style.cardScale
        scaleY = style.cardScale
        alpha = style.cardAlpha
    }
}
