package com.music.bitchord.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.rememberMotionPace
import com.music.bitchord.ui.motion.rememberReduceMotion

/** How far a pressed tile or pill gives under the finger. */
const val TILE_PRESS_SCALE = 0.96f

/** The same give for a panel that spans the page, where 4% of its width would lurch. */
const val WIDE_PRESS_SCALE = 0.98f

/**
 * A press's scale: [pressedScale] while [pressed], back to 1 when it lets go,
 * on the card spring. Held at 1 under Reduce animation (see [LocalUiMotion]).
 */
@Composable
fun animatePressScale(pressed: Boolean, pressedScale: Float = TILE_PRESS_SCALE): State<Float> {
    val reduceMotion = rememberReduceMotion()
    val pace = rememberMotionPace()
    return animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) pressedScale else 1f,
        animationSpec = if (pressed) {
            MornyeMotion.fastSpring(pace = pace, reduceMotion = reduceMotion)
        } else {
            MornyeMotion.glassPressSpring(pace = pace, reduceMotion = reduceMotion)
        },
        label = "pressScale",
    )
}

/** Applies a press scale [State] inside a `graphicsLayer` so animation ticks stay out of composition. */
@Composable
fun Modifier.pressScaleLayer(scale: State<Float>): Modifier {
    val block = remember<GraphicsLayerScope.() -> Unit>(scale) {
        {
            val s = scale.value
            scaleX = s
            scaleY = s
        }
    }
    return graphicsLayer(block)
}

/**
 * Shrinks this a touch while [interaction] is pressed, as a UIKit cell or
 * button gives under the finger, and springs back on release.
 *
 * It only watches: whatever clickable shares [interaction] still takes the tap.
 * A clickable inside a scrolling list reports its press only after a short
 * wait, so a fling never makes the tiles it passes over flinch. Put this
 * ahead of the surface's clip and background, so the whole surface gives
 * rather than its contents inside a fixed frame. The scale is read on the
 * draw phase alone.
 */
@Composable
fun Modifier.pressBounce(
    interaction: InteractionSource,
    pressedScale: Float = TILE_PRESS_SCALE,
): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    return pressScaleLayer(animatePressScale(pressed, pressedScale))
}

/**
 * How far a bare glyph gives under the finger. More than a tile's: a glyph has
 * no surface of its own to show the press on, so its size is all that says it.
 */
const val GLYPH_PRESS_SCALE = 0.92f

/** The glyph spring, shared with whatever swaps one glyph for another. */
const val GLYPH_SPRING_DAMPING = 1f
const val GLYPH_SPRING_STIFFNESS = 500f

/**
 * [pressBounce] for the player's glyphs: a little more give than tiles.
 * The release uses the same smooth return as the larger controls,
 * keeping the glyph centred.
 */
@Composable
fun Modifier.glyphPressBounce(
    interaction: InteractionSource,
    pressedScale: Float = GLYPH_PRESS_SCALE,
): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val reduceMotion = rememberReduceMotion()
    val pace = rememberMotionPace()
    val scale = animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) pressedScale else 1f,
        animationSpec = if (pressed) {
            MornyeMotion.fastSpring(pace = pace, reduceMotion = reduceMotion)
        } else {
            MornyeMotion.glassPressSpring(pace = pace, reduceMotion = reduceMotion)
        },
        label = "glyphPressScale",
    )
    return pressScaleLayer(scale)
}
