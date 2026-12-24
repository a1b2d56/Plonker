/*
 * FloatingTabBar v1.0.1 by Elyes Mansour
 * https://github.com/elyesmansour/compose-floating-tab-bar
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Modified to fold continuously using Mornye's single-spring layout:
 * - One unbounded Animatable driven by MornyeMotion.glassMorphSpring drives the
 *   continuous transition between expanded pill + top accessory (0f) and
 *   compact corner circles framing the inline mini-player capsule (1f).
 * - All tabs, labels, and selection pill fade smoothly before the shrinking glass
 *   narrows past them, while the leading and standalone tab icons ride continuously
 *   into 52dp side circles with velocity-driven capsule squash and stretch.
 */

package com.music.bitchord.ui.components.floatingtabbar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.LocalGlassExport
import com.music.bitchord.ui.components.LocalLiquidGlassEnabled
import com.music.bitchord.ui.components.MORNYE_GLASS_SCALE
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.components.mornyeGlassPress
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.rememberMotionPace
import com.music.bitchord.ui.motion.rememberReduceMotion
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** Hoisted so the default is one stable lambda rather than a new one per call. */
private val DefaultTabBarContentModifier: @Composable () -> Modifier = { Modifier }

internal val MORNYE_COMPACT_CIRCLE_SIZE = 52.dp
internal val MORNYE_COMPACT_GAP = 8.dp
internal val MORNYE_MINI_EXPANDED_HEIGHT = 48.dp
internal val MORNYE_MINI_COMPACT_HEIGHT = 52.dp

internal fun computeFoldAmount(rawFold: Float): Float {
    val clamped = rawFold.coerceIn(0f, 1f)
    return when {
        clamped > 0.995f -> 1f
        clamped < 0.005f -> 0f
        else -> clamped
    }
}

internal fun computeFoldTabContentOpacity(foldFraction: Float): Float =
    (1f - foldFraction / 0.45f).coerceIn(0f, 1f)

internal data class FoldCapsuleStretch(
    val scaleX: Float,
    val scaleY: Float,
)

internal fun computeFoldCapsuleStretch(
    rawFold: Float,
    velocity: Float,
): FoldCapsuleStretch {
    val clamped = rawFold.coerceIn(0f, 1f)
    val grown = clamped.toDouble().pow(0.6).toFloat() * (1f + abs(rawFold - clamped) * 2f)
    val stretch = (abs(velocity) * 0.045f).coerceIn(0f, 0.28f)
    return FoldCapsuleStretch(
        scaleX = grown * (1f + stretch),
        scaleY = grown * (1f - stretch * 0.6f),
    )
}

internal data class FoldTargets(
    val leadingTargetCenterX: Float,
    val trailingTargetCenterX: Float,
    val compactCenterFromBottom: Float,
    val inlineBottomLiftPx: Float,
)

internal fun computeFoldTargets(
    barWidthPx: Float,
    expandedBarHeightPx: Float,
    compactSizePx: Float,
    compactGapPx: Float,
    hasAccessory: Boolean,
    hasLeading: Boolean,
    hasTrailing: Boolean,
): FoldTargets {
    val halfCircle = compactSizePx / 2f
    val inlineLift = ((expandedBarHeightPx - compactSizePx) / 2f).coerceAtLeast(0f)
    val centerFromBottom = inlineLift + halfCircle
    val (leadX, trailX) = when {
        hasAccessory -> halfCircle to (barWidthPx - halfCircle)
        hasLeading && hasTrailing -> {
            val halfGroup = compactSizePx + compactGapPx / 2f
            (barWidthPx / 2f - halfGroup + halfCircle) to (barWidthPx / 2f + halfGroup - halfCircle)
        }
        else -> (barWidthPx / 2f) to (barWidthPx / 2f)
    }
    return FoldTargets(
        leadingTargetCenterX = leadX,
        trailingTargetCenterX = trailX,
        compactCenterFromBottom = centerFromBottom,
        inlineBottomLiftPx = inlineLift,
    )
}

