package com.music.bitchord.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.rememberMotionPace
import com.music.bitchord.ui.motion.rememberReduceMotion

const val MORNYE_GLASS_SCALE = 0.968f
const val MORNYE_LIQUID_GLASS_PILL_SCALE = 1.03f

/**
 * Tactile Liquid Glass press feedback watching [PointerEventPass.Initial] without consuming events.
 * Compresses or swells purely in the Draw phase (`graphicsLayer`), using `fastSpring` on press
 * and `glassPressSpring` on release, releasing cleanly when a scroll claims the gesture.
 */
@Composable
fun Modifier.mornyeGlassPress(
    pressedScale: Float = MORNYE_GLASS_SCALE,
    enabled: Boolean = true,
): Modifier {
    val reduceMotion = rememberReduceMotion()
    val pace = rememberMotionPace()
    if (!enabled || reduceMotion) return this

    var pressed by remember { mutableStateOf(false) }
    val scale = remember { Animatable(1f) }

    LaunchedEffect(pressed, pressedScale, pace) {
        val target = if (pressed) pressedScale else 1f
        val spec = if (pressed) {
            MornyeMotion.fastSpring<Float>(pace = pace)
        } else {
            MornyeMotion.glassPressSpring(pace = pace)
        }
        scale.animateTo(target, animationSpec = spec)
    }

    return this
        .graphicsLayer {
            val s = scale.value
            scaleX = s
            scaleY = s
        }
        .pointerInput(enabled) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pressed = true
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val scrolled = event.changes.any { it.isConsumed && it.position != it.previousPosition }
                        if (scrolled || event.changes.none { it.pressed }) break
                    }
                } finally {
                    pressed = false
                }
            }
        }
}
