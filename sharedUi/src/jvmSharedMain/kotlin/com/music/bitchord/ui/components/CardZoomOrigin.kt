package com.music.bitchord.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.min

const val CARD_ZOOM_GONE_AT = 0.10f
const val CARD_ZOOM_SOLID_AT = 0.35f
const val CARD_ZOOM_PREDICTIVE_MAX_PROGRESS = 0.40f
const val CARD_ZOOM_SWIPE_SCALE_MIN = 0.60f

private const val CARD_ZOOM_MIN_VISIBLE_PX = 4f
private const val CARD_ZOOM_PENDING_FRESH_NANOS = 1_500_000_000L
private const val CARD_ZOOM_RECENT_LIMIT = 32
private const val CARD_ZOOM_MAX_SCRIM_ALPHA = 0.28f
private const val CARD_ZOOM_PREMOUNT_THRESHOLD_PX = 20_000f

@Immutable
data class CardZoomBounds(
    val boundsInWindow: Rect,
    val cornerRadiusPx: Float,
    val isCircular: Boolean = false,
    val viewportWidthPx: Int = 0,
    val viewportHeightPx: Int = 0,
) {
    fun matchesViewport(widthPx: Int, heightPx: Int): Boolean {
        if (viewportWidthPx <= 0 || widthPx <= 0 || heightPx <= 0) return true
        return abs(viewportWidthPx - widthPx) <= 16 && abs(viewportHeightPx - heightPx) <= 16
    }
}

/**
 * Structural clipping shape so Compose invalidates the clip outline cleanly each frame
 * as a zoomed page expands from or collapses into its card's aspect and corner radius.
 */
@Immutable
data class CardZoomClipShape(
    val heightFraction: Float,
    val cornerRadiusPx: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val clippedHeight = (size.height * heightFraction.coerceIn(0f, 1f)).coerceAtLeast(1f)
        val rect = Rect(0f, 0f, size.width.coerceAtLeast(1f), clippedHeight)
        val radius = cornerRadiusPx.coerceAtLeast(0f)
        return if (radius <= 0.5f) {
            Outline.Rectangle(rect)
        } else {
            Outline.Rounded(RoundRect(rect, radius, radius))
        }
    }
}

@Immutable
data class CardZoomPose(
    val scale: Float,
    val translationX: Float,
    val translationY: Float,
    val clipHeightFraction: Float,
    val clipCornerRadiusPx: Float,
    val contentAlpha: Float,
    val scrimAlpha: Float,
)

/**
 * Computes the Mornye `_zoomPose` anchored at top-center `(0.5f, 0f)` so an expanding/closing
 * destination tracks a card's true unclipped window box cleanly.
 */
fun computeCardZoomPose(
    progress: Float,
    source: CardZoomBounds,
    hostWidthPx: Float,
    hostHeightPx: Float,
    hostTopLeftInWindow: Offset = Offset.Zero,
    isClosing: Boolean = false,
): CardZoomPose {
    val p = progress.coerceIn(0f, 1f)
    if (
        hostWidthPx <= 1f ||
        hostHeightPx <= 1f ||
        source.boundsInWindow.width <= 1f ||
        source.boundsInWindow.height <= 1f
    ) {
        return CardZoomPose(
            scale = 1f,
            translationX = 0f,
            translationY = 0f,
            clipHeightFraction = 1f,
            clipCornerRadiusPx = 0f,
            contentAlpha = if (isClosing && p <= CARD_ZOOM_GONE_AT) 0f else (p / CARD_ZOOM_SOLID_AT).coerceIn(0f, 1f),
            scrimAlpha = CARD_ZOOM_MAX_SCRIM_ALPHA * p,
        )
    }

    val localLeft = source.boundsInWindow.left - hostTopLeftInWindow.x
    val localTop = source.boundsInWindow.top - hostTopLeftInWindow.y
    val cardWidth = source.boundsInWindow.width
    val cardHeight = source.boundsInWindow.height
    val cardCenterX = localLeft + cardWidth * 0.5f

    val baseScale = (cardWidth / hostWidthPx).coerceIn(0.16f, 0.96f)
    val startHeightFraction = ((cardHeight / baseScale) / hostHeightPx).coerceIn(0.05f, 1f)
    val effectiveVisualCorner = if (source.isCircular) {
        min(cardWidth, cardHeight) * 0.5f
    } else {
        source.cornerRadiusPx.coerceAtLeast(0f)
    }

    val scale = lerp(baseScale, 1f, p)
    val translationX = lerp(cardCenterX - hostWidthPx * 0.5f, 0f, p)
    val translationY = lerp(localTop, 0f, p)
    val clipHeightFraction = lerp(startHeightFraction, 1f, p)
    val visualCornerPx = lerp(effectiveVisualCorner, 0f, p)
    val unscaledCornerPx = visualCornerPx / scale.coerceAtLeast(0.01f)

    // On close, clear alpha to zero by _goneAt = 0.10f so asymptotic spring settle never blurs
    // over the sharp underlying card; on open, solidify smoothly across 0..0.35.
    val contentAlpha = if (isClosing) {
        ((p - CARD_ZOOM_GONE_AT) / (CARD_ZOOM_SOLID_AT - CARD_ZOOM_GONE_AT)).coerceIn(0f, 1f)
    } else {
        (p / CARD_ZOOM_SOLID_AT).coerceIn(0f, 1f)
    }

    return CardZoomPose(
        scale = scale,
        translationX = translationX,
        translationY = translationY,
        clipHeightFraction = clipHeightFraction,
        clipCornerRadiusPx = unscaledCornerPx,
        contentAlpha = contentAlpha,
        scrimAlpha = CARD_ZOOM_MAX_SCRIM_ALPHA * p,
    )
}