/**
 * A floating tab bar that can transition between inline and expanded states.
 *
 * @param isInline controls the FloatingTabBar's inline state
 * @param selectedTabKey the key of the currently selected tab
 * @param modifier the modifier to be applied to the tab bar
 * @param colors the colors used by the tab bar components
 * @param shapes the shapes used by the tab bar components
 * @param sizes the sizes and spacing used by the tab bar components
 * @param elevations the elevation values used by the tab bar components
 * @param tabBarContentModifier modifier applied to the tab bar sections containing the grouped tabs and standalone tab.
 * It is applied after the default styling (background, shadow, clip) but before any content padding.
 * @param inlineAccessory the accessory composable that appears in inline state (e.g., compact media player)
 * @param expandedAccessory the accessory composable that appears in expanded state (e.g., full media player)
 * @param contentKey optional key that when changed retriggers the content lambda
 * @param content the content defining the tabs
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FloatingTabBar(
    isInline: Boolean,
    selectedTabKey: Any?,
    modifier: Modifier = Modifier,
    tabBarContentModifier: @Composable () -> Modifier = DefaultTabBarContentModifier,
    inlineAccessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? = null,
    expandedAccessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? = null,
    continuousAccessory: (@Composable (Modifier, isInline: Boolean, foldFraction: Float) -> Unit)? = null,
    colors: FloatingTabBarColors = FloatingTabBarDefaults.colors(),
    shapes: FloatingTabBarShapes = FloatingTabBarDefaults.shapes(),
    sizes: FloatingTabBarSizes = FloatingTabBarDefaults.sizes(),
    elevations: FloatingTabBarElevations = FloatingTabBarDefaults.elevations(),
    contentKey: Any? = null,
    content: FloatingTabBarScope.() -> Unit
) {
    val scrollConnection = rememberFloatingTabBarScrollConnection(
        initialIsInline = isInline,
        inlineBehavior = FloatingTabBarInlineBehavior.Never
    )

    LaunchedEffect(isInline) {
        if (isInline) scrollConnection.inline() else scrollConnection.expand()
    }

    FloatingTabBar(
        selectedTabKey = selectedTabKey,
        scrollConnection = scrollConnection,
        modifier = modifier,
        tabBarContentModifier = tabBarContentModifier,
        inlineAccessory = inlineAccessory,
        expandedAccessory = expandedAccessory,
        continuousAccessory = continuousAccessory,
        colors = colors,
        shapes = shapes,
        sizes = sizes,
        elevations = elevations,
        contentKey = contentKey,
        content = content
    )
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FloatingTabBar(
    selectedTabKey: Any?,
    scrollConnection: FloatingTabBarScrollConnection,
    modifier: Modifier = Modifier,
    tabBarContentModifier: @Composable () -> Modifier = DefaultTabBarContentModifier,
    @Suppress("UNUSED_PARAMETER") inlineAccessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") expandedAccessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? = null,
    continuousAccessory: (@Composable (Modifier, isInline: Boolean, foldFraction: Float) -> Unit)? = null,
    colors: FloatingTabBarColors = FloatingTabBarDefaults.colors(),
    shapes: FloatingTabBarShapes = FloatingTabBarDefaults.shapes(),
    sizes: FloatingTabBarSizes = FloatingTabBarDefaults.sizes(),
    elevations: FloatingTabBarElevations = FloatingTabBarDefaults.elevations(),
    contentKey: Any? = null,
    mergeStandaloneWhenExpanded: Boolean = false,
    content: FloatingTabBarScope.() -> Unit
) {
    val scope = remember(contentKey) { FloatingTabBarScopeImpl().apply { content() } }
    val pace = rememberMotionPace()
    val reduceMotion = rememberReduceMotion()
    val density = LocalDensity.current

    val fold = remember { Animatable(if (scrollConnection.isInline) 1f else 0f) }
    LaunchedEffect(scrollConnection.isInline, pace, reduceMotion) {
        val target = if (scrollConnection.isInline) 1f else 0f
        if (reduceMotion) {
            fold.snapTo(target)
        } else if (fold.targetValue != target || fold.value != target) {
            fold.animateTo(
                targetValue = target,
                animationSpec = MornyeMotion.glassMorphSpring<Float>(pace = pace),
            )
        }
    }

    val isInlineCompact by remember { derivedStateOf { computeFoldAmount(fold.value) >= 0.5f } }
    val sideCirclesActive by remember { derivedStateOf { computeFoldAmount(fold.value) > 0f } }
    val foldFractionNow by remember { derivedStateOf { computeFoldAmount(fold.value) } }

    var barWidthPx by remember { mutableFloatStateOf(0f) }
    var expandedTabsHeightPx by remember {
        mutableFloatStateOf(with(density) { 64.dp.toPx() })
    }
    val restIconCoords = remember { mutableStateMapOf<Any, Offset>() }

    val standaloneTab = scope.standaloneTab
    val inlineTab = scope.getInlineTab(selectedTabKey)
    val pillTabs = standaloneTab
        ?.takeIf { mergeStandaloneWhenExpanded }
        ?.let { scope.tabs + it }
        ?: scope.tabs
    val hasTabGroup = pillTabs.isNotEmpty()
    val hasLeading = inlineTab != null
    val hasTrailing = standaloneTab != null

    val hasAccessoryNow = continuousAccessory != null
    var lastValidAccessory by remember { mutableStateOf(continuousAccessory) }
    if (continuousAccessory != null) {
        lastValidAccessory = continuousAccessory
    }
    val targetAccessory = continuousAccessory ?: lastValidAccessory
    val isAccessoryVisible = hasAccessoryNow && targetAccessory != null
    val accessoryVisibility = remember { MutableTransitionState(isAccessoryVisible) }
    accessoryVisibility.targetState = isAccessoryVisible

    val compactSizePx = with(density) { MORNYE_COMPACT_CIRCLE_SIZE.toPx() }
    val compactGapPx = with(density) { sizes.inlineComponentSpacing.toPx() }
    val expandedSpacingPx = with(density) { sizes.componentSpacing.toPx() }
    val miniExpandedHeightPx = with(density) { MORNYE_MINI_EXPANDED_HEIGHT.toPx() }
    val miniCompactHeightPx = with(density) { MORNYE_MINI_COMPACT_HEIGHT.toPx() }

    val targets = computeFoldTargets(
        barWidthPx = barWidthPx,
        expandedBarHeightPx = expandedTabsHeightPx,
        compactSizePx = compactSizePx,
        compactGapPx = compactGapPx,
        hasAccessory = accessoryVisibility.targetState || accessoryVisibility.currentState,
        hasLeading = hasLeading,
        hasTrailing = hasTrailing,
    )

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { barWidthPx = it.width.toFloat() },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (targetAccessory != null) {
                AnimatedVisibility(
                    visibleState = accessoryVisibility,
                    enter = fadeIn(MornyeMotion.effectsFastSpring(pace = pace, reduceMotion = reduceMotion)) +
                        expandVertically(
                            animationSpec = MornyeMotion.glassMorphSpring(pace = pace, reduceMotion = reduceMotion),
                        ),
                    exit = fadeOut(MornyeMotion.effectsFastSpring(pace = pace, reduceMotion = reduceMotion)) +
                        shrinkVertically(
                            animationSpec = MornyeMotion.fastSpring(pace = pace, reduceMotion = reduceMotion),
                        ),
                    modifier = Modifier.fillMaxWidth().zIndex(1f),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        propagateMinConstraints = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .layout { measurable, constraints ->
                                val amount = computeFoldAmount(fold.value)
                                val maxW = constraints.maxWidth
                                val sideSpace = compactSizePx + compactGapPx
                                val startSpacer = if (hasLeading) lerp(0f, sideSpace, amount) else 0f
                                val endSpacer = if (hasTrailing) lerp(0f, sideSpace, amount) else 0f
                                val childW = (maxW - startSpacer - endSpacer).roundToInt().coerceAtLeast(1)
                                val minH = lerp(miniExpandedHeightPx, miniCompactHeightPx, amount)
                                    .roundToInt()
                                    .coerceAtLeast(1)
                                val placeable = measurable.measure(
                                    constraints.copy(minWidth = childW, maxWidth = childW, minHeight = minH),
                                )
                                val currentTargets = computeFoldTargets(
                                    barWidthPx = maxW.toFloat(),
                                    expandedBarHeightPx = expandedTabsHeightPx,
                                    compactSizePx = compactSizePx,
                                    compactGapPx = compactGapPx,
                                    hasAccessory = true,
                                    hasLeading = hasLeading,
                                    hasTrailing = hasTrailing,
                                )
                                val bottomPad = lerp(expandedSpacingPx, currentTargets.inlineBottomLiftPx, amount)
                                    .roundToInt()
                                    .coerceAtLeast(0)
                                layout(maxW, placeable.height + bottomPad) {
                                    placeable.placeRelative(startSpacer.roundToInt(), 0)
                                }
                            },
                    ) {
                        val elev = lerp(elevations.expandedElevation.value, elevations.inlineElevation.value, foldFractionNow).dp
                        val targetMinHeight = lerp(MORNYE_MINI_EXPANDED_HEIGHT, MORNYE_COMPACT_CIRCLE_SIZE, foldFractionNow)
                        targetAccessory(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = targetMinHeight)
                                .shadow(shape = shapes.accessoryShape, elevation = elev)
                                .background(color = colors.accessoryBackgroundColor, shape = shapes.accessoryShape)
                                .clip(shapes.accessoryShape),
                            isInlineCompact,
                            foldFractionNow,
                        )
                    }
                }
            }

            if (hasTabGroup) {
                FoldableExpandedTabs(
                    tabs = pillTabs,
                    selectedTabKey = selectedTabKey,
                    leadingTabKey = inlineTab?.key,
                    standaloneTabKey = standaloneTab?.key,
                    foldValue = { fold.value },
                    isInteractive = !isInlineCompact,
                    compactSizePx = compactSizePx,
                    leadingTargetLeftFromStartPx = (targets.leadingTargetCenterX - compactSizePx / 2f).coerceAtLeast(0f),
                    inlineBottomLiftPx = targets.inlineBottomLiftPx,
                    shapes = shapes,
                    sizes = sizes,
                    colors = colors,
                    elevations = elevations,
                    tabBarContentModifier = tabBarContentModifier,
                    onExpandedHeightMeasured = { expandedTabsHeightPx = it },
                    onIconRestCenterMeasured = { key, centerInExpanded ->
                        restIconCoords[key] = centerInExpanded
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(0f)
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val amount = computeFoldAmount(fold.value)
                            val targetCollapsedH = if (isAccessoryVisible) {
                                0f
                            } else {
                                compactSizePx + targets.inlineBottomLiftPx
                            }
                            val slotH = lerp(placeable.height.toFloat(), targetCollapsedH, amount)
                                .roundToInt()
                                .coerceAtLeast(0)
                            layout(placeable.width, slotH) {
                                if (amount < 1f) {
                                    placeable.placeRelative(0, slotH - placeable.height)
                                }
                            }
                        },
                )
            }
        }

        if (sideCirclesActive) {
            Box(Modifier.matchParentSize().zIndex(2f)) {
                if (inlineTab != null) {
                    val defaultLeadX = (compactSizePx / 2f)
                    val defaultY = expandedTabsHeightPx / 2f
                    MovingFoldCircle(
                        tab = inlineTab,
                        isLeading = true,
                        isInteractive = isInlineCompact,
                        foldValue = { fold.value },
                        foldVelocity = { fold.velocity },
                        compactSizePx = compactSizePx,
                        restCenter = { restIconCoords[inlineTab.key] ?: Offset(defaultLeadX, defaultY) },
                        targetCenter = Offset(targets.leadingTargetCenterX, targets.compactCenterFromBottom),
                        onClick = {
                            scrollConnection.expand()
                            inlineTab.onClick()
                        },
                        shapes = shapes,
                        colors = colors,
                        elevations = elevations,
                        tabBarContentModifier = tabBarContentModifier,
                    )
                }
                if (standaloneTab != null) {
                    val defaultTrailX = (barWidthPx - compactSizePx / 2f).coerceAtLeast(compactSizePx / 2f)
                    val defaultY = expandedTabsHeightPx / 2f
                    MovingFoldCircle(
                        tab = standaloneTab,
                        isLeading = false,
                        isInteractive = isInlineCompact,
                        foldValue = { fold.value },
                        foldVelocity = { fold.velocity },
                        compactSizePx = compactSizePx,
                        restCenter = { restIconCoords[standaloneTab.key] ?: Offset(defaultTrailX, defaultY) },
                        targetCenter = Offset(targets.trailingTargetCenterX, targets.compactCenterFromBottom),
                        onClick = standaloneTab.onClick,
                        shapes = shapes,
                        colors = colors,
                        elevations = elevations,
                        tabBarContentModifier = tabBarContentModifier,
                    )
                }
            }
        }
    }
}

/**
 * A [NestedScrollConnection] that handles scroll events to transition between inline and expanded states.
 *
 * @param initialIsInline Initial state of the tab bar (inline or expanded).
 * @param scrollThresholdPx The minimum scroll distance in pixels required to trigger a state change.
 * @param inlineBehavior Defines when the tab bar should transition to inline state.
 */
