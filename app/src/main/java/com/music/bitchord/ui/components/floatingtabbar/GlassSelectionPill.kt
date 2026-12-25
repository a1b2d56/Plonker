/*
 * The selection pill's travel, held lift and glass-to-flat hand-off
 * are adapted from liquid_glass_easy's LiquidGlassAnimatedNavBar and
 * LiquidGlassLensMotion (pub.dev/packages/liquid_glass_easy, 4.3.4).
 * Copyright (c) 2025 Ahmed Gamil, MIT License.
 *
 * The rendering is BitChord's own, on the vendored backdrop library: the lens
 * refracts the tab bar's exported glass and its recorded tab row rather than a
 * screen capture.
 */
package com.music.bitchord.ui.components.floatingtabbar

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.LocalAppBackdrop
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.sanitizeMotionPace
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.BackdropEffectScope
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.lens
import com.music.bitchord.ui.components.backdrop.highlight.Highlight
import com.music.bitchord.ui.components.backdrop.shadow.Shadow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A small lift measured from the resting pill, independent of the bar's padding. */
internal val PILL_GROW_HEIGHT = 5.dp

/**
 * The selection pill's physics, owned by the tab bar and handed to whichever
 * pill is drawing it.
 *
 * A tap lifts the pill while it travels. At [HANDOVER_START] the lift
 * releases smoothly into the resting size. A drag holds the same lift open.
 *
 * Width and height share one lift. Direction changes preserve the pill's
 * current size without adding a second stretch as travel decelerates.
 *
 * The glass is a third, much faster spring, so the pill reads as glass almost
 * as soon as it is touched, and sheds it ([glassPresence]) from the landing
 * while the size is still settling. Once nothing is left to see, [isFlat]
 * flips and the plain pill takes over — two identical pictures, so there is
 * nothing to cross-fade.
 *
 * Positions are in tab steps: `0` is the first tab, `1` the second.
 */