/**
 * Computes the Mornye `_swipePose` during system Predictive Back on a zoomed destination:
 * shrinks toward 0.60x (`40%`), shifts laterally away from the swiped edge, drops slightly down,
 * lifts rounded corners, and lightens the backdrop scrim.
 */
fun computePredictiveCardZoomBackPose(
    progress: Float,
    swipeEdgeLeft: Boolean,
    touchYFraction: Float,
    hostWidthPx: Float,
    hostHeightPx: Float,
    maxCornerRadiusPx: Float,
): CardZoomPose {
    val p = progress.coerceIn(0f, 1f)
    val scale = lerp(1f, CARD_ZOOM_SWIPE_SCALE_MIN, p)
    val dirSign = if (swipeEdgeLeft) 1f else -1f
    val translationX = 0.22f * hostWidthPx * dirSign * p
    val verticalBias = (touchYFraction.coerceIn(0f, 1f) - 0.5f) * 2f
    val translationY = ((0.045f + 0.015f * verticalBias) * hostHeightPx) * p
    val visualCorner = lerp(0f, maxCornerRadiusPx.coerceAtLeast(0f), p)
    val unscaledCorner = visualCorner / scale.coerceAtLeast(0.01f)
    return CardZoomPose(
        scale = scale,
        translationX = translationX,
        translationY = translationY,
        clipHeightFraction = 1f,
        clipCornerRadiusPx = unscaledCorner,
        contentAlpha = 1f,
        scrimAlpha = CARD_ZOOM_MAX_SCRIM_ALPHA * (1f - 0.65f * p),
    )
}

/** Interpolates linearly from an active swipe/predictive-back pose directly into a target zoom pose. */
fun lerpCardZoomPose(
    start: CardZoomPose,
    stop: CardZoomPose,
    fraction: Float,
): CardZoomPose {
    val t = fraction.coerceIn(0f, 1f)
    return CardZoomPose(
        scale = lerp(start.scale, stop.scale, t),
        translationX = lerp(start.translationX, stop.translationX, t),
        translationY = lerp(start.translationY, stop.translationY, t),
        clipHeightFraction = lerp(start.clipHeightFraction, stop.clipHeightFraction, t),
        clipCornerRadiusPx = lerp(start.clipCornerRadiusPx, stop.clipCornerRadiusPx, t),
        contentAlpha = lerp(start.contentAlpha, stop.contentAlpha, t),
        scrimAlpha = lerp(start.scrimAlpha, stop.scrimAlpha, t),
    )
}

fun cardZoomFlowKey(): String = "route:flow"
fun cardZoomReplayKey(): String = "route:replay"
fun cardZoomReplayKey(pageId: String): String = "route:replay:$pageId"
fun cardZoomMoodGenreKey(browseId: String, params: String?): String = "mood_genre:$browseId:${params.orEmpty()}"

/**
 * Tracks window-coordinate bounds of visible zoom-eligible cards so detail pages can expand from
 * and shrink back to the exact source card even when peeking horizontally inside a carousel.
 */
