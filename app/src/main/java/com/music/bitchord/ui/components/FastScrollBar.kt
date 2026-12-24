package com.music.bitchord.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.rememberMotionPace
import com.music.bitchord.ui.motion.rememberReduceMotion
import kotlin.math.max
import kotlin.math.roundToInt

private val TouchTargetWidth = 48.dp
private val MinThumbHeight = 40.dp
private val ThumbWidth = 4.dp
private val DraggingThumbWidth = 7.dp
private val BubbleRoom = 96.dp

internal fun fastScrollTargetIndex(fraction: Float, totalItems: Int): Int {
    if (totalItems <= 1) return 0
    val clamped = fraction.coerceIn(0f, 1f)
    if (clamped >= 1f) return totalItems - 1
    return (clamped * (totalItems - 1)).roundToInt().coerceIn(0, totalItems - 1)
}

internal fun fastScrollProgress(firstVisibleIndex: Int, totalItems: Int, visibleCount: Int): Float {
    val maxFirst = totalItems - visibleCount
    if (totalItems <= 1 || visibleCount <= 0 || maxFirst <= 0) return 0f
    return (firstVisibleIndex.toFloat() / maxFirst).coerceIn(0f, 1f)
}

/**
 * Draggable fast scrollbar for long [LazyListState] lists with a 48dp touch
 * target, position bubble, and accessibility range actions.
 */
@Composable
fun FastScrollBar(
    state: LazyListState,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    FastScrollBarImpl(
        stateKey = state,
        scrollableProvider = {
            val info = state.layoutInfo
            info.totalItemsCount > info.visibleItemsInfo.size
        },
        metricsProvider = {
            val info = state.layoutInfo
            FastScrollMetrics(
                firstIndex = info.visibleItemsInfo.firstOrNull()?.index ?: 0,
                totalItems = info.totalItemsCount,
                visibleCount = info.visibleItemsInfo.size,
            )
        },
        onScrollToIndex = { index -> state.requestScrollToItem(index) },
        contentDescription = contentDescription,
        modifier = modifier,
    )
}

@Composable
fun FastScrollBar(
    state: LazyGridState,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    FastScrollBarImpl(
        stateKey = state,
        scrollableProvider = {
            val info = state.layoutInfo
            info.totalItemsCount > info.visibleItemsInfo.size
        },
        metricsProvider = {
            val info = state.layoutInfo
            FastScrollMetrics(
                firstIndex = info.visibleItemsInfo.firstOrNull()?.index ?: 0,
                totalItems = info.totalItemsCount,
                visibleCount = info.visibleItemsInfo.size,
            )
        },
        onScrollToIndex = { index -> state.requestScrollToItem(index) },
        contentDescription = contentDescription,
        modifier = modifier,
    )
}

@Composable
fun LibraryFastScrollerBox(
    gridState: LazyGridState,
    contentDescription: String,
    modifier: Modifier = Modifier,
    scrollbarModifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        content()
        FastScrollBar(
            state = gridState,
            contentDescription = contentDescription,
            modifier = scrollbarModifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(),
        )
    }
}

private data class FastScrollMetrics(
    val firstIndex: Int,
    val totalItems: Int,
    val visibleCount: Int,
)

