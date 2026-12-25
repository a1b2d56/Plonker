package com.music.bitchord.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.PROGRESS_VISIBILITY_THRESHOLD
import com.music.bitchord.ui.motion.rememberMotionPace
import com.music.bitchord.ui.motion.rememberReduceMotion
import kotlinx.coroutines.delay

/**
 * The white thumb glides on a tap and lifts under a sustained touch or drag.
 *
 * Plain drawing only — a track, a thumb, a shadow. Every settings page has a
 * column of these, and anything heavier per switch is paid that many times
 * over on every scroll frame.
 *
 * It takes Material3's `Switch` call shape so a settings row adopts it by name
 * alone. [thumbContent] and [colors] are accepted and ignored: on is iOS green
 * whatever the theme's accent — the one place the platform keeps its own
 * colour, and the reason it reads as a switch.
 *
 * A null [onCheckedChange] makes it a read-out, the way M3's does: the row
 * around it owns the tap.
 *
 * Interactive, it takes up M3's 48dp touch target around the drawn capsule, as
 * M3's does. The settings rows were spaced around that height — a sub-row has
 * no top padding of its own — and without it they close up on each other.
 *
 * It buzzes when [checked] flips rather than when it is tapped: most rows also
 * toggle from their own `onClick`, which never passes through here, and the
 * value changing is the one thing every path has in common.
 */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") colors: SwitchColors? = null,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val pace = rememberMotionPace()
    val reduceMotion = rememberReduceMotion()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var dragging by remember { mutableStateOf(false) }
    // A quick drag can begin and end between two compositions.
    var gesture by remember { mutableIntStateOf(0) }
    // The finger and the release animation own the same position. A drag can
    // interrupt a tap, and the release always starts from the last visible frame.
    var fraction by remember { mutableFloatStateOf(if (checked) 1f else 0f) }
    var velocity by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(checked, dragging, gesture, pace, reduceMotion) {
        val target = if (checked) 1f else 0f
        if (dragging) return@LaunchedEffect
        if (fraction == target || reduceMotion) {
            fraction = target
            velocity = 0f
            return@LaunchedEffect
        }
        animate(
            initialValue = fraction,
            targetValue = target,
            initialVelocity = MornyeMotion.SNAPPY.settleVelocity(target - fraction, velocity, pace),
            animationSpec = MornyeMotion.snappySpring(
                pace = pace,
                visibilityThreshold = PROGRESS_VISIBILITY_THRESHOLD,
            ),
        ) { value, speed ->
            if (!dragging) {
                fraction = value.coerceIn(0f, 1f)
                velocity = speed
            }
        }
        velocity = 0f
    }
    var lifted by remember { mutableStateOf(false) }
    LaunchedEffect(pressed, dragging, enabled, reduceMotion) {
        // A tap should just change sides. Wait for a real hold before lifting.
        if (pressed && !dragging && enabled && !reduceMotion && !lifted) delay(200)
        lifted = (pressed || dragging) && enabled && !reduceMotion
    }
    val pressedScale = animateFloatAsState(
        targetValue = if (lifted && !reduceMotion) 1.18f else 1f,
        animationSpec = MornyeMotion.controlSpec(if (lifted) 150 else 250, pace, reduceMotion),
        label = "iosSwitchLift",
    )
    val active = if (dark) Color(0xFF30D158) else Color(0xFF34C759)
    val inactive = Color(0xFF8E8E93).copy(alpha = if (dark) 0.36f else 0.22f)
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val travelPx = with(LocalDensity.current) { (TrackWidth - ThumbWidth - ThumbPadding * 2).toPx() }
    val currentChecked by rememberUpdatedState(checked)
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    val currentLtr by rememberUpdatedState(ltr)

    val haptics = rememberHaptics()
    // Skips the first run, so a switch scrolling into view stays quiet.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(checked) {
        if (settled) haptics.play(Haptic.Tick)
        settled = true
    }

    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .then(
                if (onCheckedChange != null) {
                    Modifier
                        .minimumInteractiveComponentSize()
                        .pointerInput(enabled, travelPx) {
                            if (!enabled || travelPx <= 0f) return@pointerInput
                            val tracker = VelocityTracker()
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    gesture++
                                    dragging = true
                                    velocity = 0f
                                    tracker.resetTracking()
                                },
                                onDragCancel = {
                                    velocity = 0f
                                    dragging = false
                                },
                                onDragEnd = {
                                    val targetChecked = fraction >= 0.5f
                                    val speed = tracker.calculateVelocity().x / travelPx
                                    velocity = if (currentLtr) speed else -speed
                                    dragging = false
                                    if (targetChecked != currentChecked) {
                                        currentOnCheckedChange?.invoke(targetChecked)
                                    }
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    change.consume()
                                    val signedDelta = if (currentLtr) dragAmount else -dragAmount
                                    fraction = (fraction + signedDelta / travelPx).coerceIn(0f, 1f)
                                },
                            )
                        }
                        .toggleable(
                            value = checked,
                            enabled = enabled,
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Switch,
                            onValueChange = onCheckedChange,
                        )
                } else {
                    Modifier
                },
            )
            .size(TrackWidth, TrackHeight)
            .drawBehind {
                // Match the visible thumb, even while a drag reverses direction.
                drawRoundRect(lerp(inactive, active, fraction), cornerRadius = CornerRadius(size.height / 2f))
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .graphicsLayer {
                    val travel = (TrackWidth - ThumbWidth - ThumbPadding * 2).toPx()
                    val x = ThumbPadding.toPx() + travel * fraction
                    translationX = if (ltr) x else -x
                    scaleX = pressedScale.value
                    scaleY = pressedScale.value
                }
                .size(ThumbWidth, ThumbHeight)
                .shadow(2.dp, CircleShape)
                .background(Color.White, CircleShape),
        )
    }
}

private val TrackWidth = 63.dp
private val TrackHeight = 28.dp
private val ThumbWidth = 37.dp
private val ThumbHeight = 24.dp
private val ThumbPadding = 2.dp