class FloatingTabBarScrollConnection(
    initialIsInline: Boolean = false,
    private val scrollThresholdPx: Float,
    private val inlineBehavior: FloatingTabBarInlineBehavior = FloatingTabBarInlineBehavior.OnScrollDown
) : NestedScrollConnection {
    var isInline by mutableStateOf(initialIsInline)
        private set

    private var accumulatedScroll = 0f

    fun expand() {
        isInline = false
        accumulatedScroll = 0f
    }

    fun inline() {
        isInline = true
        accumulatedScroll = 0f
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        // If behavior is Never, don't change state
        if (inlineBehavior == FloatingTabBarInlineBehavior.Never) {
            return Offset.Zero
        }

        val scrollDelta = available.y

        // Reset accumulated scroll if changing direction
        if ((accumulatedScroll > 0 && scrollDelta < 0) || (accumulatedScroll < 0 && scrollDelta > 0)) {
            accumulatedScroll = 0f
        }

        // Accumulate scroll
        accumulatedScroll += scrollDelta

        when (inlineBehavior) {
            FloatingTabBarInlineBehavior.OnScrollDown -> {
                // Check if we've scrolled enough to trigger state change
                if (accumulatedScroll <= -scrollThresholdPx && !isInline) {
                    // Scrolling down enough - transition to inline mode
                    isInline = true
                    accumulatedScroll = 0f // Reset after state change
                } else if (accumulatedScroll >= scrollThresholdPx && isInline) {
                    // Scrolling up enough - transition to expanded mode
                    isInline = false
                    accumulatedScroll = 0f // Reset after state change
                }
            }

            FloatingTabBarInlineBehavior.OnScrollUp -> {
                // Check if we've scrolled enough to trigger state change
                if (accumulatedScroll >= scrollThresholdPx && !isInline) {
                    // Scrolling up enough - transition to inline mode
                    isInline = true
                    accumulatedScroll = 0f // Reset after state change
                } else if (accumulatedScroll <= -scrollThresholdPx && isInline) {
                    // Scrolling down enough - transition to expanded mode
                    isInline = false
                    accumulatedScroll = 0f // Reset after state change
                }
            }

            FloatingTabBarInlineBehavior.Never -> {
                // Already handled above, but included for completeness
            }
        }

        return Offset.Zero // Don't consume the scroll, let it pass through
    }
}