@Composable
private fun FastScrollBarImpl(
    stateKey: Any,
    scrollableProvider: () -> Boolean,
    metricsProvider: () -> FastScrollMetrics,
    onScrollToIndex: (Int) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val scrollable by remember(stateKey) {
        derivedStateOf(scrollableProvider)
    }
    if (!scrollable) return

    val pace = rememberMotionPace()
    val reduceMotion = rememberReduceMotion()
    val density = LocalDensity.current
    val minThumbPx = with(density) { MinThumbHeight.toPx() }
    val bubbleGapPx = with(density) { 14.dp.toPx() }
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val thumbColor = MaterialTheme.colorScheme.onSurfaceVariant

    var trackHeight by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var thumbTop by remember { mutableFloatStateOf(0f) }
    var positionLabel by remember { mutableStateOf<String?>(null) }

    val scrollProgress by remember(stateKey) {
        derivedStateOf {
            val metrics = metricsProvider()
            fastScrollProgress(
                metrics.firstIndex,
                metrics.totalItems,
                metrics.visibleCount,
            )
        }
    }

    fun thumbHeight(total: Int, visible: Int): Float =
        max(minThumbPx, trackHeight * visible / total.toFloat()).coerceAtMost(trackHeight.toFloat())

    fun scrollToFraction(rawFraction: Float, showLabel: Boolean) {
        val metrics = metricsProvider()
        val total = metrics.totalItems
        val visible = metrics.visibleCount
        if (trackHeight <= 0 || total <= 0) return
        val fraction = rawFraction.coerceIn(0f, 1f)
        val height = thumbHeight(total, visible)
        val travel = (trackHeight - height).coerceAtLeast(0f)
        val index = fastScrollTargetIndex(fraction, total)
        thumbTop = fraction * travel
        if (showLabel) positionLabel = "${index + 1} / $total"
        onScrollToIndex(index)
    }

    fun scrollTo(y: Float) {
        val metrics = metricsProvider()
        val total = metrics.totalItems
        val visible = metrics.visibleCount
        if (trackHeight <= 0 || total <= 0) return
        val height = thumbHeight(total, visible)
        val travel = trackHeight - height
        if (travel <= 0f) return
        scrollToFraction(((y - height / 2f) / travel).coerceIn(0f, 1f), showLabel = true)
    }

    Box(modifier.width(TouchTargetWidth + BubbleRoom)) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(TouchTargetWidth)
                .semantics {
                    this.contentDescription = contentDescription
                    progressBarRangeInfo = ProgressBarRangeInfo(scrollProgress, 0f..1f)
                    setProgress { value ->
                        scrollToFraction(value, showLabel = false)
                        true
                    }
                }
                .onSizeChanged { trackHeight = it.height }
                .pointerInput(stateKey) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            scrollTo(offset.y)
                        },
                        onDragEnd = {
                            dragging = false
                            positionLabel = null
                        },
                        onDragCancel = {
                            dragging = false
                            positionLabel = null
                        },
                    ) { change, _ ->
                        change.consume()
                        scrollTo(change.position.y)
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val metrics = metricsProvider()
                val total = metrics.totalItems
                val visible = metrics.visibleCount
                if (total <= 0 || visible <= 0 || visible >= total) return@Canvas
                val height = thumbHeight(total, visible)
                val travel = (size.height - height).coerceAtLeast(0f)
                val top = if (dragging) thumbTop else scrollProgress * travel
                val centerX = size.width / 2f
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(centerX - 1.dp.toPx(), 0f),
                    size = Size(2.dp.toPx(), size.height),
                    cornerRadius = CornerRadius(1.dp.toPx()),
                )
                val thumbWidth = (if (dragging) DraggingThumbWidth else ThumbWidth).toPx()
                drawRoundRect(
                    color = thumbColor.copy(alpha = if (dragging) 0.9f else 0.45f),
                    topLeft = Offset(centerX - thumbWidth / 2f, top),
                    size = Size(thumbWidth, height),
                    cornerRadius = CornerRadius(thumbWidth / 2f),
                )
            }
        }

        AnimatedVisibility(
            visible = positionLabel != null,
            enter = scaleIn(
                animationSpec = MornyeMotion.glassPressSpring(pace = pace, reduceMotion = reduceMotion),
                initialScale = 0.85f,
            ) + fadeIn(MornyeMotion.effectsFastSpring(pace = pace, reduceMotion = reduceMotion)),
            exit = scaleOut(
                animationSpec = MornyeMotion.fastLeavingSpec(pace = pace, reduceMotion = reduceMotion),
                targetScale = 0.85f,
            ) + fadeOut(MornyeMotion.effectsFastSpring(pace = pace, reduceMotion = reduceMotion)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = TouchTargetWidth / 2 + 10.dp)
                .offset {
                    IntOffset(
                        x = 0,
                        y = (thumbTop - bubbleGapPx).roundToInt()
                            .coerceIn(0, (trackHeight - with(density) { 28.dp.toPx() }).roundToInt().coerceAtLeast(0)),
                    )
                },
        ) {
            positionLabel?.let { label ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    shadowElevation = 6.dp,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}
