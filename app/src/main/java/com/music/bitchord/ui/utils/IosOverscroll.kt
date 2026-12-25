package com.music.bitchord.ui.utils

import androidx.compose.animation.core.animate
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import com.music.bitchord.ui.motion.MornyeMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

private const val fallbackContainerPx = 2_000f

/** Light resistance under the finger, with a hard travel limit relative to the viewport. */
internal fun rubberBand(rawDistance: Float, containerPx: Float): Float {
    val limit = (containerPx.takeIf { it > 0f } ?: fallbackContainerPx) * 0.14f
    val pull = abs(rawDistance) * 0.42f
    return sign(rawDistance) * limit * (pull / (limit + pull))
}

/** A deliberate pull moves the list. Flinging to an edge doesn't launch a second motion. */
private class IosOverscrollEffect(
    private val scope: CoroutineScope,
    private val pace: Float,
) : OverscrollEffect {
    private val rawPullX = mutableFloatStateOf(0f)
    private val rawPullY = mutableFloatStateOf(0f)
    private var containerWidthPx = 0f
    private var containerHeightPx = 0f

    private var settleJob: Job? = null
    private var touching = false

    override val isInProgress: Boolean
        get() = rawPullX.floatValue != 0f || rawPullY.floatValue != 0f

    fun onTouchDown() {
        touching = true
        // Keep the displayed position until the finger moves or lifts.
        settleJob?.cancel()
    }

    fun onTouchUp() {
        touching = false
        settle()
    }

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        if (source == NestedScrollSource.UserInput) settleJob?.cancel()
        else return performScroll(delta)

        // When pulling back from an existing stretch, settle the stretch before
        // allowing the list itself to scroll. This keeps the motion continuous.
        val paidX = payDown(rawPullX, delta.x)
        val paidY = payDown(rawPullY, delta.y)
        val remaining = Offset(delta.x - paidX, delta.y - paidY)
        val consumed = performScroll(remaining)
        val leftover = remaining - consumed

        if (leftover.x != 0f) rawPullX.floatValue += leftover.x
        if (leftover.y != 0f) rawPullY.floatValue += leftover.y
        return delta
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity,
    ) {
        performFling(velocity)
        settle()
    }

    private fun payDown(pull: MutableFloatState, delta: Float): Float {
        val current = pull.floatValue
        if (current == 0f || delta == 0f || sign(current) == sign(delta)) return 0f
        val target = current + delta
        val next = if (sign(target) != sign(current)) 0f else target
        pull.floatValue = next
        return next - current
    }

    private fun settle() {
        if (touching || !isInProgress || settleJob?.isActive == true) return
        val fromX = rawPullX.floatValue
        val fromY = rawPullY.floatValue
        settleJob = scope.launch {
            animate(
                initialValue = 1f,
                targetValue = 0f,
                animationSpec = MornyeMotion.controlSpec(325, pace, reduceMotion = false),
            ) { remaining, _ ->
                if (isActive) {
                    rawPullX.floatValue = fromX * remaining
                    rawPullY.floatValue = fromY * remaining
                }
            }
        }
    }

    override val node: DelegatableNode = IosOverscrollNode(
        offsetX = { rubberBand(rawPullX.floatValue, containerWidthPx) },
        offsetY = { rubberBand(rawPullY.floatValue, containerHeightPx) },
        onMeasured = { width, height ->
            containerWidthPx = width
            containerHeightPx = height
        },
        onTouchDown = ::onTouchDown,
        onTouchUp = ::onTouchUp,
    )
}

private class IosOverscrollNode(
    private val offsetX: () -> Float,
    private val offsetY: () -> Float,
    private val onMeasured: (Float, Float) -> Unit,
    private val onTouchDown: () -> Unit,
    private val onTouchUp: () -> Unit,
) : Modifier.Node(), LayoutModifierNode, PointerInputModifierNode {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        onMeasured(
            (if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width).toFloat(),
            (if (constraints.hasBoundedHeight) constraints.maxHeight else placeable.height).toFloat(),
        )
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                translationX = offsetX()
                translationY = offsetY()
            }
        }
    }

    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize,
    ) {
        if (pass == PointerEventPass.Initial) {
            when (pointerEvent.type) {
                PointerEventType.Press -> onTouchDown()
                PointerEventType.Release -> if (pointerEvent.changes.none { it.pressed }) onTouchUp()
            }
        }
    }

    override fun onCancelPointerInput() {
        onTouchUp()
    }
}

private class IosOverscrollFactory(
    private val density: Density,
    private val scope: CoroutineScope,
    private val pace: Float,
) : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = IosOverscrollEffect(scope, pace)

    override fun equals(other: Any?): Boolean =
        other is IosOverscrollFactory && other.density == density && other.scope === scope && other.pace == pace

    override fun hashCode(): Int = 31 * (31 * density.hashCode() + scope.hashCode()) + pace.hashCode()
}

/** Provides iOS-style rubber-band overscroll to every descendant scroll container. */
@Composable
fun rememberIosOverscrollFactory(pace: Float = 1f): OverscrollFactory {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    return remember(density, scope, pace) { IosOverscrollFactory(density, scope, pace) }
}