/**
 * Creates and remembers a [FloatingTabBarScrollConnection] instance.
 *
 * @param initialIsInline Initial state of the tab bar (inline or expanded). Default is false.
 * @param scrollThreshold The minimum scroll distance required to trigger a state change. Default is 50.dp.
 * @param inlineBehavior Defines when the tab bar should transition to inline state. Default is [FloatingTabBarInlineBehavior.OnScrollDown].
 * @return A remembered [FloatingTabBarScrollConnection] instance.
 */
@Composable
fun rememberFloatingTabBarScrollConnection(
    initialIsInline: Boolean = false,
    scrollThreshold: Dp = 28.dp,
    inlineBehavior: FloatingTabBarInlineBehavior = FloatingTabBarInlineBehavior.OnScrollDown
): FloatingTabBarScrollConnection = with(LocalDensity.current) {
    val scrollThresholdPx = scrollThreshold.toPx()
    remember(scrollThresholdPx, inlineBehavior, initialIsInline) {
        FloatingTabBarScrollConnection(initialIsInline, scrollThresholdPx, inlineBehavior)
    }
}

/**
 * Defines when the floating tab bar should transition to inline state.
 */
enum class FloatingTabBarInlineBehavior {
    /** Never transition to inline - it stays in expanded state */
    Never,

    /** Transition to inline when scrolling down */
    OnScrollDown,

    /** Transition to inline when scrolling up */
    OnScrollUp
}

interface FloatingTabBarScope {
    /**
     * Adds a regular tab to the floating tab bar.
     *
     * @param key Unique identifier for the tab
     * @param title Composable content for the tab title
     * @param icon Composable content for the tab icon
     * @param onClick Callback invoked when the tab is clicked
     * @param indication Optional indication provider for touch feedback, defaults to LocalIndication.current
     */
    fun tab(
        key: Any,
        title: @Composable () -> Unit,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)? = { LocalIndication.current }
    )

    /**
     * Adds a standalone tab to the floating tab bar.
     *
     * Note: Calling this method more than once will override the previous standalone tab value.
     *
     * @param key Unique identifier for the standalone tab
     * @param icon Composable content for the tab icon
     * @param onClick Callback invoked when the tab is clicked
     * @param indication Optional indication provider for touch feedback, defaults to LocalIndication.current
     * @param title Shown only when the tab is merged into the expanded pill
     */
    fun standaloneTab(
        key: Any,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)? = { LocalIndication.current },
        title: @Composable () -> Unit = {},
    )
}

@Immutable
internal data class InlineRowGaps(
    val accessoryStart: Dp,
    val accessoryEnd: Dp,
    val betweenTabs: Dp,
)

internal fun inlineRowGaps(
    hasInlineTab: Boolean,
    hasStandaloneTab: Boolean,
    spacing: Dp,
): InlineRowGaps = InlineRowGaps(
    accessoryStart = if (hasInlineTab) spacing else 0.dp,
    accessoryEnd = if (!hasInlineTab && hasStandaloneTab) spacing else 0.dp,
    betweenTabs = if (hasInlineTab && hasStandaloneTab) spacing else 0.dp,
)