@Stable
internal class GlassPillMotion(
    private val scope: CoroutineScope,
    initialIndex: Int,
) {
    /** Where the pill is drawn, in tab steps. */
    var position by mutableFloatStateOf(initialIndex.toFloat())
        private set

    var sizeLift by mutableFloatStateOf(0f)
        private set

    /** How much of the material is on, `0`..`1`. */
    var material by mutableFloatStateOf(0f)
        private set

    /** How much of the pill still reads as glass, `1` lifted to `0` flat. */
    var glassPresence by mutableFloatStateOf(0f)
        private set

    /**
     * True when there is nothing left in the pill but a flat fill at rest size,
     * where the plain pill draws exactly the same picture.
     */
    var isFlat by mutableStateOf(true)
        private set

    /** The tab the pill is headed for. */
    var index: Int = initialIndex
        private set

    /** "Reduce animation": every move lands at once, with no lift. */
    var reduceMotion: Boolean = false

    /** User motion pace multiplier applied cleanly to simulation delta time. */
    var motionPace: Float = 1f

    /** Whether the pill is allowed to lift and render 3D glass lens material. */
    var canLift: Boolean = true

    private var travelPos = initialIndex.toDouble()
    private var travelVel = 0.0
    private var travelTarget = travelPos
    private var travelFrom = travelPos
    private var travelActive = false

    private var lifted = false
    private var heldByTouch = false
    private var sizePos = 0.0
    private var sizeVel = 0.0
    private var liftPos = 0.0
    private var liftVel = 0.0

    private var dragging = false
    private var dragTarget = 0.0
    private var dragFollow = 0.0

    private var handover = 1.0

    private var running = false

    /** A tab was chosen: travel there, lifted. Re-choosing the current tab is a no-op. */
    fun animateTo(next: Int) {
        if (next == index) return
        if (reduceMotion) {
            snapTo(next)
            return
        }
        index = next
        travelActive = true
        lifted = canLift && !reduceMotion
        // Keep the current position. The next step bounds velocity for this destination.
        travelFrom = travelPos
        travelTarget = next.toDouble()
        isFlat = !canLift
        start()
    }

    /** Place the pill on [target] at rest, with no travel and no lift. */
    fun snapTo(target: Int) {
        index = target
        travelPos = target.toDouble()
        travelTarget = travelPos
        travelFrom = travelPos
        travelVel = 0.0
        travelActive = false
        dragging = false
        lifted = false
        heldByTouch = false
        sizePos = 0.0; sizeVel = 0.0
        liftPos = 0.0; liftVel = 0.0
        handover = 1.0
        publish()
        isFlat = true
    }

    /** Immediately lifts the pill on initial finger contact before drag/release. */
    fun startHold() {
        if (!canLift || reduceMotion) return
        heldByTouch = true
        lifted = true
        isFlat = false
        start()
    }

    /** Releases finger contact hold so the pill settles back down once landed. */
    fun endHold() {
        heldByTouch = false
    }

    /** A finger has picked the pill up where it stands. */
    fun startDrag() {
        dragging = true
        travelActive = false
        lifted = canLift && !reduceMotion
        dragFollow = travelPos
        dragTarget = travelPos
        travelVel = 0.0
        isFlat = !canLift
        start()
    }

    /** The finger is over [position] tab steps. */
    fun dragTo(position: Float) {
        if (dragging) dragTarget = position.toDouble()
    }

    /**
     * The finger let go and the pill is to settle on [next]. It stays lifted
     * through the snap and comes down on landing, exactly as a tap's does.
     */
    fun release(next: Int) {
        if (!dragging) return
        val from = dragFollow
        dragging = false
        index = next
        if (reduceMotion) {
            snapTo(next)
            return
        }
        travelActive = true
        travelPos = from
        travelVel = 0.0
        travelFrom = from
        travelTarget = next.toDouble()
        start()
    }

    private fun start() {
        if (running) return
        running = true
        scope.launch {
            var last = -1L
            try {
                while (true) {
                    val now = withFrameNanos { it }
                    val rawDt = if (last < 0) 0.0 else ((now - last) / 1e9).coerceAtMost(0.05)
                    val dt = rawDt * sanitizeMotionPace(motionPace).toDouble()
                    last = now
                    if (!tick(dt)) break
                }
            } finally {
                running = false
            }
        }
    }

    /** One frame of everything. False once all of it has settled. */
    private fun tick(dt: Double): Boolean {
        // 1) Travel.
        var travelSettled = true
        if (travelActive) {
            val r = springStep(travelPos, travelVel, travelTarget, dt, TRAVEL_FREQUENCY)
            travelPos = r.first
            travelVel = r.second
            travelSettled = abs(travelPos - travelTarget) < 0.003 && abs(travelVel) < 0.05
            if (travelSettled) {
                travelPos = travelTarget
                travelVel = 0.0
            }
        }

        // 2) Under a finger, chase it smoothly.
        if (dragging) {
            dragFollow += if (reduceMotion) {
                dragTarget - dragFollow
            } else {
                (dragTarget - dragFollow) * (1 - exp(-dt / FOLLOW_TAU))
            }
        }

        // 3) The lift, held for the journey and released on landing.
        if (!canLift || (!heldByTouch && !dragging && (travelSettled || travelProgress() >= HANDOVER_START))) {
            lifted = false
        }
        val liftTarget = if (canLift && lifted) 1.0 else 0.0
        springStep(sizePos, sizeVel, liftTarget, dt, LIFT_FREQUENCY).let {
            sizePos = it.first
            sizeVel = it.second
        }
        springStep(liftPos, liftVel, liftTarget, dt, MATERIAL_FREQUENCY).let {
            liftPos = it.first
            liftVel = it.second
        }
        val liftSettled = !lifted && sizePos == 0.0 && liftPos == 0.0

        // 4) The deflation outlives the spring that carried the pill there.
        if (travelActive && travelSettled && liftSettled && !dragging) {
            travelActive = false
        }

        // Blend back to the resting material while the pill settles.
        val handoverTarget = if (lifted) 0.0 else 1.0
        val tau = if (handoverTarget > handover) HANDOVER_TAU else GLASS_RETURN_TAU
        handover += (handoverTarget - handover) * (1 - exp(-dt / tau))
        if (abs(handoverTarget - handover) < 0.002) handover = handoverTarget

        val settled = !travelActive && !dragging && liftSettled && handover >= 1.0
        publish()
        isFlat = if (!canLift) true else settled
        return !settled
    }

    private fun publish() {
        position = (if (dragging) dragFollow else travelPos).toFloat()
        sizeLift = sizePos.toFloat()
        material = liftPos.coerceIn(0.0, 1.0).toFloat()
        glassPresence = (1 - handover).coerceIn(0.0, 1.0).toFloat()
    }

    private fun travelProgress(): Double {
        val span = abs(travelTarget - travelFrom)
        if (span < 1e-6) return 1.0
        return (1 - abs(travelTarget - travelPos) / span).coerceIn(0.0, 1.0)
    }

    /** The size the pill is drawn at this frame, between [rest] and [lifted]. */
    fun liveSize(rest: Size, lifted: Size): Size {
        return Size(
            rest.width + (lifted.width - rest.width) * sizeLift,
            rest.height + (lifted.height - rest.height) * sizeLift,
        )
    }

    private companion object {
        val TRAVEL_FREQUENCY = sqrt(MornyeMotion.CARRY.baseStiffness.toDouble())
        val LIFT_FREQUENCY = sqrt(MornyeMotion.GLASS_PRESS.baseStiffness.toDouble())
        const val MATERIAL_FREQUENCY = 31.6
        const val HANDOVER_START = 0.76
        const val HANDOVER_TAU = 0.065
        const val GLASS_RETURN_TAU = 0.05
        const val FOLLOW_TAU = 0.05

        /** Exact critically damped motion. Keep only momentum that can stop at the new tab. */
        fun springStep(
            x: Double,
            velocity: Double,
            target: Double,
            dt: Double,
            frequency: Double,
        ): Pair<Double, Double> {
            val offset = x - target
            val limit = -frequency * offset
            val speed = velocity.coerceIn(minOf(0.0, limit), maxOf(0.0, limit))
            val slope = speed - limit
            val decay = exp(-frequency * dt)
            val remaining = (offset + slope * dt) * decay
            val nextSpeed = (speed - frequency * slope * dt) * decay
            return if (abs(remaining) < 0.0008 && abs(nextSpeed) < 0.01) {
                target to 0.0
            } else {
                (target + remaining) to nextSpeed
            }
        }
    }
}

