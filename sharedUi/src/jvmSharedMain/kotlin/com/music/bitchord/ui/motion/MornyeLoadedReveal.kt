package com.music.bitchord.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.music.bitchord.data.model.UiState

/**
 * Animates freshly loaded content softly from `0.15f -> 1.0f` via `effectsSpring` only after a
 * real [UiState.Loading] phase was observed. Pre-cached or synchronous `UiState.Success` data
 * renders at `alpha = 1.0f` immediately from Frame 0 with zero flicker.
 */
@Composable
fun rememberMornyeLoadedAlphaState(state: UiState<*>): State<Float> =
    rememberMornyeLoadedAlphaState(
        loading = state is UiState.Loading,
        ready = state is UiState.Success,
    )

@Composable
fun rememberMornyeLoadedAlphaState(
    loading: Boolean,
    ready: Boolean,
): State<Float> {
    val reduceMotion = rememberReduceMotion()
    val pace = rememberMotionPace()
    var sawLoading by remember { mutableStateOf(loading) }
    val alpha = remember { Animatable(1f) }

    LaunchedEffect(loading, ready, reduceMotion, pace) {
        if (loading) {
            sawLoading = true
        } else if (ready && sawLoading) {
            sawLoading = false
            if (reduceMotion) {
                alpha.snapTo(1f)
            } else {
                if (alpha.value >= 0.999f || alpha.value < 0.15f) {
                    alpha.snapTo(0.15f)
                }
                alpha.animateTo(
                    targetValue = 1f,
                    animationSpec = MornyeMotion.effectsSpring(
                        pace = pace,
                        reduceMotion = false,
                        visibilityThreshold = PROGRESS_VISIBILITY_THRESHOLD,
                    ),
                )
            }
        } else if (!loading && alpha.value < 0.999f) {
            alpha.snapTo(1f)
        }
    }

    return alpha.asState()
}

/** Applies loaded-reveal opacity in the Draw phase so child lists never recompose per frame. */
fun Modifier.mornyeLoadedReveal(alpha: State<Float>): Modifier =
    graphicsLayer { this.alpha = alpha.value }