@Composable
private fun MovingFoldCircle(
    tab: FloatingTabBarTab,
    isLeading: Boolean,
    isInteractive: Boolean,
    foldValue: () -> Float,
    foldVelocity: () -> Float,
    compactSizePx: Float,
    restCenter: () -> Offset,
    targetCenter: Offset,
    onClick: () -> Unit,
    shapes: FloatingTabBarShapes,
    colors: FloatingTabBarColors,
    elevations: FloatingTabBarElevations,
    tabBarContentModifier: @Composable () -> Modifier,
) {
    val sizePx = compactSizePx.roundToInt().coerceAtLeast(1)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(Constraints.fixed(sizePx, sizePx))
                val amount = computeFoldAmount(foldValue())
                val start = restCenter()
                val cx = lerp(start.x, targetCenter.x, amount)
                val cyFromBottom = lerp(start.y, targetCenter.y, amount)
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val x = (cx - sizePx / 2f).roundToInt()
                    val y = (constraints.maxHeight - cyFromBottom - sizePx / 2f).roundToInt()
                    placeable.placeRelative(x, y)
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val raw = foldValue()
                    val amount = computeFoldAmount(raw)
                    val visibleSurface = if (isLeading) amount >= 1f else amount > 0f
                    if (!visibleSurface) {
                        alpha = 0f
                    } else {
                        alpha = 1f
                        val stretch = computeFoldCapsuleStretch(raw, foldVelocity())
                        scaleX = stretch.scaleX
                        scaleY = stretch.scaleY
                    }
                }
                .shadow(
                    shape = shapes.standaloneTabShape,
                    elevation = elevations.inlineElevation,
                )
                .background(
                    color = colors.backgroundColor,
                    shape = shapes.standaloneTabShape,
                )
                .clip(shapes.standaloneTabShape)
                .then(tabBarContentModifier()),
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .mornyeGlassPress(MORNYE_GLASS_SCALE, enabled = isInteractive)
                .clip(shapes.standaloneTabShape)
                .clickable(
                    enabled = isInteractive,
                    onClick = onClick,
                    indication = tab.indication?.invoke(),
                    interactionSource = remember { MutableInteractionSource() },
                )
                .graphicsLayer {
                    alpha = if (foldValue() > 0f) 1f else 0f
                },
        ) {
            tab.icon()
        }
    }
}