/**
 * Places a pill-sized child centred on [center] at [size], inside a parent it
 * matches the size of — so the pill can move and grow past that parent's
 * edges without ever changing its measured size. Both read on layout, not
 * composition, so a frame of motion is a relayout and nothing more.
 */
internal fun Modifier.pillPlacement(center: () -> Offset, size: () -> Size): Modifier =
    layout { measurable, constraints ->
        val s = size()
        val w = s.width.roundToInt().coerceAtLeast(1)
        val h = s.height.roundToInt().coerceAtLeast(1)
        val placeable = measurable.measure(Constraints.fixed(w, h))
        layout(constraints.minWidth, constraints.minHeight) {
            val c = center()
            placeable.place((c.x - w / 2f).roundToInt(), (c.y - h / 2f).roundToInt())
        }
    }

/** The flat pill: a fill and nothing else. */
@Composable
internal fun FlatSelectionPill(
    color: Color,
    modifier: Modifier,
) {
    val shape = remember { RoundedCornerShape(percent = 50) }
    Box(modifier.background(color, shape))
}

/**
 * The lifted pill: a lens over the tab bar that refracts the bar's own glass
 * and its tab row, drawn above both and free to stand past the bar's edges.
 *
 * Clear while it is lifted — the selection fill fades out as the material
 * comes on and back in as it goes — with a rim and a contact shadow that are
 * the first things shed on landing, and refraction that eases out behind them.
 * At the end of that it is drawing the bar, the fill and the tabs with no lens,
 * which is exactly what [FlatSelectionPill] under the tabs draws.
 *
 * Under [AppSettings.glassPerformance] it makes the same moves with no lens. The
 * fill stays on throughout, because with nothing bending behind it, a clear pill
 * would be a rim around nothing.
 */
