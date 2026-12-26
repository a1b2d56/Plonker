package com.music.bitchord.ui.navigation

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.CardZoomBounds
import com.music.bitchord.ui.components.CardZoomPose
import com.music.bitchord.ui.components.LocalCardZoomRegistry
import com.music.bitchord.ui.components.computePredictiveCardZoomBackPose
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.PROGRESS_VISIBILITY_THRESHOLD
import com.music.bitchord.ui.motion.rememberMotionPace
import com.music.bitchord.ui.motion.rememberReduceMotion
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

enum class CupertinoNavTransitionKind {
    HORIZONTAL,
    CARD_ZOOM,
    FADE,
    INSTANT,
}

internal const val CUPERTINO_EDGE_BACK_WIDTH_DP = 24f
internal const val CUPERTINO_UNDERLAY_PARALLAX = 0.33f
internal const val CUPERTINO_UNDERLAY_DIM_ALPHA = 0.14f
internal const val CUPERTINO_EDGE_SHADOW_ALPHA = 0.18f
internal const val CUPERTINO_DRAG_COMMIT_FRACTION = 0.35f
internal const val CUPERTINO_DRAG_FLING_DP_PER_SEC = 900f

private fun Modifier.backSlideCorners(enabled: Boolean, displacement: Float): Modifier =
    if (enabled && displacement > 0f) {
        clip(RoundedCornerShape(28.dp * horizontalBackCornerFraction(displacement)))
    } else this

internal fun decideTransitionKind(
    initialKey: String,
    targetKey: String,
    initialIsTab: Boolean,
    targetIsTab: Boolean,
    depthDelta: Int,
    reduceMotion: Boolean,
    hasCardZoomSource: Boolean,
): CupertinoNavTransitionKind = when {
    initialKey == targetKey -> CupertinoNavTransitionKind.INSTANT
    initialIsTab && targetIsTab -> CupertinoNavTransitionKind.INSTANT
    reduceMotion -> CupertinoNavTransitionKind.FADE
    depthDelta != 0 && hasCardZoomSource -> CupertinoNavTransitionKind.CARD_ZOOM
    depthDelta != 0 -> CupertinoNavTransitionKind.HORIZONTAL
    else -> CupertinoNavTransitionKind.FADE
}

internal fun shouldCommitEdgePop(
    dragFraction: Float,
    inwardVelocityPxPerSec: Float,
    flingThresholdPxPerSec: Float,
): Boolean = dragFraction >= CUPERTINO_DRAG_COMMIT_FRACTION ||
    inwardVelocityPxPerSec >= flingThresholdPxPerSec

@Stable
class CupertinoSlideNavHostState<T> internal constructor(
    initialDestination: T,
) {
    var visualDestination: T by mutableStateOf(initialDestination)
        internal set

    var isTransitioning: Boolean by mutableStateOf(false)
        internal set

    var topPresence: Float by mutableFloatStateOf(1f)
        internal set
}

@Composable
fun <T> rememberCupertinoSlideNavHostState(
    initialDestination: T,
): CupertinoSlideNavHostState<T> = remember { CupertinoSlideNavHostState(initialDestination) }

/** Each push owns its source, even after the list unmounts or the same album appears elsewhere. */
internal class CardZoomHistory {
    private data class Origin(val from: String, val to: String, val bounds: CardZoomBounds)

    private val origins = mutableMapOf<Int, Origin>()

    fun record(depth: Int, from: String, to: String, bounds: CardZoomBounds) {
        origins[depth] = Origin(from, to, bounds)
    }

    fun returningTo(depth: Int, from: String, to: String, width: Int, height: Int): CardZoomBounds? {
        val origin = origins[depth] ?: return null
        if (origin.from != to || origin.to != from) return null
        return origin.bounds.takeIf { it.matchesViewport(width, height) }
    }

    fun popTo(depth: Int) {
        origins.keys.removeAll { it > depth }
    }
}

