package com.music.bitchord.ui.components

import android.os.Build
import android.graphics.RenderNode
import androidx.annotation.RequiresApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas

/**
 * Isolates continuously updating surfaces (such as video/canvas TextureViews)
 * inside a bounds-clipped [RenderNode] so each frame dirties only its own
 * rectangle instead of repainting the whole window and re-blurring glass layers.
 */
fun Modifier.damageBoundary(): Modifier =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        this
    } else {
        drawWithCache {
            val width = size.width.toInt()
            val height = size.height.toInt()
            val node = if (width > 0 && height > 0) createDamageNode(width, height) else null
            onDrawWithContent {
                val target = drawContext.canvas
                if (node == null || !target.nativeCanvas.isHardwareAccelerated) {
                    drawContent()
                    return@onDrawWithContent
                }
                drawContext.canvas = Canvas(node.beginRecording())
                try {
                    drawContent()
                } finally {
                    drawContext.canvas = target
                    node.endRecording()
                }
                target.nativeCanvas.drawRenderNode(node)
            }
        }.graphicsLayer()
    }

@RequiresApi(Build.VERSION_CODES.Q)
private fun createDamageNode(width: Int, height: Int): RenderNode =
    RenderNode("DamageBoundary").apply {
        setPosition(0, 0, width, height)
        setClipToBounds(true)
    }