@Composable
private fun FoldableExpandedTabs(
    tabs: List<FloatingTabBarTab>,
    selectedTabKey: Any?,
    leadingTabKey: Any?,
    standaloneTabKey: Any?,
    foldValue: () -> Float,
    isInteractive: Boolean,
    compactSizePx: Float,
    leadingTargetLeftFromStartPx: Float,
    inlineBottomLiftPx: Float,
    shapes: FloatingTabBarShapes,
    sizes: FloatingTabBarSizes,
    colors: FloatingTabBarColors,
    elevations: FloatingTabBarElevations,
    modifier: Modifier = Modifier,
    tabBarContentModifier: @Composable () -> Modifier,
    onExpandedHeightMeasured: (Float) -> Unit,
    onIconRestCenterMeasured: (Any, Offset) -> Unit,
) {
    val selectedTabIndex = tabs.indexOfFirst { it.key == selectedTabKey }
    val currentSelectedTabIndex by rememberUpdatedState(selectedTabIndex)
    val pace = rememberMotionPace()
    val reduceAnimation = rememberReduceMotion()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val selectionSpec: AnimationSpec<Float> = MornyeMotion.snappySpring(pace = pace, reduceMotion = reduceAnimation)
    val haptics = rememberHaptics()

    val coroutineScope = rememberCoroutineScope()
    val useGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    val glassPill = useGlass && !reduceDynamicBlur
    val pill = remember { GlassPillMotion(coroutineScope, selectedTabIndex.coerceAtLeast(0)) }
    pill.reduceMotion = reduceAnimation
    pill.motionPace = pace
    pill.canLift = !reduceAnimation && isInteractive
    val barGlass = rememberLayerBackdrop()
    val tabRow = rememberLayerBackdrop()

    var rowSize by remember { mutableStateOf(IntSize.Zero) }
    var barCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var lastHapticTab by remember { mutableIntStateOf(selectedTabIndex) }
    var lastSelectedTabIndex by remember { mutableIntStateOf(selectedTabIndex) }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val tabCount = tabs.size
    val tabSpacingPx = with(density) { sizes.tabSpacing.toPx() }
    val tabWidthPx = if (rowSize.width > 0 && tabCount > 0) {
        (rowSize.width - tabSpacingPx * (tabCount - 1)) / tabCount
    } else {
        0f
    }
    val tabStepPx = if (rowSize.width > 0 && tabCount > 0) {
        (rowSize.width + tabSpacingPx) / tabCount
    } else {
        0f
    }
    pill.stepDp = tabStepPx / density.density
    val currentTabStepPx by rememberUpdatedState(tabStepPx)
    val currentIsRtl by rememberUpdatedState(isRtl)
    val currentTabs by rememberUpdatedState(tabs)
    val currentIsInteractive by rememberUpdatedState(isInteractive)

    val contentPadding = sizes.tabBarContentPadding
    val padLeftPx = with(density) { contentPadding.calculateLeftPadding(layoutDirection).toPx() }
    val padTopPx = with(density) { contentPadding.calculateTopPadding().toPx() }
    val padBottomPx = with(density) { contentPadding.calculateBottomPadding().toPx() }
    val rowHeightPx = rowSize.height.toFloat()
    val restSize = Size(tabWidthPx, rowHeightPx)
    val liftedHeightPx = rowHeightPx + padTopPx + padBottomPx +
        with(density) { PILL_GROW_HEIGHT.toPx() }
    val liftedSize = if (rowHeightPx > 0f) {
        Size(liftedHeightPx * tabWidthPx / rowHeightPx, liftedHeightPx)
    } else {
        restSize
    }
    val pillCenterInRow: (Float) -> Offset = { position ->
        val x = position * tabStepPx + tabWidthPx / 2f
        Offset(if (isRtl) rowSize.width - x else x, rowHeightPx / 2f)
    }
    val showPill = selectedTabIndex >= 0 && tabWidthPx > 0f

    LaunchedEffect(selectedTabIndex) {
        if (selectedTabIndex >= 0) {
            if (lastSelectedTabIndex < 0) {
                pill.snapTo(selectedTabIndex)
            } else {
                pill.animateTo(selectedTabIndex)
            }
        }
        lastSelectedTabIndex = selectedTabIndex
        lastHapticTab = selectedTabIndex
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                barCoords = coords
                if (coords.size.height > 0) {
                    onExpandedHeightMeasured(coords.size.height.toFloat())
                }
            },
    ) {
        // Layer 1: Morphing glass pill background shrinking continuously from full-width pill into 52dp corner circle.
        CompositionLocalProvider(LocalGlassExport provides barGlass) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .layout { measurable, constraints ->
                        val amount = computeFoldAmount(foldValue())
                        val fullW = constraints.maxWidth.coerceAtLeast(1)
                        val fullH = constraints.maxHeight.coerceAtLeast(1)
                        val w = lerp(fullW.toFloat(), compactSizePx, amount).roundToInt().coerceAtLeast(1)
                        val h = lerp(fullH.toFloat(), compactSizePx, amount).roundToInt().coerceAtLeast(1)
                        val x = lerp(0f, leadingTargetLeftFromStartPx, amount).roundToInt()
                        val targetTop = (fullH - compactSizePx - inlineBottomLiftPx).coerceAtLeast(0f)
                        val y = lerp(0f, targetTop, amount).roundToInt()
                        val placeable = measurable.measure(Constraints.fixed(w, h))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.placeRelative(x, y)
                        }
                    }
                    .graphicsLayer {
                        val amount = computeFoldAmount(foldValue())
                        alpha = if (amount >= 1f) 0f else 1f
                        val lift = maxOf(pill.liftX, pill.liftY).coerceIn(0f, 1.35f)
                        if (lift > 0f && !reduceAnimation && amount < 0.05f) {
                            transformOrigin = TransformOrigin.Center
                            scaleX = 1f + 0.025f * lift
                            scaleY = 1f + 0.06f * lift
                        }
                    }
                    .shadow(
                        shape = shapes.tabBarShape,
                        elevation = elevations.expandedElevation,
                    )
                    .background(
                        color = colors.backgroundColor,
                        shape = shapes.tabBarShape,
                    )
                    .clip(shapes.tabBarShape)
                    .then(tabBarContentModifier()),
            )
        }

        // Layer 2: Fixed-height foreground (tabs + labels + flat pill) fading cleanly before glass narrows past them.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding)
                .graphicsLayer {
                    alpha = computeFoldTabContentOpacity(computeFoldAmount(foldValue()))
                },
        ) {
            if (showPill && (!glassPill || pill.isFlat)) {
                val pillPlacementModifier = Modifier.pillPlacement(
                    center = { pillCenterInRow(pill.position) },
                    size = {
                        val lifted = pill.liveSize(restSize, liftedSize)
                        val lag = abs(pill.index.toFloat() - pill.position).coerceIn(0f, 1f)
                        Size(
                            lifted.width * (1f + lag * 0.14f),
                            lifted.height * (1f - lag * 0.07f),
                        )
                    },
                )
                FlatSelectionPill(
                    color = colors.indicatorColor,
                    modifier = Modifier
                        .matchParentSize()
                        .then(pillPlacementModifier),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(sizes.tabSpacing),
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { rowSize = it }
                    .layerBackdrop(tabRow)
                    .pointerInput(pill) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            if (!currentIsInteractive) return@awaitEachGesture
                            pill.startHold()
                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                if (event.changes.none { it.pressed }) break
                            }
                            pill.endHold()
                        }
                    }
                    .pointerInput(Unit) {
                        var totalDrag = 0f
                        var dragStartIndex = currentSelectedTabIndex
                        var direction = 1f
                        var step = 0f
                        var holding = false
                        detectHorizontalDragGestures(
                            onDragStart = {
                                step = currentTabStepPx
                                holding = currentIsInteractive && currentSelectedTabIndex >= 0 && step > 0f
                                if (!holding) return@detectHorizontalDragGestures
                                direction = if (currentIsRtl) -1f else 1f
                                totalDrag = 0f
                                dragStartIndex = currentSelectedTabIndex
                                pill.startDrag()
                            },
                            onDragCancel = {
                                if (holding) pill.release(currentSelectedTabIndex)
                                holding = false
                            },
                            onDragEnd = {
                                if (!holding) return@detectHorizontalDragGestures
                                holding = false
                                val dragPosition = tabPillDragPosition(
                                    selectedIndex = dragStartIndex,
                                    dragPx = totalDrag,
                                    stepPx = step,
                                    lastIndex = currentTabs.lastIndex,
                                )
                                val newIndex = dragPosition
                                    .coerceIn(0f, currentTabs.lastIndex.toFloat())
                                    .roundToInt()
                                pill.release(newIndex)
                                if (newIndex != currentSelectedTabIndex) {
                                    currentTabs[newIndex].onClick()
                                }
                            },
                            onHorizontalDrag = { _, delta ->
                                if (!holding) return@detectHorizontalDragGestures
                                totalDrag += delta * direction
                                val dragPosition = tabPillDragPosition(
                                    selectedIndex = dragStartIndex,
                                    dragPx = totalDrag,
                                    stepPx = step,
                                    lastIndex = currentTabs.lastIndex,
                                )
                                pill.dragTo(dragPosition)

                                val approximateTab = dragPosition
                                    .coerceIn(0f, currentTabs.lastIndex.toFloat())
                                    .roundToInt()
                                if (approximateTab != lastHapticTab) {
                                    haptics.play(Haptic.Tick)
                                    lastHapticTab = approximateTab
                                }
                            },
                        )
                    },
            ) {
                tabs.forEach { tab ->
                    val isSelected = tab.key == selectedTabKey
                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.08f else 1f,
                        animationSpec = selectionSpec,
                        label = "glassTabScale",
                    )
                    val isMovingRole = tab.key == leadingTabKey || tab.key == standaloneTabKey
                    Tab(
                        icon = {
                            Box(
                                modifier = Modifier
                                    .onGloballyPositioned { iconCoords ->
                                        val parent = barCoords
                                        if (isMovingRole && parent != null && parent.isAttached && iconCoords.isAttached && computeFoldAmount(foldValue()) == 0f) {
                                            val visualCenter = parent.localPositionOf(
                                                iconCoords,
                                                Offset(iconCoords.size.width / 2f, iconCoords.size.height / 2f),
                                            )
                                            val startX = if (isRtl) parent.size.width - visualCenter.x else visualCenter.x
                                            val fromBottom = (parent.size.height - visualCenter.y).coerceAtLeast(0f)
                                            onIconRestCenterMeasured(tab.key, Offset(startX, fromBottom))
                                        }
                                    }
                                    .graphicsLayer {
                                        alpha = if (isMovingRole && computeFoldAmount(foldValue()) > 0f) 0f else 1f
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    },
                            ) {
                                tab.icon()
                            }
                        },
                        title = { tab.title() },
                        isInline = false,
                        modifier = Modifier
                            .weight(1f)
                            .mornyeGlassPress(MORNYE_GLASS_SCALE, enabled = isInteractive)
                            .clip(shapes.tabShape)
                            .clickable(
                                enabled = isInteractive,
                                onClick = tab.onClick,
                                indication = tab.indication?.invoke(),
                                interactionSource = remember { MutableInteractionSource() },
                            )
                            .padding(sizes.tabExpandedContentPadding),
                    )
                }
            }
        }

        if (glassPill && showPill && !pill.isFlat) {
            GlassSelectionPill(
                motion = pill,
                fillColor = colors.indicatorColor,
                barGlass = barGlass,
                tabRow = tabRow,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        alpha = computeFoldTabContentOpacity(computeFoldAmount(foldValue()))
                    }
                    .pillPlacement(
                        center = { pillCenterInRow(pill.position) + Offset(padLeftPx, padTopPx) },
                        size = { pill.liveSize(restSize, liftedSize) },
                    ),
            )
        }
    }
}

