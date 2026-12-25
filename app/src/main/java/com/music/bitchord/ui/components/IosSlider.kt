package com.music.bitchord.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.PROGRESS_VISIBILITY_THRESHOLD
import com.music.bitchord.ui.motion.rememberMotionPace
import com.music.bitchord.ui.motion.rememberReduceMotion
import com.music.bitchord.ui.player.SliderDetents
import com.music.bitchord.ui.player.drawSliderTicks
import kotlin.math.abs
import kotlin.math.roundToInt

/** Material handles gestures, snapping, keys and accessibility. All visuals share one draw pass. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IosSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    activeColor: Color = Color.White,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
    thumbColor: Color = Color.White,
    trackHeight: Dp = 6.dp,
    thumbWidth: Dp = 37.dp,
    thumbHeight: Dp = 24.dp,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    valueLabel: String? = null,
) {
    val haptics = rememberHaptics()
    val pace = rememberMotionPace()
    val reduceMotion = rememberReduceMotion()
    val lightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    var held by remember { mutableStateOf(false) }
    val lift by animateFloatAsState(
        targetValue = if (enabled && held) 1f else 0f,
        animationSpec = MornyeMotion.controlSpec(if (held) 150 else 220, pace, reduceMotion),
        label = "sliderLift",
    )

    val span = valueRange.endInclusive - valueRange.start
    fun fractionOf(v: Float) = if (span > 0f) ((v - valueRange.start) / span).coerceIn(0f, 1f) else 0f
    fun detentOf(v: Float, heldEdge: Int = 0) = if (steps > 0) {
        SliderDetents.step(fractionOf(v), steps)
    } else {
        SliderDetents.edge(fractionOf(v), heldEdge)
    }
    val lastDetent = remember(valueRange, steps) { intArrayOf(detentOf(value)) }
    val measurer = rememberTextMeasurer()
    val inactiveDot = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
    val activeDot = if (activeColor.luminance() > 0.18f) Color.Black else Color.White
    val labelStyle = MaterialTheme.typography.labelMedium.copy(
        fontSize = 13.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = Color.Black,
    )

    Slider(
        value = value,
        onValueChange = { next ->
            val detent = detentOf(next, lastDetent[0])
            if (detent != lastDetent[0]) {
                if (steps > 0 || detent != 0) haptics.play(Haptic.Tick)
                lastDetent[0] = detent
            }
            onValueChange(next)
        },
        modifier = modifier
            .semantics { if (valueLabel != null) stateDescription = valueLabel }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                // Observe one uninterrupted hold. A press can be cancelled when the
                // slider starts dragging, so switching between interactions can flash.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    held = true
                    try {
                        var horizontal = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!pointer.pressed) break
                            if (!horizontal) {
                                val delta = pointer.position - down.position
                                if (delta.getDistance() > viewConfiguration.touchSlop) {
                                    if (abs(delta.y) > abs(delta.x)) break
                                    horizontal = true
                                }
                            }
                        }
                    } finally {
                        held = false
                    }
                }
            },
        enabled = enabled,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = {
            haptics.play(Haptic.Select)
            onValueChangeFinished?.invoke()
        },
        interactionSource = interactionSource,
        // Measuring an expanding thumb would move both endpoints under the finger.
        thumb = { Spacer(Modifier.size(thumbWidth, thumbHeight)) },
        track = { state ->
            val target = fractionOf(state.value)
            val position = if (steps > 0 && !reduceMotion) {
                animateFloatAsState(
                    targetValue = target,
                    animationSpec = MornyeMotion.effectsFastSpring(pace, visibilityThreshold = PROGRESS_VISIBILITY_THRESHOLD),
                    label = "sliderStep",
                )
            } else null
            Spacer(
                Modifier.fillMaxWidth().height(thumbHeight).drawWithCache {
                    // Material insets the travel by half a thumb at either end.
                    val inset = thumbWidth.toPx() / 2f
                    val base = Size(thumbWidth.toPx(), thumbHeight.toPx())
                    val gloss = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.34f),
                        0.22f to Color.White.copy(alpha = 0.08f),
                        0.55f to Color.White.copy(alpha = 0.025f),
                        1f to Color.White.copy(alpha = 0.20f),
                        endY = base.height,
                    )
                    val tip = Path()
                    val railOutline = Stroke(1.5.dp.toPx())
                    val labelConstraints = Constraints(
                        maxWidth = (size.width + 2 * inset - 16.dp.toPx()).roundToInt().coerceAtLeast(1),
                    )
                    onDrawBehind {
                        val amount = lift.coerceIn(0f, 1f)
                        val fraction = position?.value?.coerceIn(0f, 1f) ?: target
                        val rtl = layoutDirection == LayoutDirection.Rtl
                        val x = size.width * if (rtl) 1f - fraction else fraction
                        val thickness = trackHeight.toPx() * (1f + 0.5f * amount)
                        val radius = CornerRadius(thickness / 2f)
                        val y = center.y - thickness / 2f
                        drawRoundRect(
                            inactiveColor, Offset(-inset, y), Size(size.width + 2 * inset, thickness), radius,
                        )
                        val fillOrigin = Offset(if (rtl) x else -inset, y)
                        val fillSize = Size(size.width * fraction + inset, thickness)
                        if (lightSurface) {
                            drawRoundRect(
                                Color.Black.copy(alpha = 0.32f), fillOrigin, fillSize, radius, style = railOutline,
                            )
                        }
                        drawRoundRect(activeColor, fillOrigin, fillSize, radius)
                        if (steps > 0) {
                            drawSliderTicks(
                                divisions = steps + 1, // Compose counts interior stops.
                                fraction = fraction,
                                active = activeDot.copy(alpha = 0.48f),
                                inactive = inactiveDot,
                                reversed = rtl,
                            )
                        }
                        val growth = 1f + 0.55f * amount
                        translate(x - inset, center.y - base.height / 2f) {
                            scale(growth, pivot = Offset(inset, base.height / 2f)) {
                                drawSliderThumb(base, thumbColor, gloss, amount)
                            }
                        }
                        if (valueLabel != null && amount > 0f) {
                            val text = measurer.measure(
                                valueLabel, style = labelStyle, constraints = labelConstraints,
                                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                            )
                            drawSliderLabel(text, x, inset, base.height * growth / 2f, amount, tip)
                        }
                    }
                },
            )
        },
    )
}

private fun DrawScope.drawSliderThumb(base: Size, color: Color, gloss: Brush, lift: Float) {
    val radius = CornerRadius(base.height / 2f)
    // A continuous highlight and rim keep the lens visible as the opaque fill clears.
    drawRoundRect(
        Color.Black.copy(alpha = 0.10f), Offset(0f, 1.dp.toPx()), base, radius,
        style = Stroke(2.dp.toPx()),
    )
    drawRoundRect(color, Offset.Zero, base, radius, alpha = 1f - lift)
    drawRoundRect(gloss, Offset.Zero, base, radius, alpha = lift)
    drawRoundRect(
        Color.Black.copy(alpha = 0.1f + 0.24f * lift), Offset.Zero, base, radius,
        style = Stroke(0.65.dp.toPx()),
    )
}

private fun DrawScope.drawSliderLabel(
    text: TextLayoutResult,
    x: Float,
    inset: Float,
    thumbRadius: Float,
    alpha: Float,
    tip: Path,
) {
    val height = text.size.height + 10.dp.toPx()
    val width = (text.size.width + 16.dp.toPx()).coerceAtLeast(height)
    val left = (x - width / 2f).coerceIn(-inset, (size.width + inset - width).coerceAtLeast(-inset))
    val bottom = center.y - thumbRadius - 11.dp.toPx()
    val top = bottom - height
    val point = 5.dp.toPx()
    tip.reset()
    tip.moveTo(x - point, bottom - 1.dp.toPx())
    tip.lineTo(x, bottom + point)
    tip.lineTo(x + point, bottom - 1.dp.toPx())
    tip.close()
    val origin = Offset(left, top)
    val labelSize = Size(width, height)
    val radius = CornerRadius(height / 2f)
    // Keep the bubble and pointer distinct even against a white settings card.
    val rim = Stroke(1.5.dp.toPx())
    drawPath(tip, Color.Black, alpha = 0.24f * alpha, style = rim)
    drawRoundRect(Color.Black, origin, labelSize, radius, alpha = 0.24f * alpha, style = rim)
    drawPath(tip, Color.White, alpha = alpha)
    drawRoundRect(Color.White, origin, labelSize, radius, alpha = alpha)
    drawText(
        text,
        topLeft = Offset(left + (width - text.size.width) / 2f, top + (height - text.size.height) / 2f),
        alpha = alpha,
    )
}