private class ActiveTransition<T>(
    val under: T,
    val over: T,
    val underKey: String,
    val overKey: String,
    val isPop: Boolean,
    val kind: CupertinoNavTransitionKind,
    val zoomBounds: CardZoomBounds?,
    val frozenSwipePose: CardZoomPose?,
    val progress: Animatable<Float, *>,
    val predictiveSlide: Boolean = false,
)

private enum class InteractiveKind {
    NONE,
    EDGE_DRAG,
    PREDICTIVE_BACK,
}

private class InteractivePopState<T>(
    val target: T,
    val targetKey: String,
    val targetIsTab: Boolean,
    val underlay: T,
    val underlayKey: String,
    val kind: CupertinoNavTransitionKind,
    val zoomBounds: CardZoomBounds?,
    var interaction: InteractiveKind,
    var swipeEdgeLeft: Boolean,
    var touchYFraction: Float,
    initialSwipeProgress: Float,
    initialCardPose: CardZoomPose?,
) {
    var swipeProgress: Float by mutableFloatStateOf(initialSwipeProgress)
    var cardPose: CardZoomPose? by mutableStateOf(initialCardPose)
}

@Composable
fun <T> CupertinoSlideNavHost(
    current: T,
    keyOf: (T) -> String,
    depthOf: (T) -> Int,
    isTabOf: (T) -> Boolean,
    previousFor: (T) -> T?,
    cardZoomKeysFor: (T) -> List<String> = { emptyList() },
    canPop: Boolean,
    onCommitPop: () -> Unit,
    pageBackgroundColor: Color,
    modifier: Modifier = Modifier,
    state: CupertinoSlideNavHostState<T> = rememberCupertinoSlideNavHostState(current),
    disableGestures: Boolean = false,
    useSaveableHolder: SaveableStateHolder? = null,
    liveKeys: Set<String>? = null,
    content: @Composable (item: T, isInteractive: Boolean) -> Unit,
) {
    val pace = rememberMotionPace()
    val reduceMotion = rememberReduceMotion()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dirSign = if (isRtl) -1f else 1f
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val zoomRegistry = LocalCardZoomRegistry.current
    val scope = rememberCoroutineScope()

    val currentKey = keyOf(current)
    val latestCurrent by rememberUpdatedState(current)
    val latestOnCommitPop by rememberUpdatedState(onCommitPop)
    val latestContent by rememberUpdatedState(content)
    val latestReduceMotion by rememberUpdatedState(reduceMotion)
    val latestPace by rememberUpdatedState(pace)

    val zoomHistory = remember { CardZoomHistory() }
    val slotCache = remember { mutableMapOf<String, @Composable () -> Unit>() }

    fun slotFor(item: T): @Composable () -> Unit {
        val k = keyOf(item)
        return slotCache.getOrPut(k) {
            movableContentOf {
                val isInteractiveNow by remember {
                    derivedStateOf {
                        keyOf(latestCurrent) == k && !state.isTransitioning
                    }
                }
                if (useSaveableHolder != null) {
                    useSaveableHolder.SaveableStateProvider(k) {
                        latestContent(item, isInteractiveNow)
                    }
                } else {
                    latestContent(item, isInteractiveNow)
                }
            }
        }
    }

    // Track host dimensions in window coordinates for parallax & unclipped zoom origin mapping.
    var hostWidthPx by remember { mutableFloatStateOf(0f) }
    var hostHeightPx by remember { mutableFloatStateOf(0f) }
    var hostTopLeftInWindow by remember { mutableStateOf(Offset.Zero) }

    var settled by remember { mutableStateOf(current) }
    // depthOf reads the live stack. After Back, the outgoing entry is already absent.
    val currentDepth = depthOf(current)
    var settledDepth by remember { mutableIntStateOf(currentDepth) }
    var pendingTransition by remember { mutableStateOf<ActiveTransition<T>?>(null) }
    var interactivePop by remember { mutableStateOf<InteractivePopState<T>?>(null) }

    // Set by an already-committed swipe/predictive back handoff so LaunchedEffect(currentKey)
    // skips re-creating a fresh pop transition over the seamlessly continued handoff.
    var handoffPopTargetKey by remember { mutableStateOf<String?>(null) }
    var generation by remember { mutableIntStateOf(0) }

    val edgeWidthPx = with(density) { CUPERTINO_EDGE_BACK_WIDTH_DP.dp.toPx() }
    val flingThresholdPxPerSec = with(density) { CUPERTINO_DRAG_FLING_DP_PER_SEC.dp.toPx() }
    val cardSwipeMaxCornerPx = with(density) { 40.dp.toPx() }
    val edgeShadowWidth = 12.dp

    LaunchedEffect(currentKey, currentDepth) {
        val prev = settled
        val prevKey = keyOf(prev)
        val prevDepth = settledDepth
        settledDepth = currentDepth
        if (prevKey == currentKey) {
            pendingTransition?.let { active ->
                if (active.overKey != currentKey) {
                    active.progress.stop()
                    pendingTransition = null
                }
            }
            state.visualDestination = current
            if (pendingTransition == null && interactivePop == null) {
                state.isTransitioning = false
                state.topPresence = 1f
            }
            return@LaunchedEffect
        }

        if (handoffPopTargetKey == currentKey) {
            zoomHistory.popTo(currentDepth)
            handoffPopTargetKey = null
            settled = current
            state.visualDestination = current
            return@LaunchedEffect
        }

        interactivePop = null
        val delta = currentDepth - prevDepth
        val isPush = delta > 0
        val isPop = delta < 0

        val wPx = hostWidthPx.roundToInt()
        val hPx = hostHeightPx.roundToInt()

        val resolvedZoomBounds = when {
            isPush -> zoomRegistry?.consumePending(cardZoomKeysFor(current), wPx, hPx)?.second
            isPop -> zoomHistory.returningTo(prevDepth, prevKey, currentKey, wPx, hPx)
            else -> null
        }
        if (!isPush) zoomHistory.popTo(if (isPop) currentDepth else currentDepth - 1)
        if (isPush && resolvedZoomBounds != null && !reduceMotion) {
            zoomHistory.record(currentDepth, prevKey, currentKey, resolvedZoomBounds)
        }

        val kind = decideTransitionKind(
            initialKey = prevKey,
            targetKey = currentKey,
            initialIsTab = isTabOf(prev),
            targetIsTab = isTabOf(current),
            depthDelta = delta,
            reduceMotion = reduceMotion,
            hasCardZoomSource = resolvedZoomBounds != null,
        )

        if (kind == CupertinoNavTransitionKind.INSTANT) {
            pendingTransition?.progress?.stop()
            pendingTransition = null
            settled = current
            if (!isTabOf(prev) && isPop) slotCache.remove(prevKey)
            state.visualDestination = current
            state.isTransitioning = false
            state.topPresence = 1f
            return@LaunchedEffect
        }

        val activeGen = ++generation
        // Back during entry reverses the actual partial zoom, without a fullscreen frame.
        val reversing = pendingTransition?.takeIf {
            isPop && kind == CupertinoNavTransitionKind.CARD_ZOOM && !it.isPop &&
                it.overKey == prevKey && it.underKey == currentKey
        }
        val progress = Animatable(reversing?.progress?.value ?: if (isPush) 0f else 1f)
        val transition = ActiveTransition(
            under = if (isPush) prev else current,
            over = if (isPush) current else prev,
            underKey = if (isPush) prevKey else currentKey,
            overKey = if (isPush) currentKey else prevKey,
            isPop = isPop,
            kind = kind,
            zoomBounds = resolvedZoomBounds,
            frozenSwipePose = null,
            progress = progress,
        )
        pendingTransition = transition
        settled = current
        state.visualDestination = current
        state.isTransitioning = true
        state.topPresence = progress.value

        // Wait one frame for Frame-0 layout placement of the newly mounted destination so the
        // spring starts on ready surfaces instead of skipping initial ticks.
        withFrameNanos { }
        if (generation != activeGen) return@LaunchedEffect

        val target = if (isPush) 1f else 0f
        val spec = when (kind) {
            CupertinoNavTransitionKind.FADE -> if (isPush) {
                MornyeMotion.overlayFadeInSpec(pace = latestPace, reduceMotion = latestReduceMotion)
            } else {
                MornyeMotion.overlayFadeOutSpec(pace = latestPace, reduceMotion = latestReduceMotion)
            }
            CupertinoNavTransitionKind.CARD_ZOOM -> if (isPop) {
                MornyeMotion.morphReturnSpec(latestPace)
            } else {
                MornyeMotion.progressSpringSpec(MornyeMotion.STANDARD, latestPace, latestReduceMotion)
            }
            CupertinoNavTransitionKind.HORIZONTAL -> MornyeMotion.standardSpring<Float>(
                pace = latestPace,
                reduceMotion = latestReduceMotion,
                visibilityThreshold = PROGRESS_VISIBILITY_THRESHOLD,
            )
            CupertinoNavTransitionKind.INSTANT -> MornyeMotion.standardSpring(pace = latestPace, reduceMotion = true)
        }

        try {
            progress.animateTo(target, animationSpec = spec)
        } finally {
            if (generation == activeGen && pendingTransition === transition && keyOf(latestCurrent) == currentKey) {
                pendingTransition = null
                if (isPop && !isTabOf(prev)) {
                    slotCache.remove(prevKey)
                }
                state.isTransitioning = false
                state.topPresence = 1f
            }
        }
    }

    // Prune orphaned cached slots only after transitions settle and `settled` matches `currentKey`
    // so tapping Back keeps the outgoing destination mounted throughout its exit.
    LaunchedEffect(liveKeys, currentKey, settled, pendingTransition, interactivePop) {
        if (liveKeys != null && keyOf(settled) == currentKey && pendingTransition == null && interactivePop == null) {
            val activeKeys = liveKeys + currentKey
            slotCache.keys.removeAll { it !in activeKeys && !it.startsWith("tab:") }
        }
    }

    LaunchedEffect(pendingTransition, interactivePop) {
        snapshotFlow {
            pendingTransition?.progress?.value ?: interactivePop?.swipeProgress?.let { 1f - it } ?: 1f
        }.collect { p ->
            state.topPresence = p.coerceIn(0f, 1f)
        }
    }

    fun startInteractivePop(): InteractivePopState<T>? {
        val underlay = previousFor(current) ?: return null
        val wPx = hostWidthPx.roundToInt()
        val hPx = hostHeightPx.roundToInt()
        val zoomBounds = zoomHistory.returningTo(currentDepth, currentKey, keyOf(underlay), wPx, hPx)
        val kind = if (zoomBounds != null && !latestReduceMotion) {
            CupertinoNavTransitionKind.CARD_ZOOM
        } else {
            CupertinoNavTransitionKind.HORIZONTAL
        }
        return InteractivePopState(
            target = current,
            targetKey = currentKey,
            targetIsTab = isTabOf(current),
            underlay = underlay,
            underlayKey = keyOf(underlay),
            kind = kind,
            zoomBounds = zoomBounds,
            interaction = InteractiveKind.NONE,
            swipeEdgeLeft = !isRtl,
            touchYFraction = 0.5f,
            initialSwipeProgress = 0f,
            initialCardPose = null,
        )
    }

    fun finishInteractiveHandoff(pop: InteractivePopState<T>, commit: Boolean, initialVelocity: Float = 0f) {
        if (commit) {
            val activeGen = ++generation
            val anim = Animatable(
                when (pop.kind) {
                    CupertinoNavTransitionKind.CARD_ZOOM -> 1f
                    else -> (1f - pop.swipeProgress).coerceIn(0f, 1f)
                },
            )
            val transition = ActiveTransition(
                under = pop.underlay,
                over = pop.target,
                underKey = pop.underlayKey,
                overKey = pop.targetKey,
                isPop = true,
                kind = pop.kind,
                zoomBounds = pop.zoomBounds,
                // Three-button Back may commit without a preview. Use the normal
                // reverse zoom in that case, just like the toolbar Back button.
                frozenSwipePose = pop.cardPose,
                progress = anim,
                predictiveSlide = pop.interaction == InteractiveKind.PREDICTIVE_BACK && pop.swipeProgress > 0f,
            )
            handoffPopTargetKey = pop.underlayKey
            pendingTransition = transition
            interactivePop = null
            state.visualDestination = pop.underlay
            state.isTransitioning = true
            latestOnCommitPop()
            val spec = if (pop.kind == CupertinoNavTransitionKind.CARD_ZOOM) {
                MornyeMotion.morphReturnSpec(latestPace)
            } else {
                MornyeMotion.progressSpringSpec(MornyeMotion.STANDARD, latestPace, latestReduceMotion)
            }
            // Run on CupertinoSlideNavHost's own scope rather than PredictiveBackHandler/pointerInput's
            // ephemeral coroutine so leaving the destination does not cancel the spring.
            scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                try {
                    anim.animateTo(
                        targetValue = 0f,
                        animationSpec = spec,
                        initialVelocity = if (transition.kind == CupertinoNavTransitionKind.HORIZONTAL) {
                            MornyeMotion.STANDARD.settleVelocity(-anim.value, initialVelocity, latestPace)
                        } else 0f,
                    )
                } finally {
                    if (generation == activeGen && pendingTransition === transition) {
                        pendingTransition = null
                        handoffPopTargetKey = null
                        if (!pop.targetIsTab) slotCache.remove(pop.targetKey)
                        state.isTransitioning = false
                        state.topPresence = 1f
                    }
                }
            }
        } else {
            val startP = pop.swipeProgress
            val anim = Animatable(startP)
            val spec = MornyeMotion.standardSpring<Float>(
                pace = latestPace,
                reduceMotion = latestReduceMotion,
                visibilityThreshold = PROGRESS_VISIBILITY_THRESHOLD,
            )
            scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                try {
                    anim.animateTo(0f, animationSpec = spec) {
                        pop.swipeProgress = value
                        if (pop.kind == CupertinoNavTransitionKind.CARD_ZOOM) {
                            pop.cardPose = computePredictiveCardZoomBackPose(
                                progress = value,
                                swipeEdgeLeft = pop.swipeEdgeLeft,
                                touchYFraction = pop.touchYFraction,
                                hostWidthPx = hostWidthPx,
                                hostHeightPx = hostHeightPx,
                                maxCornerRadiusPx = cardSwipeMaxCornerPx,
                            )
                        }
                        if (interactivePop === pop) state.topPresence = 1f - value
                    }
                } finally {
                    // A quick second swipe may already own the foreground.
                    if (interactivePop === pop) {
                        interactivePop = null
                        state.isTransitioning = false
                        state.topPresence = 1f
                    }
                }
            }
        }
    }

    val handlesBack = canPop && !disableGestures && previousFor(current) != null
    val gesturesEnabled = handlesBack && pendingTransition == null
    val latestHandlesBack by rememberUpdatedState(handlesBack)

    PredictiveBackHandler(enabled = handlesBack) { events ->
        val pop = if (!latestReduceMotion && AppSettings.predictiveBack.value) {
            startInteractivePop()
        } else null
        if (pop == null) {
            events.collect { }
            if (latestHandlesBack && keyOf(latestCurrent) == currentKey) {
                latestOnCommitPop()
            }
            return@PredictiveBackHandler
        }
        pop.interaction = InteractiveKind.PREDICTIVE_BACK
        var started = false
        var backCommitted = false
        try {
            events.collectBackPreview(ready = { pendingTransition == null }) { event ->
                val raw = event.progress.coerceIn(0f, 1f)
                if (!latestHandlesBack || keyOf(latestCurrent) != pop.targetKey) return@collectBackPreview
                if (!started) {
                    if (raw == 0f) return@collectBackPreview
                    started = true
                    interactivePop = pop
                    state.isTransitioning = true
                }
                val touchY = if (hostHeightPx > 1f) (event.touchY / hostHeightPx).coerceIn(0f, 1f) else 0.5f
                val leftEdge = event.swipeEdge != BackEventCompat.EDGE_RIGHT
                pop.swipeEdgeLeft = leftEdge
                pop.touchYFraction = touchY
                pop.swipeProgress = if (pop.kind == CupertinoNavTransitionKind.CARD_ZOOM) {
                    raw
                } else {
                    raw * CUPERTINO_HORIZONTAL_PREDICTIVE_MAX
                }
                if (pop.kind == CupertinoNavTransitionKind.CARD_ZOOM) {
                    pop.cardPose = computePredictiveCardZoomBackPose(
                        progress = raw,
                        swipeEdgeLeft = leftEdge,
                        touchYFraction = touchY,
                        hostWidthPx = hostWidthPx,
                        hostHeightPx = hostHeightPx,
                        maxCornerRadiusPx = cardSwipeMaxCornerPx,
                    )
                }
            }
            backCommitted = true
            if (interactivePop === pop) {
                finishInteractiveHandoff(pop, commit = latestHandlesBack && keyOf(latestCurrent) == pop.targetKey)
            } else if (!started && latestHandlesBack && keyOf(latestCurrent) == pop.targetKey) {
                // A button press has no preview. Let normal navigation animate the pop.
                latestOnCommitPop()
            }
        } catch (ce: CancellationException) {
            if (!backCommitted && interactivePop === pop) {
                finishInteractiveHandoff(pop, commit = false)
            }
            throw ce
        }
    }

    val edgeSwipeModifier = if (gesturesEnabled && !reduceMotion) {
        Modifier.pointerInput(currentKey, isRtl, hostWidthPx, edgeWidthPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val inLeadingEdge = if (!isRtl) {
                    down.position.x <= edgeWidthPx
                } else {
                    down.position.x >= hostWidthPx - edgeWidthPx
                }
                if (!inLeadingEdge || hostWidthPx <= 1f) return@awaitEachGesture

                val dragStart = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
                    val inward = overSlop * dirSign > 0f
                    if (inward) {
                        change.consume()
                    }
                } ?: return@awaitEachGesture

                val initialDelta = (dragStart.position.x - down.position.x) * dirSign
                if (initialDelta < -viewConfig.touchSlop * 0.5f) return@awaitEachGesture

                // Android may already have claimed this same edge touch.
                if (interactivePop?.interaction == InteractiveKind.PREDICTIVE_BACK) return@awaitEachGesture
                val pop = startInteractivePop() ?: return@awaitEachGesture
                pop.interaction = InteractiveKind.EDGE_DRAG
                pop.swipeEdgeLeft = !isRtl
                pop.touchYFraction = (down.position.y / hostHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                val velocityTracker = VelocityTracker()
                velocityTracker.addPosition(down.uptimeMillis, down.position)
                velocityTracker.addPosition(dragStart.uptimeMillis, dragStart.position)
                var totalInwardPx = initialDelta.coerceAtLeast(0f)

                state.isTransitioning = true
                interactivePop = pop
                fun updateDrag(px: Float) {
                    val p = (px / hostWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    pop.swipeProgress = p
                    if (pop.kind == CupertinoNavTransitionKind.CARD_ZOOM) {
                        pop.cardPose = computePredictiveCardZoomBackPose(
                            progress = p,
                            swipeEdgeLeft = pop.swipeEdgeLeft,
                            touchYFraction = pop.touchYFraction,
                            hostWidthPx = hostWidthPx,
                            hostHeightPx = hostHeightPx,
                            maxCornerRadiusPx = cardSwipeMaxCornerPx,
                        )
                    }
                }
                updateDrag(totalInwardPx)

                val completed = horizontalDrag(dragStart.id) { change: PointerInputChange ->
                    val dx = change.positionChange().x * dirSign
                    totalInwardPx = (totalInwardPx + dx).coerceIn(0f, hostWidthPx)
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    change.consume()
                    updateDrag(totalInwardPx)
                }

                if (interactivePop !== pop) return@awaitEachGesture
                val velocity = velocityTracker.calculateVelocity()
                val inwardVelocity = velocity.x * dirSign
                val shouldCommit = completed && shouldCommitEdgePop(
                    dragFraction = pop.swipeProgress,
                    inwardVelocityPxPerSec = inwardVelocity,
                    flingThresholdPxPerSec = flingThresholdPxPerSec,
                )
                val normalizedInitialVelocity = if (hostWidthPx > 1f) {
                    -(inwardVelocity / hostWidthPx)
                } else {
                    0f
                }
                finishInteractiveHandoff(
                    pop = pop,
                    commit = shouldCommit,
                    initialVelocity = normalizedInitialVelocity,
                )
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                hostWidthPx = coords.size.width.toFloat()
                hostHeightPx = coords.size.height.toFloat()
                hostTopLeftInWindow = coords.positionInWindow()
            }
            .then(edgeSwipeModifier),
    ) {
        val active = pendingTransition
        val popState = interactivePop

        when {
            active != null -> {
                val p = active.progress.value.coerceIn(0f, 1f)
                val underSlot = slotFor(active.under)
                val overSlot = slotFor(active.over)

                when (active.kind) {
                    CupertinoNavTransitionKind.HORIZONTAL -> {
                        // Underlay with -33% leading parallax and soft dim scrim
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = -CUPERTINO_UNDERLAY_PARALLAX * hostWidthPx * dirSign * p
                                },
                        ) {
                            underSlot()
                            if (p > 0.001f) {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = CUPERTINO_UNDERLAY_DIM_ALPHA * p)),
                                )
                            }
                        }

                        // Overlay sliding in from trailing side + leading edge drop shadow
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = hostWidthPx * dirSign * (1f - p)
                                },
                        ) {
                            if (p in 0.002f..0.998f) {
                                val shadowAlpha = CUPERTINO_EDGE_SHADOW_ALPHA * (1f - p).coerceIn(0f, 1f)
                                Box(
                                    Modifier
                                        .align(if (isRtl) Alignment.CenterEnd else Alignment.CenterStart)
                                        .fillMaxHeight()
                                        .width(edgeShadowWidth)
                                        .graphicsLayer {
                                            translationX = -edgeShadowWidth.toPx() * dirSign
                                        }
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = if (isRtl) {
                                                    listOf(Color.Black.copy(alpha = shadowAlpha), Color.Transparent)
                                                } else {
                                                    listOf(Color.Transparent, Color.Black.copy(alpha = shadowAlpha))
                                                },
                                            ),
                                        ),
                                )
                            }
                            Box(
                                Modifier.fillMaxSize()
                                    .backSlideCorners(active.predictiveSlide, 1f - p)
                                    .background(pageBackgroundColor),
                            ) {
                                overSlot()
                            }
                        }
                    }

                    CupertinoNavTransitionKind.CARD_ZOOM -> {
                        val zoomSource = active.zoomBounds
                        Box(Modifier.fillMaxSize()) {
                            underSlot()
                        }
                        if (zoomSource != null) {
                            val pose = resolveActiveZoomPose(
                                progress = p,
                                source = zoomSource,
                                hostWidthPx = hostWidthPx,
                                hostHeightPx = hostHeightPx,
                                hostTopLeftInWindow = hostTopLeftInWindow,
                                isClosing = active.isPop,
                                frozenSwipePose = active.frozenSwipePose,
                            )
                            MornyeZoomDetailOverlay(pose = pose) {
                                Box(Modifier.fillMaxSize().background(pageBackgroundColor)) {
                                    overSlot()
                                }
                            }
                        } else {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { translationX = hostWidthPx * dirSign * (1f - p) }
                                    .background(pageBackgroundColor),
                            ) {
                                overSlot()
                            }
                        }
                    }

                    CupertinoNavTransitionKind.FADE -> {
                        Box(Modifier.fillMaxSize()) {
                            underSlot()
                        }
                        if (p > 0.001f) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = p }
                                    .background(pageBackgroundColor),
                            ) {
                                overSlot()
                            }
                        }
                    }

                    CupertinoNavTransitionKind.INSTANT -> {
                        Box(Modifier.fillMaxSize()) {
                            slotFor(current)()
                        }
                    }
                }
            }

            popState != null -> {
                val underSlot = slotFor(popState.underlay)
                val targetSlot = slotFor(popState.target)
                val p = (1f - popState.swipeProgress).coerceIn(0f, 1f)

                if (popState.kind == CupertinoNavTransitionKind.CARD_ZOOM && popState.cardPose != null) {
                    Box(Modifier.fillMaxSize()) {
                        underSlot()
                    }
                    MornyeZoomDetailOverlay(pose = popState.cardPose!!) {
                        Box(Modifier.fillMaxSize().background(pageBackgroundColor)) {
                            targetSlot()
                        }
                    }
                } else {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = -CUPERTINO_UNDERLAY_PARALLAX * hostWidthPx * dirSign * p
                            },
                    ) {
                        underSlot()
                        if (p > 0.001f) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = CUPERTINO_UNDERLAY_DIM_ALPHA * p)),
                            )
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = hostWidthPx * dirSign * (1f - p)
                            },
                    ) {
                        if (p in 0.002f..0.998f) {
                            val shadowAlpha = CUPERTINO_EDGE_SHADOW_ALPHA * (1f - p).coerceIn(0f, 1f)
                            Box(
                                Modifier
                                    .align(if (isRtl) Alignment.CenterEnd else Alignment.CenterStart)
                                    .fillMaxHeight()
                                    .width(edgeShadowWidth)
                                    .graphicsLayer {
                                        translationX = -edgeShadowWidth.toPx() * dirSign
                                    }
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = if (isRtl) {
                                                listOf(Color.Black.copy(alpha = shadowAlpha), Color.Transparent)
                                            } else {
                                                listOf(Color.Transparent, Color.Black.copy(alpha = shadowAlpha))
                                            },
                                        ),
                                    ),
                            )
                        }
                        Box(
                            Modifier.fillMaxSize()
                                .backSlideCorners(popState.interaction == InteractiveKind.PREDICTIVE_BACK, 1f - p)
                                .background(pageBackgroundColor),
                        ) {
                            targetSlot()
                        }
                    }
                }
            }

            else -> {
                val waitingForTransition = keyOf(settled) != currentKey
                val instantTabSwap = isTabOf(settled) && isTabOf(current)
                if (waitingForTransition && !reduceMotion && !instantTabSwap) {
                    val isWaitingPop = currentDepth < settledDepth
                    if (isWaitingPop) {
                        // Mount the returning underlay at its real onscreen slot behind the
                        // closing page so `cardZoomSource` `onPlaced` never sees a +100_000f
                        // translation and clears `recentBounds` before `peek()` runs.
                        Box(Modifier.fillMaxSize()) {
                            slotFor(current)()
                        }
                        Box(Modifier.fillMaxSize().background(pageBackgroundColor)) {
                            slotFor(settled)()
                        }
                    } else {
                        // Hold the settled page visible on Frame 0 while pre-mounting the incoming
                        // destination offscreen until LaunchedEffect(currentKey) starts the transition,
                        // preventing a 1-frame full-screen flash before the slide/zoom begins.
                        Box(Modifier.fillMaxSize()) {
                            slotFor(settled)()
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = hostWidthPx * dirSign + 100_000f
                                    alpha = 0f
                                },
                        ) {
                            slotFor(current)()
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize()) {
                        slotFor(current)()
                    }
                }
            }
        }
    }
}