@Composable
private fun Tab(
    icon: @Composable () -> Unit,
    title: @Composable () -> Unit,
    isInline: Boolean,
    modifier: Modifier = Modifier,
    isStandalone: Boolean = false
) {
    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        icon()
        if (!isStandalone && !isInline) {
            title()
        }
    }
}

internal fun computeEarlyTabLabelFadeOut(collapseFraction: Float): Float =
    (1f - collapseFraction / 0.35f).coerceIn(0f, 1f)

private class FloatingTabBarScopeImpl : FloatingTabBarScope {
    val tabs = mutableStateListOf<FloatingTabBarTab>()
    var standaloneTab: FloatingTabBarTab? by mutableStateOf(null)
        private set
    private var inlineTab: FloatingTabBarTab? = null

    fun getInlineTab(selectedTabKey: Any?): FloatingTabBarTab? {
        return if (selectedTabKey != standaloneTab?.key) {
            val selectedTab = tabs.find { it.key == selectedTabKey }
            if (selectedTab != null) {
                inlineTab = selectedTab
                selectedTab
            } else {
                inlineTab ?: tabs.firstOrNull()
            }
        } else {
            inlineTab ?: tabs.firstOrNull()
        }
    }

    override fun tab(
        key: Any,
        title: @Composable () -> Unit,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)?
    ) {
        tabs.add(
            FloatingTabBarTab(
                key = key,
                title = title,
                icon = icon,
                onClick = onClick,
                indication = indication
            )
        )
    }
    
    override fun standaloneTab(
        key: Any,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)?,
        title: @Composable () -> Unit,
    ) {
        standaloneTab = FloatingTabBarTab(
            key = key,
            title = title,
            icon = icon,
            onClick = onClick,
            indication = indication
        )
    }
}

private data class FloatingTabBarTab(
    val key: Any,
    val title: @Composable () -> Unit,
    val icon: @Composable () -> Unit,
    val onClick: () -> Unit,
    val indication: (@Composable () -> Indication)?
)

/**
 * Represents the colors used in [FloatingTabBar].
 */
@Immutable
data class FloatingTabBarColors(
    val backgroundColor: Color,
    val accessoryBackgroundColor: Color,
    val indicatorColor: Color,
)

/**
 * Represents the shapes used in [FloatingTabBar].
 */
@Immutable
data class FloatingTabBarShapes(
    val tabBarShape: Shape,
    val tabShape: Shape,
    val standaloneTabShape: Shape,
    val accessoryShape: Shape,
)

/**
 * Represents the elevations used in [FloatingTabBar].
 */
