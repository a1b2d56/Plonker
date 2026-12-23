package com.music.bitchord.ui.components

import androidx.activity.BackEventCompat
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Transform applied to the foreground destination while a predictive back
 * gesture is active.
 */
data class PredictiveBackTransform(
    val scale: Float,
    val translationX: Float,
    val translationY: Float,
    val cornerRadius: Dp,
)

/**
 * Computes Material-aligned predictive back geometry anchored away from the
 * swiped edge so the underlying screen peeks from the dragged side.
 */
fun computePredictiveBackTransform(
    progress: Float,
    swipeEdge: Int,
    touchYFraction: Float,
    widthPx: Float,
    heightPx: Float,
    edgeMarginPx: Float,
): PredictiveBackTransform {
    val p = progress.coerceIn(0f, 1f)
    if (p == 0f) {
        return PredictiveBackTransform(
            scale = 1f,
            translationX = 0f,
            translationY = 0f,
            cornerRadius = 0.dp,
        )
    }
    val scale = 1f - 0.08f * p
    val maxShiftX = (0.16f * widthPx - edgeMarginPx).coerceAtLeast(0f)
    val shiftX = maxShiftX * p
    val translationX = if (swipeEdge == BackEventCompat.EDGE_RIGHT) -shiftX else shiftX
    val verticalBias = (touchYFraction.coerceIn(0f, 1f) - 0.5f) * 2f
    val maxShiftY = (0.04f * heightPx - edgeMarginPx).coerceAtLeast(0f)
    val translationY = verticalBias * maxShiftY * p
    return PredictiveBackTransform(
        scale = scale,
        translationX = translationX,
        translationY = translationY,
        cornerRadius = (28f * p).dp,
    )
}
