package com.music.bitchord.ui.graphics

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/**
 * Fades what is drawn here out toward its start and end edges, each over
 * [width] along [smootherStep] — the way Apple lets a line too long for its
 * space run out, rather than ending it in an ellipsis or cutting it square.
 *
 * [start] and [end] are how much of each fade is on, from 0 to 1. They are read
 * as it draws, so a crawling line can bring its leading fade in as it moves
 * without recomposing anything.
 *
 * It draws into an offscreen layer of its own and erases from that, so it
 * belongs on the content that fades, never on a surface the content sits over.
 */
fun Modifier.fadingEdges(width: Dp, start: () -> Float = NoFade, end: () -> Float = NoFade): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val fade = width.toPx().coerceAtMost(size.width / 2f)
            // Erasing all of the content at the edge and none of it a fade in.
            val leftBrush = Brush.horizontalGradient(*BLACK_SMOOTHER_STEP_OUT_STOPS, startX = 0f, endX = fade)
            val rightBrush = Brush.horizontalGradient(
                *BLACK_SMOOTHER_STEP_OUT_STOPS,
                startX = size.width,
                endX = size.width - fade,
            )
            val rtl = layoutDirection == LayoutDirection.Rtl
            onDrawWithContent {
                drawContent()
                val left = (if (rtl) end() else start()).coerceIn(0f, 1f)
                if (left > 0f) {
                    drawRect(leftBrush, Offset.Zero, Size(fade, size.height), alpha = left, blendMode = BlendMode.DstOut)
                }
                val right = (if (rtl) start() else end()).coerceIn(0f, 1f)
                if (right > 0f) {
                    drawRect(
                        rightBrush,
                        Offset(size.width - fade, 0f),
                        Size(fade, size.height),
                        alpha = right,
                        blendMode = BlendMode.DstOut,
                    )
                }
            }
        }

private val NoFade = { 0f }
