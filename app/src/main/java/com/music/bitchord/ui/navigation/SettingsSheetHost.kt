package com.music.bitchord.ui.navigation

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.components.BlockingOverlayRegistry
import com.music.bitchord.ui.components.LocalBlockingOverlayRegistry
import com.music.bitchord.ui.components.LocalEffectiveDialogHazeState
import com.music.bitchord.ui.components.LocalPageHazeState
import com.music.bitchord.ui.components.MORNYE_GLASS_SCALE
import com.music.bitchord.ui.components.OverlayUnderlayController
import com.music.bitchord.ui.components.mornyeGlassPress
import com.music.bitchord.ui.components.optimizedHazeEffect
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.PROGRESS_VISIBILITY_THRESHOLD
import com.music.bitchord.ui.motion.STEADY_WAIT_SETTINGS_MS
import com.music.bitchord.ui.motion.awaitSteadyTransitionStart
import com.music.bitchord.ui.motion.rememberMotionPace
import com.music.bitchord.ui.motion.rememberReduceMotion
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal enum class SettingsSheetBackAction {
    IGNORE_BLOCKING,
    CONSUME_ANIMATING_OUT,
    POP_SUBPAGE,
    DISMISS_SHEET,
}

internal fun resolveSettingsSheetBackAction(
    entryCount: Int,
    hasBlockingOverlay: Boolean,
): SettingsSheetBackAction = when {
    hasBlockingOverlay -> SettingsSheetBackAction.IGNORE_BLOCKING
    entryCount > 1 -> SettingsSheetBackAction.POP_SUBPAGE
    entryCount == 1 -> SettingsSheetBackAction.DISMISS_SHEET
    else -> SettingsSheetBackAction.CONSUME_ANIMATING_OUT
}

internal const val SETTINGS_SHEET_TOP_GAP_DP = 10f
internal const val SETTINGS_SHEET_CORNER_DP = 38f
internal const val SETTINGS_SHEET_PREDICTIVE_DROP_FRACTION = 0.25f
internal const val SETTINGS_SHEET_DISMISS_DRAG_FRACTION = 0.25f
internal const val SETTINGS_SHEET_DISMISS_FLING_DP_PER_SEC = 800f

private val SettingsSheetHeaderHeight = 64.dp

internal fun computeSettingsSheetEffectiveOpen(
    openProgress: Float,
    dragOffsetPx: Float,
    sheetHeightPx: Float,
    predictiveBackProgress: Float,
): Float {
    val base = openProgress.coerceIn(0f, 1.15f)
    val dragFraction = if (sheetHeightPx > 1f) (dragOffsetPx / sheetHeightPx).coerceIn(0f, 1f) else 0f
    val predictiveDrop = (predictiveBackProgress.coerceIn(0f, 1f) * SETTINGS_SHEET_PREDICTIVE_DROP_FRACTION)
    return (base * (1f - dragFraction) * (1f - predictiveDrop)).coerceIn(0f, 1f)
}

internal fun computeDismissInitialVelocity(
    flingVelocityY: Float,
    sheetHeightPx: Float,
): Float {
    if (flingVelocityY <= 0f || sheetHeightPx <= 1f) return 0f
    return -(flingVelocityY / sheetHeightPx)
}

/**
 * Full-height stacked modal sheet hosting Settings and all settings/utility subpages with:
 * - `SteadyStart` (`<= 200ms`) warmup & `slowSpring` open
 * - `standardSpring` subpage transitions & root Predictive Back (`1.0 -> 0.75`)
 * - Nested scroll & header swipe-down dismissal carrying release velocity seamlessly
 * - Dedicated [HazeState] so alerts/dialogs inside Settings blur the sheet card itself
 * - [OverlayUnderlayController] integration to scale down and dim the underlying app cleanly
 */
