package com.music.bitchord.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.music.bitchord.ui.motion.PROGRESS_VISIBILITY_THRESHOLD
import kotlinx.coroutines.flow.distinctUntilChanged

internal const val UNDERLAY_MIN_SCALE = 0.94f
internal const val UNDERLAY_MAX_CORNER_DP = 18f
internal const val UNDERLAY_MAX_SCRIM_ALPHA = 0.48f
internal const val UNDERLAY_PAUSE_BARS_THRESHOLD = 0.2f

private val UnderlayTopCenterOrigin = TransformOrigin(0.5f, 0f)

@Immutable
internal data class OverlayUnderlayTransform(
    val scale: Float,
    val translationY: Float,
    val cornerRadiusDp: Float,
    val scrimAlpha: Float,
    val shouldClip: Boolean,
)

internal fun computeOverlayUnderlayTransform(
    depth: Float,
    statusBarTopPx: Float,
): OverlayUnderlayTransform {
    val d = depth.coerceIn(0f, 1f)
    if (d <= PROGRESS_VISIBILITY_THRESHOLD) {
        return OverlayUnderlayTransform(
            scale = 1f,
            translationY = 0f,
            cornerRadiusDp = 0f,
            scrimAlpha = 0f,
            shouldClip = false,
        )
    }
    return OverlayUnderlayTransform(
        scale = lerp(1f, UNDERLAY_MIN_SCALE, d),
        translationY = statusBarTopPx * d,
        cornerRadiusDp = UNDERLAY_MAX_CORNER_DP * d,
        scrimAlpha = UNDERLAY_MAX_SCRIM_ALPHA * d,
        shouldClip = true,
    )
}

/**
 * Coordinates live fractional depth `[0f, 1f]` from floating full-height sheets (like Settings)
 * so the main scaffold scales back, rounds its corners, dims smoothly, and pauses active bar
 * equalizers purely in the Draw phase without per-frame root recompositions.
 */
@Stable
class OverlayUnderlayController {
    private val depthProviders = mutableStateMapOf<Any, () -> Float>()

    fun registerDepthProvider(id: Any, depthProvider: () -> Float) {
        depthProviders[id] = depthProvider
    }

    fun unregisterDepthProvider(id: Any) {
        depthProviders.remove(id)
    }

    fun liveDepthProgress(): Float {
        var maxDepth = 0f
        for (provider in depthProviders.values) {
            val value = provider().coerceIn(0f, 1f)
            if (value > maxDepth) maxDepth = value
        }
        return maxDepth
    }
}

@Composable
fun rememberOverlayUnderlayController(): OverlayUnderlayController =
    remember { OverlayUnderlayController() }

val LocalOverlayUnderlayController = compositionLocalOf<OverlayUnderlayController?> { null }

/**
 * Wraps the main scaffold content so foreground modal cards (such as `SettingsSheetHost`) smoothly
 * recede the underlying app via GPU-clipped `RoundedCornerShape`, top-aligned scaling, and a dim
 * scrim. Both layers follow depth without re-recording the page's draw commands.
 */
@Composable
fun OverlayUnderlayContainer(
    controller: OverlayUnderlayController,
    onPauseBarsChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()

    LaunchedEffect(controller) {
        snapshotFlow { controller.liveDepthProgress() > UNDERLAY_PAUSE_BARS_THRESHOLD }
            .distinctUntilChanged()
            .collect { shouldPause ->
                onPauseBarsChanged(shouldPause)
            }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val transform = computeOverlayUnderlayTransform(
                        depth = controller.liveDepthProgress(),
                        statusBarTopPx = statusBarTopPx,
                    )
                    if (!transform.shouldClip) {
                        scaleX = 1f
                        scaleY = 1f
                        translationY = 0f
                        clip = false
                    } else {
                        transformOrigin = UnderlayTopCenterOrigin
                        scaleX = transform.scale
                        scaleY = transform.scale
                        translationY = transform.translationY
                        shape = RoundedCornerShape(transform.cornerRadiusDp.dp)
                        clip = true
                    }
                },
        ) {
            content()

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        val transform = computeOverlayUnderlayTransform(
                            depth = controller.liveDepthProgress(),
                            statusBarTopPx = statusBarTopPx,
                        )
                        alpha = transform.scrimAlpha
                    }
                    .background(Color.Black),
            )
        }
    }
}