@Immutable
data class FloatingTabBarElevations(
    val inlineElevation: Dp,
    val expandedElevation: Dp,
)

/**
 * Represents the sizes and spacing used in [FloatingTabBar].
 */
@Immutable
data class FloatingTabBarSizes(
    val tabBarContentPadding: PaddingValues,
    val tabInlineContentPadding: PaddingValues,
    val tabExpandedContentPadding: PaddingValues,
    val componentSpacing: Dp,
    val tabSpacing: Dp,
    val inlineComponentSpacing: Dp = componentSpacing,
    val inlineBarPadding: PaddingValues = PaddingValues(),
)

/**
 * Contains the default values used by [FloatingTabBar].
 */
object FloatingTabBarDefaults {
    /**
     * Creates a [FloatingTabBarColors] that represents the default colors used in a [FloatingTabBar].
     *
     * @param backgroundColor the color used for the tab bar background
     * @param accessoryBackgroundColor the color used for the accessory background
     * @param indicatorColor the color used behind the selected tab in expanded state
     */
    @Composable
    fun colors(
        backgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
        accessoryBackgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
        indicatorColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
    ): FloatingTabBarColors = FloatingTabBarColors(
        backgroundColor = backgroundColor,
        accessoryBackgroundColor = accessoryBackgroundColor,
        indicatorColor = indicatorColor,
    )

    /**
     * Creates a [FloatingTabBarShapes] that represents the default shapes used in a [FloatingTabBar].
     *
     * @param tabBarShape the shape used to clip the tab bar
     * @param tabShape the shape used to clip individual tabs. Can be useful for example to control the click ripple effect shape
     * @param standaloneTabShape the shape used to clip the standalone tab
     * @param accessoryShape the shape used to clip the accessory container
     */
    @Composable
    fun shapes(
        tabBarShape: Shape = RoundedCornerShape(100),
        tabShape: Shape = RoundedCornerShape(100),
        standaloneTabShape: Shape = CircleShape,
        accessoryShape: Shape = RoundedCornerShape(100),
    ): FloatingTabBarShapes = FloatingTabBarShapes(
        tabBarShape = tabBarShape,
        tabShape = tabShape,
        standaloneTabShape = standaloneTabShape,
        accessoryShape = accessoryShape,
    )

    /**
     * Creates a [FloatingTabBarSizes] that represents the default sizes used in a [FloatingTabBar].
     *
     * @param tabBarContentPadding the padding applied to the tab bar content. This also applies to the standalone tab content.
     * @param tabInlineContentPadding the padding applied to tabs in inline state
     * @param tabExpandedContentPadding the padding applied to tabs in expanded state
     * @param componentSpacing the spacing between components
     * @param tabSpacing the spacing between tabs in expanded state
     * @param inlineComponentSpacing the spacing between components in inline state
     * @param inlineBarPadding padding around the whole bar in inline state, inside the bar's own
     */
    @Composable
    fun sizes(
        tabBarContentPadding: PaddingValues = PaddingValues(vertical = 4.dp, horizontal = 4.dp),
        tabInlineContentPadding: PaddingValues = PaddingValues(10.dp),
        tabExpandedContentPadding: PaddingValues = PaddingValues(vertical = 6.dp, horizontal = 20.dp),
        componentSpacing: Dp = 8.dp,
        tabSpacing: Dp = 0.dp,
        inlineComponentSpacing: Dp = componentSpacing,
        inlineBarPadding: PaddingValues = PaddingValues(),
    ): FloatingTabBarSizes = FloatingTabBarSizes(
        tabBarContentPadding = tabBarContentPadding,
        tabInlineContentPadding = tabInlineContentPadding,
        tabExpandedContentPadding = tabExpandedContentPadding,
        componentSpacing = componentSpacing,
        tabSpacing = tabSpacing,
        inlineComponentSpacing = inlineComponentSpacing,
        inlineBarPadding = inlineBarPadding,
    )

    /**
     * Creates a [FloatingTabBarElevations] that represents the default elevations used in a [FloatingTabBar].
     *
     * @param inlineElevation the elevation used for tabs in inline state
     * @param expandedElevation the elevation used for tabs in expanded state
     */
    @Composable
    fun elevations(
        inlineElevation: Dp = 6.dp,
        expandedElevation: Dp = 12.dp,
    ): FloatingTabBarElevations = FloatingTabBarElevations(
        inlineElevation = inlineElevation,
        expandedElevation = expandedElevation,
    )
}

/** The furthest, in tab steps, a held pill stretches past the first or last tab. */
internal const val PILL_EDGE_OVERSHOOT = 0.12f

/**
 * Where a held selection pill stands, in tab steps, after the finger has
 * travelled [dragPx] (in tab order) from the tab at [selectedIndex].
 *
 * Between the first and last tab the pill follows the finger one to one. Past
 * either end it stretches with growing resistance and never more than
 * [PILL_EDGE_OVERSHOOT], so it can't be dragged off the bar however far the
 * finger goes.
 */
internal fun tabPillDragPosition(
    selectedIndex: Int,
    dragPx: Float,
    stepPx: Float,
    lastIndex: Int,
): Float {
    if (stepPx <= 0f || lastIndex < 0) return selectedIndex.toFloat()
    val raw = selectedIndex + dragPx / stepPx
    val end = lastIndex.toFloat()
    return when {
        raw > end -> end + edgeOvershoot(raw - end)
        raw < 0f -> -edgeOvershoot(-raw)
        else -> raw
    }
}

/** Eases [past] tab steps beyond an end into at most [PILL_EDGE_OVERSHOOT]. */
private fun edgeOvershoot(past: Float): Float =
    PILL_EDGE_OVERSHOOT * past / (past + PILL_EDGE_OVERSHOOT)