@Composable
fun SettingsSheetHost(
    settingsNavigator: AppNavigator,
    underlayController: OverlayUnderlayController,
    blockingRegistry: BlockingOverlayRegistry,
    onSettingsHazeStateChanged: (HazeState?) -> Unit,
    onPresentedChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    routeContent: @Composable (entry: RouteEntry, contentPadding: PaddingValues, hazeState: HazeState, isInteractive: Boolean) -> Unit,
) {
    val entries = settingsNavigator.entries
    val hasRoutes = entries.isNotEmpty()
    val pace = rememberMotionPace()
    val reduceMotion = rememberReduceMotion()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var retainedEntries by remember { mutableStateOf(entries.toList()) }
    if (hasRoutes) {
        retainedEntries = entries.toList()
    }

    val openProgress = remember { Animatable(0f) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var dragReturn by remember { mutableStateOf<Job?>(null) }
    var predictiveProgress by remember { mutableFloatStateOf(0f) }
    var predictiveReturn by remember { mutableStateOf<Job?>(null) }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    var pendingDismissVelocity by remember { mutableFloatStateOf(0f) }
    var isAnimatingOut by remember { mutableStateOf(false) }

    val settingsHazeState = remember { HazeState() }
    val underlayToken = remember { Any() }
    val sheetPageStates = rememberSaveableStateHolder()
    val seenSheetKeys = remember { mutableSetOf<String>() }

    fun readEffectiveOpen(): Float = computeSettingsSheetEffectiveOpen(
        openProgress = openProgress.value,
        dragOffsetPx = dragOffsetPx,
        sheetHeightPx = sheetHeightPx,
        predictiveBackProgress = predictiveProgress,
    )

    val aboveClosedThreshold by remember { derivedStateOf { openProgress.value > 0.001f } }
    val isVisibleInTree = hasRoutes || isAnimatingOut || aboveClosedThreshold

    LaunchedEffect(entries, isVisibleInTree) {
        val activeKeys = entries.mapTo(HashSet()) { "sheet:${it.id}" }
        seenSheetKeys.addAll(activeKeys)
        if (!isVisibleInTree) {
            seenSheetKeys.forEach { sheetPageStates.removeState(it) }
            seenSheetKeys.clear()
        } else {
            val stale = seenSheetKeys.filter { it !in activeKeys }
            stale.forEach { key ->
                sheetPageStates.removeState(key)
                seenSheetKeys.remove(key)
            }
        }
    }

    LaunchedEffect(isVisibleInTree, settingsHazeState) {
        onPresentedChanged(isVisibleInTree)
        onSettingsHazeStateChanged(if (isVisibleInTree) settingsHazeState else null)
    }

    DisposableEffect(underlayController) {
        underlayController.registerDepthProvider(underlayToken) { readEffectiveOpen() }
        onDispose {
            underlayController.unregisterDepthProvider(underlayToken)
            onPresentedChanged(false)
            onSettingsHazeStateChanged(null)
        }
    }

    LaunchedEffect(hasRoutes) {
        dragReturn?.cancel()
        predictiveReturn?.cancel()
        if (hasRoutes) {
            isAnimatingOut = false
            predictiveProgress = 0f
            dragOffsetPx = 0f
            if (openProgress.value <= 0.01f) {
                awaitSteadyTransitionStart(
                    maxWaitMs = STEADY_WAIT_SETTINGS_MS,
                    reduceMotion = reduceMotion,
                )
            }
            openProgress.animateTo(
                targetValue = 1f,
                animationSpec = MornyeMotion.slowSpring(
                    pace = pace,
                    reduceMotion = reduceMotion,
                    visibilityThreshold = PROGRESS_VISIBILITY_THRESHOLD,
                ),
            )
        } else {
            if (openProgress.value > 0.001f || dragOffsetPx > 0.5f || predictiveProgress > 0.001f) {
                isAnimatingOut = true
                val liveStart = readEffectiveOpen()
                dragOffsetPx = 0f
                predictiveProgress = 0f
                openProgress.snapTo(liveStart)
                val velocity = pendingDismissVelocity
                pendingDismissVelocity = 0f
                try {
                    openProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = MornyeMotion.standardSpring(
                            pace = pace,
                            reduceMotion = reduceMotion,
                            visibilityThreshold = PROGRESS_VISIBILITY_THRESHOLD,
                        ),
                        initialVelocity = MornyeMotion.STANDARD.settleVelocity(-liveStart, velocity, pace),
                    )
                } finally {
                    isAnimatingOut = false
                }
            }
            retainedEntries = emptyList()
        }
    }

    if (!isVisibleInTree || retainedEntries.isEmpty()) return

    val statusTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topGapDp = statusTopDp + SETTINGS_SHEET_TOP_GAP_DP.dp
    val topGapPx = with(density) { topGapDp.toPx() }
    val dismissVelocityThresholdPx = with(density) { SETTINGS_SHEET_DISMISS_FLING_DP_PER_SEC.dp.toPx() }

    val latestBlocking by rememberUpdatedState(blockingRegistry.hasBlockingOverlay)
    val latestHasRoutes by rememberUpdatedState(hasRoutes)
    val latestPace by rememberUpdatedState(pace)
    val latestReduceMotion by rememberUpdatedState(reduceMotion)
    val latestSheetHeight by rememberUpdatedState(sheetHeightPx)
    // A new pull takes ownership immediately, even between two compositions.
    val settleOrDismissDrag: (Float) -> Unit = { flingVelocityY ->
        val h = latestSheetHeight.coerceAtLeast(1f)
        val shouldDismiss = dragOffsetPx >= h * SETTINGS_SHEET_DISMISS_DRAG_FRACTION ||
            flingVelocityY >= dismissVelocityThresholdPx
        dragReturn?.cancel()
        if (shouldDismiss && !latestBlocking && latestHasRoutes) {
            pendingDismissVelocity = computeDismissInitialVelocity(flingVelocityY, h)
            settingsNavigator.clear()
        } else if (dragOffsetPx > 0f) {
            dragReturn = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                val anim = Animatable(dragOffsetPx)
                anim.animateTo(
                    targetValue = 0f,
                    animationSpec = MornyeMotion.landingSpring(
                        pace = latestPace,
                        reduceMotion = latestReduceMotion,
                    ),
                ) {
                    dragOffsetPx = value
                }
            }
        }
    }

    // Keep a sheet-level PredictiveBackHandler registered and enabled continuously whenever Settings
    // is visible in the tree (open OR animating out, unless a child dialog/alert overlay is blocking).
    // Binding to isVisibleInTree avoids a 1-frame 0-callback gap between clear() and isAnimatingOut.
    PredictiveBackHandler(
        enabled = isVisibleInTree && !blockingRegistry.hasBlockingOverlay,
    ) { events ->
        predictiveReturn?.cancel()
        val preview = AppSettings.predictiveBack.value && !latestReduceMotion
        val start = predictiveProgress
        var handled = false
        try {
            events.collect { event ->
                val atRoot = settingsNavigator.entries.size <= 1 && retainedEntries.size <= 1
                predictiveProgress = if (preview && atRoot && latestHasRoutes) {
                    start + (1f - start) * event.progress.coerceIn(0f, 1f)
                } else {
                    0f
                }
            }
            handled = true
            when (resolveSettingsSheetBackAction(settingsNavigator.entries.size, latestBlocking)) {
                SettingsSheetBackAction.POP_SUBPAGE -> {
                    predictiveProgress = 0f
                    settingsNavigator.pop()
                }
                SettingsSheetBackAction.DISMISS_SHEET -> {
                    settingsNavigator.clear()
                }
                SettingsSheetBackAction.IGNORE_BLOCKING,
                SettingsSheetBackAction.CONSUME_ANIMATING_OUT -> {
                    predictiveProgress = 0f
                }
            }
        } catch (ce: CancellationException) {
            if (!handled && predictiveProgress > 0f) {
                // The cancelled gesture can no longer run a suspending animation.
                predictiveReturn = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    Animatable(predictiveProgress).animateTo(
                        targetValue = 0f,
                        animationSpec = MornyeMotion.fastSpring(
                            pace = latestPace,
                            reduceMotion = latestReduceMotion,
                            visibilityThreshold = PROGRESS_VISIBILITY_THRESHOLD,
                        ),
                    ) {
                        predictiveProgress = value
                    }
                }
            }
            throw ce
        }
    }

    val sheetNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (latestBlocking || latestReduceMotion || !latestHasRoutes) return Offset.Zero
                if (available.y < 0f && dragOffsetPx > 0f && source == NestedScrollSource.UserInput) {
                    dragReturn?.cancel()
                    val consumedY = available.y.coerceAtLeast(-dragOffsetPx)
                    dragOffsetPx = (dragOffsetPx + consumedY).coerceAtLeast(0f)
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (latestBlocking || latestReduceMotion || !latestHasRoutes) return Offset.Zero
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    dragReturn?.cancel()
                    val maxDrag = latestSheetHeight.coerceAtLeast(1f)
                    dragOffsetPx = (dragOffsetPx + available.y).coerceIn(0f, maxDrag)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetPx > 0f) {
                    settleOrDismissDrag(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val activeEntry = retainedEntries.last()
    val navHostState = rememberCupertinoSlideNavHostState(activeEntry)
    val sheetShape = RoundedCornerShape(
        topStart = SETTINGS_SHEET_CORNER_DP.dp,
        topEnd = SETTINGS_SHEET_CORNER_DP.dp,
    )
    val surface = MaterialTheme.colorScheme.background
    val dark = surface.luminance() < 0.5f
    val rimColor = if (dark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.45f)

    Box(modifier = modifier.fillMaxSize()) {
        // Clickable top gap scrim to dismiss the sheet cleanly.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(topGapDp)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    enabled = hasRoutes && !blockingRegistry.hasBlockingOverlay,
                ) {
                    settingsNavigator.clear()
                },
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topGapDp)
                .onSizeChanged { sheetHeightPx = it.height.toFloat() }
                .graphicsLayer {
                    val h = (size.height.takeIf { it > 1f } ?: 2000f)
                    val closedTravel = h + topGapPx
                    val baseY = (1f - openProgress.value) * closedTravel
                    val predictiveY = h * SETTINGS_SHEET_PREDICTIVE_DROP_FRACTION * predictiveProgress
                    translationY = (baseY + dragOffsetPx + predictiveY).coerceAtLeast(0f)
                }
                .clip(sheetShape)
                .background(surface)
                .border(0.5.dp, rimColor, sheetShape)
                .nestedScroll(sheetNestedScroll),
        ) {
            CompositionLocalProvider(
                LocalPageHazeState provides settingsHazeState,
                LocalEffectiveDialogHazeState provides settingsHazeState,
                LocalBlockingOverlayRegistry provides blockingRegistry,
                com.music.bitchord.ui.screens.settings.LocalInSettingsSheet provides true,
            ) {
                val sheetContentPadding = PaddingValues(
                    top = SettingsSheetHeaderHeight + 4.dp,
                    bottom = navBottomDp + 24.dp,
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(settingsHazeState),
                ) {
                    val sheetLiveKeys = retainedEntries.mapTo(HashSet()) { "sheet:${it.id}" }
                    seenSheetKeys.addAll(sheetLiveKeys)
                    CupertinoSlideNavHost(
                        current = activeEntry,
                        keyOf = { "sheet:${it.id}" },
                        depthOf = { entry ->
                            retainedEntries.indexOfFirst { it.id == entry.id }.let { idx ->
                                if (idx >= 0) idx + 1 else retainedEntries.size + 1
                            }
                        },
                        isTabOf = { false },
                        previousFor = { entry ->
                            val idx = retainedEntries.indexOfFirst { it.id == entry.id }
                            if (idx > 0) retainedEntries[idx - 1] else null
                        },
                        canPop = hasRoutes && retainedEntries.size > 1,
                        onCommitPop = { settingsNavigator.pop() },
                        pageBackgroundColor = surface,
                        state = navHostState,
                        disableGestures = blockingRegistry.hasBlockingOverlay || !hasRoutes,
                        useSaveableHolder = sheetPageStates,
                        liveKeys = sheetLiveKeys,
                    ) { entry, isInteractive ->
                        routeContent(
                            entry,
                            sheetContentPadding,
                            settingsHazeState,
                            isInteractive && !blockingRegistry.hasBlockingOverlay && hasRoutes,
                        )
                    }
                }

                // Floating header: subpages render Mornye's circular glass < pill on left and Close
                // pill on right; root renders only the Close pill so SettingsPageTitle owns the heading.
                val visualDepth = retainedEntries.indexOfFirst { it.id == navHostState.visualDestination.id }
                    .coerceAtLeast(0)
                SettingsSheetHeader(
                    canNavigateBack = visualDepth > 0,
                    onBack = {
                        if (!blockingRegistry.hasBlockingOverlay) {
                            settingsNavigator.pop()
                        }
                    },
                    onDismiss = {
                        if (!blockingRegistry.hasBlockingOverlay) {
                            settingsNavigator.clear()
                        }
                    },
                    onHeaderDragDelta = { delta ->
                        if (!latestBlocking && !latestReduceMotion && latestHasRoutes) {
                            dragReturn?.cancel()
                            val maxDrag = latestSheetHeight.coerceAtLeast(1f)
                            dragOffsetPx = (dragOffsetPx + delta).coerceIn(0f, maxDrag)
                        }
                    },
                    onHeaderDragEnd = settleOrDismissDrag,
                    backgroundColor = surface,
                    hazeState = settingsHazeState,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }
}

@Composable
private fun SettingsSheetHeader(
    canNavigateBack: Boolean,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
    onHeaderDragDelta: (Float) -> Unit,
    onHeaderDragEnd: (Float) -> Unit,
    backgroundColor: Color,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val pace = rememberMotionPace()
    val reduceMotion = rememberReduceMotion()
    val fadeSpec = MornyeMotion.effectsFastSpring<Float>(pace = pace, reduceMotion = reduceMotion)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to backgroundColor,
                    0.78f to backgroundColor.copy(alpha = 0.94f),
                    1f to Color.Transparent,
                ),
            )
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta -> onHeaderDragDelta(delta) },
                onDragStopped = { velocity -> onHeaderDragEnd(velocity) },
            )
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f)),
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(
                visible = canNavigateBack,
                enter = fadeIn(fadeSpec) + scaleIn(initialScale = 0.85f, animationSpec = fadeSpec),
                exit = fadeOut(fadeSpec) + scaleOut(targetScale = 0.85f, animationSpec = fadeSpec),
            ) {
                SettingsSheetCirclePill(
                    onClick = onBack,
                    hazeState = hazeState,
                ) {
                    Icon(
                        imageVector = SfIcons.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            SettingsSheetCirclePill(
                onClick = onDismiss,
                hazeState = hazeState,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
private fun SettingsSheetCirclePill(
    onClick: () -> Unit,
    hazeState: HazeState,
    content: @Composable () -> Unit,
) {
    val onBackground = MaterialTheme.colorScheme.onBackground
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val pillFill = onBackground.copy(alpha = if (dark) 0.11f else 0.08f)
    val rimColor = if (dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
    Box(
        modifier = Modifier
            .size(44.dp)
            .mornyeGlassPress(pressedScale = MORNYE_GLASS_SCALE)
            .clip(CircleShape)
            .then(
                if (!reduceDynamicBlur) {
                    Modifier.optimizedHazeEffect(
                        state = hazeState,
                        style = HazeMaterials.regular(MaterialTheme.colorScheme.surface),
                    )
                } else {
                    Modifier
                },
            )
            .background(pillFill)
            .border(0.5.dp, rimColor, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
