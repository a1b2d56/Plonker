package com.music.bitchord.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.music.bitchord.ui.components.CARD_ZOOM_GONE_AT
import com.music.bitchord.ui.components.CARD_ZOOM_SOLID_AT
import com.music.bitchord.ui.components.CardZoomBounds
import com.music.bitchord.ui.components.CardZoomClipShape
import com.music.bitchord.ui.components.CardZoomPose
import com.music.bitchord.ui.components.computeCardZoomPose
import com.music.bitchord.ui.components.lerpCardZoomPose
import kotlin.math.min

private val ZoomTopCenterOrigin = TransformOrigin(0.5f, 0f)

/**
 * Renders an incoming or outgoing card-zoom destination over a scrim using Mornye's `_zoomPose`
 * math, or smoothly blends from a frozen Predictive Back / edge-swipe pose into card closing.
 */
@Composable
internal fun BoxScope.MornyeZoomDetailOverlay(
    readPose: () -> CardZoomPose?,
    scrimColor: Color = Color.Black,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier.fillMaxSize().drawBehind {
            val opacity = readPose()?.scrimAlpha ?: 0f
            if (opacity > 0.001f) drawRect(scrimColor, alpha = opacity)
        },
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val pose = readPose() ?: return@graphicsLayer
                transformOrigin = ZoomTopCenterOrigin
                scaleX = pose.scale
                scaleY = pose.scale
                translationX = pose.translationX
                translationY = pose.translationY
                alpha = pose.contentAlpha
                if (pose.clipHeightFraction < 0.999f || pose.clipCornerRadiusPx > 0.5f) {
                    shape = CardZoomClipShape(
                        heightFraction = pose.clipHeightFraction,
                        cornerRadiusPx = pose.clipCornerRadiusPx,
                    )
                    clip = true
                } else {
                    clip = false
                }
            },
    ) {
        content()
    }
}

internal fun resolveActiveZoomPose(
    progress: Float,
    source: CardZoomBounds,
    hostWidthPx: Float,
    hostHeightPx: Float,
    hostTopLeftInWindow: Offset,
    isClosing: Boolean,
    frozenSwipePose: CardZoomPose?,
): CardZoomPose {
    if (frozenSwipePose != null && isClosing) {
        val targetClosedPose = computeCardZoomPose(
            progress = 0f,
            source = source,
            hostWidthPx = hostWidthPx,
            hostHeightPx = hostHeightPx,
            hostTopLeftInWindow = hostTopLeftInWindow,
            isClosing = true,
        )
        val p = progress.coerceIn(0f, 1f)
        val closeFraction = 1f - p
        val blended = lerpCardZoomPose(
            start = frozenSwipePose,
            stop = targetClosedPose,
            fraction = closeFraction,
        )
        // Keep the returning sheet solid while shrinking down onto its source card so it reads as
        // a true reverse zoom instead of fading diagonally from frame 0.
        val zoomAlpha = ((p - CARD_ZOOM_GONE_AT) / (CARD_ZOOM_SOLID_AT - CARD_ZOOM_GONE_AT))
            .coerceIn(0f, 1f)
        return blended.copy(
            contentAlpha = min(frozenSwipePose.contentAlpha, zoomAlpha),
        )
    }
    return computeCardZoomPose(
        progress = progress,
        source = source,
        hostWidthPx = hostWidthPx,
        hostHeightPx = hostHeightPx,
        hostTopLeftInWindow = hostTopLeftInWindow,
        isClosing = isClosing,
    )
}