@Composable
internal fun GlassSelectionPill(
    motion: GlassPillMotion,
    fillColor: Color,
    barGlass: LayerBackdrop,
    tabRow: LayerBackdrop,
    modifier: Modifier,
) {
    val page = LocalAppBackdrop.current
    val shape = remember { RoundedCornerShape(percent = 50) }
    val glassPerformance by AppSettings.glassPerformance.collectAsStateWithLifecycle()
    val backdrop = remember(page, barGlass, tabRow, fillColor, glassPerformance) {
        SelectionPillBackdrop(page, barGlass, tabRow) {
            if (glassPerformance) fillColor
            else fillColor.copy(alpha = fillColor.alpha * (1f - motion.material))
        }
    }
    // Held, so a recomposition of the bar mid-flight leaves the pill's elements
    // equal to the ones it already has. What moves is read from [motion] inside
    // them, at draw.
    val shapeBlock = remember(shape) { { shape } }
    val effects: BackdropEffectScope.() -> Unit = remember(motion, glassPerformance) {
        {
            if (!glassPerformance && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                lens(
                    refractionHeight = LENS_HEIGHT.toPx() * motion.glassPresence,
                    refractionAmount = LENS_AMOUNT.toPx() * motion.material,
                    chromaticAberration = true,
                )
            }
        }
    }
    val highlight: () -> Highlight? = remember(motion) {
        {
            val alpha = motion.material * rimOf(motion.glassPresence)
            if (alpha > 0f) Highlight.Default.copy(alpha = alpha) else null
        }
    }
    val shadow: () -> Shadow? = remember(motion) {
        {
            val alpha = motion.material * rimOf(motion.glassPresence)
            if (alpha > 0f) PILL_SHADOW.copy(alpha = alpha) else null
        }
    }
    Box(
        modifier.drawBackdrop(
            backdrop = backdrop,
            shape = shapeBlock,
            effects = effects,
            highlight = highlight,
            shadow = shadow,
        ),
    )
}

/** The rim and its shadow are gone by the time the hand-off is 55% through. */
private fun rimOf(presence: Float): Float = ((presence - 0.45f) / 0.55f).coerceIn(0f, 1f)

private val LENS_HEIGHT = 12.dp
private val LENS_AMOUNT = 14.dp

private val PILL_SHADOW = Shadow(
    radius = 12.dp,
    offset = DpOffset(0.dp, 2.dp),
    color = Color.Black.copy(alpha = 0.3f),
)

/**
 * What the pill refracts, bottom to top: the page, the bar's glass, the
 * selection fill, and the tab row. The fill sits under the tabs here for the
 * same reason the flat pill does — over them it would grey the glyphs.
 */
private class SelectionPillBackdrop(
    private val page: Backdrop,
    private val bar: Backdrop,
    private val tabs: Backdrop,
    private val fill: () -> Color,
) : Backdrop {

    override val isCoordinatesDependent: Boolean = true

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        with(page) { drawBackdrop(density, coordinates, layerBlock) }
        with(bar) { drawBackdrop(density, coordinates, layerBlock) }
        val color = fill()
        if (color.alpha > 0f) {
            // Past every edge: the recorded area includes the lens's padding.
            drawRect(
                color = color,
                topLeft = Offset(-size.width, -size.height),
                size = Size(size.width * 3, size.height * 3),
            )
        }
        with(tabs) { drawBackdrop(density, coordinates, layerBlock) }
    }
}