@Stable
class CardZoomRegistry(
    private val nanoTimeProvider: () -> Long = System::nanoTime,
) {
    private class Slot(val token: Any, var bounds: CardZoomBounds)

    private val activeSlotsByKey = LinkedHashMap<String, MutableList<Slot>>()
    private val recentBounds = LinkedHashMap<String, CardZoomBounds>(CARD_ZOOM_RECENT_LIMIT, 0.75f, true)
    private val markedTokenByKey = HashMap<String, Any>()

    private var pendingKey: String? = null
    private var pendingTimestampNs: Long = 0L

    fun register(key: String, token: Any, bounds: CardZoomBounds) {
        val list = activeSlotsByKey.getOrPut(key) { mutableListOf() }
        val existing = list.firstOrNull { it.token === token }
        if (existing != null) {
            existing.bounds = bounds
        } else {
            list.add(Slot(token, bounds))
        }
        if (markedTokenByKey[key] == null || markedTokenByKey[key] === token) {
            cacheRecent(key, bounds)
        }
    }

    fun unregister(key: String, token: Any, scrolledOffscreen: Boolean = false) {
        val list = activeSlotsByKey[key]
        val wasMarked = markedTokenByKey[key] === token
        if (list != null) {
            list.removeAll { it.token === token }
            if (list.isEmpty()) {
                activeSlotsByKey.remove(key)
            } else if (!wasMarked && markedTokenByKey[key] == null) {
                list.lastOrNull()?.bounds?.let { cacheRecent(key, it) }
            }
        }
        if (scrolledOffscreen && activeSlotsByKey[key].isNullOrEmpty()) {
            markedTokenByKey.remove(key)
            recentBounds.remove(key)
        }
    }

    fun markPending(key: String, token: Any? = null) {
        if (token != null) {
            markedTokenByKey[key] = token
            activeSlotsByKey[key]?.let { list ->
                val idx = list.indexOfFirst { it.token === token }
                if (idx >= 0) {
                    val slot = list.removeAt(idx)
                    list.add(slot)
                    cacheRecent(key, slot.bounds)
                }
            }
        }
        pendingKey = key
        pendingTimestampNs = nanoTimeProvider()
    }

    fun clearPending(key: String? = null) {
        if (key == null || pendingKey == key) {
            pendingKey = null
            pendingTimestampNs = 0L
        }
    }

    fun consumePending(
        candidateKeys: List<String>,
        viewportWidthPx: Int = 0,
        viewportHeightPx: Int = 0,
    ): Pair<String, CardZoomBounds>? {
        val pKey = pendingKey ?: return null
        val ageNs = nanoTimeProvider() - pendingTimestampNs
        if (ageNs !in 0L..CARD_ZOOM_PENDING_FRESH_NANOS) {
            pendingKey = null
            return null
        }
        if (pKey !in candidateKeys) return null
        val bounds = peek(pKey, viewportWidthPx, viewportHeightPx)
        pendingKey = null
        return bounds?.let { pKey to it }
    }

    fun peek(
        key: String,
        viewportWidthPx: Int = 0,
        viewportHeightPx: Int = 0,
    ): CardZoomBounds? {
        val markedToken = markedTokenByKey[key]
        if (markedToken != null) {
            val markedActive = activeSlotsByKey[key]?.firstOrNull { it.token === markedToken }?.bounds
                ?.takeIf { it.matchesViewport(viewportWidthPx, viewportHeightPx) }
            if (markedActive != null) return markedActive
            val cached = recentBounds[key]
                ?.takeIf { it.matchesViewport(viewportWidthPx, viewportHeightPx) }
            if (cached != null) return cached
        }
        val active = activeSlotsByKey[key]?.lastOrNull()?.bounds
            ?.takeIf { it.matchesViewport(viewportWidthPx, viewportHeightPx) }
        if (active != null) return active
        return recentBounds[key]
            ?.takeIf { it.matchesViewport(viewportWidthPx, viewportHeightPx) }
    }

    private fun cacheRecent(key: String, bounds: CardZoomBounds) {
        recentBounds[key] = bounds
        if (recentBounds.size > CARD_ZOOM_RECENT_LIMIT) {
            val iterator = recentBounds.entries.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
        }
    }
}

val LocalCardZoomRegistry = compositionLocalOf<CardZoomRegistry?> { null }

/**
 * Computes unclipped window coordinates for [coordinates] only when more than
 * [CARD_ZOOM_MIN_VISIBLE_PX] intersects the window/viewport. Returns null when scrolled offscreen.
 */
