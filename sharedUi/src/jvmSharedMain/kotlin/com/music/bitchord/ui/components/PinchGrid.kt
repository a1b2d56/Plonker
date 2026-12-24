package com.music.bitchord.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.rememberMotionPace
import com.music.bitchord.ui.motion.rememberReduceMotion
import kotlinx.coroutines.launch

internal fun resolvePinchedColumns(currentColumns: Int, zoomAccumulated: Float): Int = when {
    zoomAccumulated >= 1.22f -> (currentColumns - 1).coerceIn(2, 5)
    zoomAccumulated <= 0.80f -> (currentColumns + 1).coerceIn(2, 5)
    else -> currentColumns.coerceIn(2, 5)
}

@Stable
class PinchGridState internal constructor(
    val columns: Int,
    val gridModifier: Modifier,
)

@Composable
fun rememberPinchGridState(defaultColumns: Int): PinchGridState {
    val safeDefault = defaultColumns.coerceIn(2, 5)
    var columnOverride by rememberSaveable { mutableIntStateOf(-1) }
    val columns = (if (columnOverride in 2..5) columnOverride else safeDefault).coerceIn(2, 5)
    val pulse = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val pace = rememberMotionPace()
    val reduceMotion = rememberReduceMotion()
    val haptics = rememberHaptics()
    val currentColumns by rememberUpdatedState(columns)
    val currentPace by rememberUpdatedState(pace)
    val currentReduceMotion by rememberUpdatedState(reduceMotion)

    val modifier = Modifier
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                var zoomAccum = 1f
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.count { it.pressed }
                    if (pressed == 0) break
                    if (pressed >= 2) {
                        val z = event.calculateZoom()
                        if (z != 1f) {
                            zoomAccum *= z
                            event.changes.forEach { it.consume() }
                            val nextCols = resolvePinchedColumns(currentColumns, zoomAccum)
                            if (nextCols != currentColumns) {
                                zoomAccum = 1f
                                columnOverride = nextCols
                                haptics.play(Haptic.Tick)
                                if (!currentReduceMotion) {
                                    scope.launch {
                                        pulse.snapTo(0.96f)
                                        pulse.animateTo(
                                            1f,
                                            MornyeMotion.glassMorphSpring(
                                                pace = currentPace,
                                                reduceMotion = false,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        .graphicsLayer {
            val s = pulse.value
            scaleX = s
            scaleY = s
        }

    return PinchGridState(columns = columns, gridModifier = modifier)
}