fun measureVisibleUnclippedBounds(
    coordinates: LayoutCoordinates,
    cornerRadiusPx: Float,
    isCircular: Boolean = false,
): CardZoomBounds? {
    if (!coordinates.isAttached) return null
    val size = coordinates.size
    if (size.width <= 0 || size.height <= 0) return null
    val clipped = coordinates.boundsInWindow()
    if (clipped.width <= CARD_ZOOM_MIN_VISIBLE_PX || clipped.height <= CARD_ZOOM_MIN_VISIBLE_PX) {
        return null
    }
    val topLeft = coordinates.localToWindow(Offset.Zero)
    val bottomRight = coordinates.localToWindow(Offset(size.width.toFloat(), size.height.toFloat()))
    val unclipped = Rect(
        left = minOf(topLeft.x, bottomRight.x),
        top = minOf(topLeft.y, bottomRight.y),
        right = maxOf(topLeft.x, bottomRight.x),
        bottom = maxOf(topLeft.y, bottomRight.y),
    )
    if (unclipped.width <= 1f || unclipped.height <= 1f) return null
    val rootSize = coordinates.findRootCoordinates().size
    val resolvedCorner = if (isCircular) {
        min(unclipped.width, unclipped.height) * 0.5f
    } else {
        cornerRadiusPx
    }
    return CardZoomBounds(
        boundsInWindow = unclipped,
        cornerRadiusPx = resolvedCorner,
        isCircular = isCircular,
        viewportWidthPx = rootSize.width,
        viewportHeightPx = rootSize.height,
    )
}

internal fun isPreMountOffsetPx(topLeftX: Float, viewportWidthPx: Float): Boolean {
    val safeWidth = viewportWidthPx.coerceAtLeast(1f)
    return topLeftX > safeWidth + CARD_ZOOM_PREMOUNT_THRESHOLD_PX ||
        topLeftX < -CARD_ZOOM_PREMOUNT_THRESHOLD_PX
}

internal fun isHostPreMountOffscreen(coordinates: LayoutCoordinates): Boolean {
    if (!coordinates.isAttached) return false
    val topLeft = coordinates.localToWindow(Offset.Zero)
    val rootWidth = coordinates.findRootCoordinates().size.width.toFloat()
    return isPreMountOffsetPx(topLeft.x, rootWidth)
}

/**
 * Marks a card's artwork / surface bounds as a `CARD_ZOOM` origin for [key].
 * When [observeTap] is true (default), pointer down marks [key] as pending without consuming events,
 * so `cardZoomTapTarget` only needs to be used separately when the clickable area extends below
 * the artwork (e.g. card + multi-line title column).
 */
@Composable
fun Modifier.cardZoomSource(
    key: String?,
    cornerRadius: Dp = 12.dp,
    circular: Boolean = false,
    observeTap: Boolean = true,
): Modifier {
    val registry = LocalCardZoomRegistry.current
    if (registry == null || key.isNullOrBlank()) return this
    val currentKey by rememberUpdatedState(key)
    val cornerPx = with(LocalDensity.current) { cornerRadius.toPx() }
    val token = remember { Any() }

    DisposableEffect(registry, key) {
        onDispose {
            registry.unregister(key, token, scrolledOffscreen = false)
        }
    }

    return this
        .onPlaced { coordinates ->
            val measured = measureVisibleUnclippedBounds(
                coordinates = coordinates,
                cornerRadiusPx = cornerPx,
                isCircular = circular,
            )
            if (measured != null) {
                registry.register(currentKey, token, measured)
            } else if (!isHostPreMountOffscreen(coordinates)) {
                registry.unregister(currentKey, token, scrolledOffscreen = true)
            }
        }
        .then(
            if (observeTap) {
                Modifier.pointerInput(registry, currentKey) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.any { it.changedToDownIgnoreConsumed() }) {
                                registry.markPending(currentKey, token)
                            }
                        }
                    }
                }
            } else {
                Modifier
            },
        )
}

/**
 * Attaches passive pointer-down tracking on an outer clickable container (e.g. a card column whose
 * artwork child holds [cardZoomSource]) so tapping anywhere on the card title/subtitle also anchors
 * the transition to the artwork's measured bounds.
 */
@Composable
fun Modifier.cardZoomTapTarget(key: String?): Modifier {
    val registry = LocalCardZoomRegistry.current
    if (registry == null || key.isNullOrBlank()) return this
    val currentKey by rememberUpdatedState(key)
    return pointerInput(registry, currentKey) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.any { it.changedToDownIgnoreConsumed() }) {
                    registry.markPending(currentKey)
                }
            }
        }
    }
}
