package com.music.bitchord.ui.navigation

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.music.bitchord.ui.utils.RestingSheetSettle
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.DialogWindowProvider
import com.music.bitchord.SNAPSHOT_RELEASE_DELAY_MS
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.DacVolumeKeys
import com.music.bitchord.ui.components.IosMenuPopover
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.SnapshotBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.snapshotBackdropSource
import com.music.bitchord.ui.player.LocalPlayerDock
import com.music.bitchord.ui.player.PlayerDock
import com.music.bitchord.ui.player.PlayerSheetMotion
import com.music.bitchord.ui.utils.guardSheetFromContentTouches
import kotlinx.coroutines.delay

/**
 * The full-screen Now Playing take-over: M3's [ModalBottomSheet] as the window,
 * but with every open and close carried out by [motion] — a drag released low,
 * a back press, a tap on the scrim — so the artwork can fly between the sheet
 * and the mini player along [dock]. With [reduceMotion] it is M3's own sheet:
 * its slide, its scrim, its back handling.
 *
 * State the app holds and only the sheet reads — the player's ⋯ menu, whether
 * the canvas is live — comes in as lambdas, so it is read in the sheet's own
 * scope and a change to it never recomposes the app around it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheetHost(
    song: Song,
    motion: PlayerSheetMotion,
    dock: PlayerDock,
    /** The dock the player's content may fly along; null under reduced motion. */
    activeDock: PlayerDock?,
    reduceMotion: Boolean,
    reduceDynamicBlur: Boolean,
    playerBackdrop: SnapshotBackdrop,
    livePlayerBackdrop: LayerBackdrop,
    /** Whether an animated canvas is playing, which the ⋯ menu then samples live. */
    liveCanvas: () -> Boolean,
    onDismissRequest: () -> Unit,
    /** The track the player's own ⋯ menu is open on, or null. */
    menuItem: () -> Song?,
    menuAnchor: () -> Rect?,
    onMenuDismiss: () -> Unit,
    menuBody: @Composable (Song) -> Unit,
    player: @Composable () -> Unit,
) {
    // What rememberModalBottomSheetState builds, but able to start open,
    // and with every hide routed through [motion] — a drag released low,
    // a back press, a tap on the scrim. Refused here and carried out there,
    // on a curve slow enough to watch the artwork fly home on, rather than
    // on the sheet's own.
    val sheetDensity = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(motion.holding) {
        if (motion.holding) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }
    // A scroll ending inside the player has the sheet settle onto the anchor
    // it is already on, deaf to taps while it does: called off here, by
    // cancelling the coroutine that asked. See [RestingSheetSettle].
    val restingSettle = remember { RestingSheetSettle() }
    val sheetAsked = remember { arrayOfNulls<SheetState>(1) }
    val confirmSheetValue: (SheetValue) -> Boolean = { value ->
        if (value == SheetValue.Expanded) {
            val sheet = sheetAsked[0]
            val atRest = sheet != null &&
                sheet.currentValue == SheetValue.Expanded &&
                sheet.targetValue == SheetValue.Expanded &&
                runCatching { abs(sheet.requireOffset()) <= 0.5f }.getOrDefault(false)
            if (restingSettle.nothingToSettle(atRest)) {
                throw CancellationException("The sheet is where it would settle")
            }
        }
        // Read when asked, not when the sheet was made: the setting
        // can change while the player is up.
        if (value == SheetValue.Hidden && !reduceMotion) {
            motion.close()
            false
        } else {
            true
        }
    }
    val sheetState = rememberSaveable(
        saver = SheetState.Saver(
            skipPartiallyExpanded = true,
            confirmValueChange = confirmSheetValue,
            density = sheetDensity,
            skipHiddenState = false,
        ),
    ) {
        SheetState(
            skipPartiallyExpanded = true,
            density = sheetDensity,
            // Already open when the app is the one raising it: its
            // content is held down, and slid up, by the motion.
            initialValue = if (motion.holding) SheetValue.Expanded else SheetValue.Hidden,
            confirmValueChange = confirmSheetValue,
        )
    }
    sheetAsked[0] = sheetState
    DisposableEffect(sheetState) {
        motion.sheet = sheetState
        dock.sheetOffset = motion::position
        onDispose {
            dock.sheetOffset = null
            motion.onSheetGone()
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        // None of M3's: it follows the sheet's own animation, which is
        // no longer what moves the player. The player draws its own,
        // off where the player actually is — see the content below.
        scrimColor = if (reduceMotion) BottomSheetDefaults.ScrimColor else Color.Transparent,
        // The player fills the screen and paints its own background to
        // the very top, so the sheet's default 28.dp top corners would
        // only cut two notches out of the artwork behind the status bar.
        // Square, and not clipped along its top — see [PlayerSheetShape].
        shape = PlayerSheetShape,
        containerColor = Color.Transparent,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        // M3 caps a bottom sheet at [BottomSheetDefaults.SheetMaxWidth]
        // (640.dp) and centres it once the window is wider than that —
        // built for a sheet that's meant to look like a sheet next to
        // visible content either side. This one is the whole player;
        // capped at 640dp on a tablet it renders as a narrow card with
        // the page it's supposed to be covering visible down both
        // sides. Unspecified opts out of the cap entirely, so the
        // sheet always spans the full window this app draws it for.
        sheetMaxWidth = Dp.Unspecified,
        // Back is the app's to carry out, like every other close — see
        // the handler below. Left to M3, a back press is the one close
        // that never asks `confirmValueChange`: the sheet hides itself
        // straight away on its own curve, then the window leaves on its
        // exit animation with the artwork still drawn in it.
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = reduceMotion),
    ) {
        // With M3's own back off, the dialog's dispatcher ends here.
        // Composed ahead of the player, so the player's own handlers —
        // the lyrics and the queue putting themselves away first — are
        // newer and are asked before this one.
        PredictiveBackHandler(enabled = !reduceMotion) { events ->
            val menuWasOpen = menuItem() != null
            val preview = AppSettings.predictiveBack.value && !menuWasOpen
            val start = motion.backProgress
            try {
                if (preview) {
                    events.collectBackPreview(ready = { motion.readyForBackPreview }) { event ->
                        motion.previewBack(lerp(start, 1f, event.progress))
                    }
                } else {
                    // Menus and non-animated Back only act on commit.
                    events.collect { }
                }
            } catch (cancelled: CancellationException) {
                motion.cancelBackPreview()
                throw cancelled
            }
            // Button Back completes with no progress and takes the ordinary close path.
            if (menuWasOpen || menuItem() != null) {
                motion.cancelBackPreview()
                onMenuDismiss()
            } else {
                motion.close()
            }
        }
        // Keeps a sheet still "settling" after a lyrics or queue
        // scroll from taking the next touch meant for that list.
        // See [PlayerSheetMotion.attachWindow].
        val sheetWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        // The player's window holds focus while it is up, so the volume
        // keys reach it rather than the activity.
        DacVolumeKeys()
        DisposableEffect(sheetWindow, reduceMotion) {
            if (!reduceMotion) motion.attachWindow(sheetWindow)
            onDispose { }
        }
        var openScreenOrigin by remember { mutableStateOf<Offset?>(null) }
        var hostSize by remember { mutableStateOf(Size.Zero) }
        // The folded and full-width mini-players can trade places while the sheet is up.
        // Resolve the return target once at dismissal and keep the opening rect as a
        // fallback if the new pill hasn't been placed yet.
        val openingPill = remember(activeDock, hostSize) { activeDock?.miniSurfaceOnScreen() }
        val returning by remember(motion) {
            derivedStateOf {
                motion.closing || motion.backProgress > 0f ||
                    (!motion.holding && motion.rawSheetOffset() > 0.5f)
            }
        }
        val pillScreen = remember(activeDock, hostSize, returning) {
            activeDock?.miniSurfaceOnScreen() ?: openingPill
        }
        val pillCornerPx = with(sheetDensity) { (activeDock?.miniSurfaceCorner() ?: 28.dp).toPx() }
        val surfaceDragCornerPx = with(sheetDensity) { 32.dp.toPx() }
        val backCornerPx = with(sheetDensity) { 28.dp.toPx() }
        val hasPillTarget = !reduceMotion && pillScreen != null
        SideEffect { dock.surfaceMorphActive = hasPillTarget }
        DisposableEffect(dock) {
            onDispose { dock.surfaceMorphActive = false }
        }
        val surfaceBaseColor = MaterialTheme.colorScheme.surfaceContainerHigh

        Box(
            Modifier
                .onGloballyPositioned { coords ->
                    val rawY = motion.rawSheetOffset()
                    openScreenOrigin = coords.localToScreen(Offset.Zero) - Offset(0f, rawY)
                    hostSize = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
                    motion.laidOut = true
                }
                .onSizeChanged {
                    dock.sheetTravel = it.height.toFloat()
                    hostSize = Size(it.width.toFloat(), it.height.toFloat())
                    motion.laidOut = true
                },
        ) {
            Box(
                Modifier
                    // When surface-morphing, cancel M3's own vertical sheet offset both
                    // during programmatic holds AND during active downward drags so the player
                    // warps continuously back toward the mini-player pill instead of sliding off-screen.
                    .offset {
                        val y = if (hasPillTarget) {
                            val rawY = motion.rawSheetOffset()
                            motion.sampleExternalOffset(rawY)
                            -rawY.roundToIntCompat()
                        } else {
                            motion.contentOffsetPx()
                        }
                        // Move both the sheet and its sibling artwork canvas once.
                        val drop = if (motion.backProgress > 0f) {
                            playerBackDropPx(motion.backProgress, dock.sheetTravel, dock.openFraction())
                        } else 0f
                        IntOffset(0, y + drop.roundToIntCompat())
                    }
                    // The dim behind the player, from the window's top to
                    // its bottom whatever the player's offset, and as deep
                    // as the player is open.
                    .drawBehind {
                        val open = dock.openFraction()
                        val back = motion.backProgress
                        if (!reduceMotion && open > 0f && (back > 0f || open < 1f || !(hasPillTarget || dock.attached))) {
                            val top = if (hasPillTarget) 0f else (motion.position().takeUnless { it.isNaN() } ?: 0f)
                            val drop = playerBackDropPx(back, dock.sheetTravel, open).roundToIntCompat()
                            drawRect(
                                color = Color.Black.copy(alpha = PLAYER_SCRIM_ALPHA * playerBackScrim(open, back)),
                                topLeft = Offset(0f, -top.toInt().toFloat() - drop),
                                size = Size(size.width, size.height),
                            )
                        }
                    }
                    .guardSheetFromContentTouches(sheetState)
                    .nestedScroll(restingSettle.connection),
            ) {
                // The still the ⋯ menu below blurs under its panel — taken
                // by the tap that opens it (see onOpenMenu), not the player
                // live, which re-rendered all of it under the panel on every
                // frame anything in it moved (see [SnapshotBackdrop]). Let
                // go once the menu has played its way out. Drawn in this
                // sheet's own window, as the menu has to be to sit above
                // the player. Not under "reduce dynamic blur": the panel
                // is opaque then.
                val menuOpenOn = menuItem()
                val playerMenuUp = menuOpenOn != null
                LaunchedEffect(playerMenuUp, reduceDynamicBlur) {
                    if (!playerMenuUp || reduceDynamicBlur) {
                        delay((SNAPSHOT_RELEASE_DELAY_MS / motion.pace).toLong())
                        playerBackdrop.release()
                    }
                }
                val live = liveCanvas()
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            val w = size.width.takeIf { it > 0f } ?: hostSize.width
                            val h = size.height.takeIf { it > 0f } ?: hostSize.height
                            val origin = openScreenOrigin
                            val backCorner = playerBackCornerPx(motion.backProgress, backCornerPx)
                            if (!reduceMotion && pillScreen != null && w > 0f && h > 0f && origin != null) {
                                val open = dock.openFraction()
                                val interactiveDrag = !motion.holding && open < 0.999f
                                if (motion.holding || interactiveDrag || backCorner > 0f) {
                                    val pillLocal = pillScreen.translate(-origin)
                                    val pose = computePlayerMorphPose(
                                        openFraction = open,
                                        isClosing = motion.closing,
                                        closingStartTopPx = motion.morphDismissStartTop,
                                        sheetWidthPx = w,
                                        sheetHeightPx = h,
                                        pillRect = pillLocal,
                                        pillCornerPx = pillCornerPx,
                                        isDismissing = motion.closing || interactiveDrag,
                                        expandedCornerPx = backCorner,
                                    )
                                    if (pose.scaleX < 0.999f || pose.unscaledCornerPx > 0.5f || pose.offsetY > 0.5f || pose.surfaceAlpha < 0.999f) {
                                        transformOrigin = TransformOrigin(0f, 0f)
                                        translationX = pose.offsetX
                                        translationY = pose.offsetY
                                        scaleX = pose.scaleX
                                        scaleY = pose.scaleX
                                        shape = MornyePlayerMorphShape(
                                            widthPx = w,
                                            heightPx = pose.unscaledClipHeightPx,
                                            cornerRadiusPx = pose.unscaledCornerPx,
                                        )
                                        clip = true
                                        alpha = if (dock.flyingCoverActive) {
                                            // Let the controls recede behind the travelling cover.
                                            (open / 0.7f).coerceAtMost(1f)
                                        } else pose.surfaceAlpha
                                    }
                                }
                            } else {
                                val dragTop = motion.rawSheetOffset().coerceAtLeast(0f)
                                val dragCorner = maxOf(backCorner, minOf(dragTop, surfaceDragCornerPx))
                                if (dragCorner > 0.5f) {
                                    shape = MornyePlayerMorphShape(
                                        widthPx = w,
                                        heightPx = h,
                                        cornerRadiusPx = dragCorner,
                                    )
                                    clip = true
                                }
                            }
                        }
                        .drawBehind {
                            if (hasPillTarget && dock.openFraction() < 0.99f) {
                                drawRect(surfaceBaseColor)
                            }
                        }
                        .graphicsLayer {
                            if (hasPillTarget) {
                                val open = dock.openFraction()
                                if (open < 0.99f) {
                                    alpha = playerMorphContentAlpha(open)
                                }
                            }
                        }
                        .then(
                            when {
                                reduceDynamicBlur -> Modifier
                                live -> Modifier.layerBackdrop(livePlayerBackdrop)
                                else -> Modifier.snapshotBackdropSource(playerBackdrop)
                            },
                        ),
                ) {
                    CompositionLocalProvider(LocalPlayerDock provides activeDock) {
                        player()
                    }
                }
                if (hasPillTarget) {
                    // A sibling of the clipped sheet, so its scale and fade cannot
                    // crop the artwork or apply the same movement twice.
                    val outline = remember { Path() }
                    Canvas(Modifier.matchParentSize()) {
                        val alpha = dock.coverFlightAlpha
                        if (alpha <= 0f) return@Canvas
                        val painter = dock.coverPainter ?: return@Canvas
                        val thumbnail = dock.miniArtOnScreen() ?: return@Canvas
                        val full = dock.playerArtBounds() ?: return@Canvas
                        val origin = openScreenOrigin ?: return@Canvas
                        val open = dock.openFraction()
                        val bounds = playerCoverBounds(thumbnail, origin, full, open)
                        if (bounds.isEmpty) return@Canvas
                        val radius = lerp(dock.miniArtCorner().toPx(), dock.playerArtCorner.toPx(), open)
                        outline.reset()
                        outline.addRoundRect(RoundRect(bounds, CornerRadius(radius)))
                        val crop = playerCoverCrop(painter.intrinsicSize, bounds)
                        clipPath(outline) {
                            translate(crop.left, crop.top) {
                                with(painter) { draw(crop.size, alpha = alpha) }
                            }
                        }
                    }
                }
                IosMenuPopover(
                    item = menuOpenOn,
                    anchor = menuAnchor(),
                    onDismiss = onMenuDismiss,
                    backdrop = if (live) livePlayerBackdrop else playerBackdrop,
                ) { song ->
                    menuBody(song)
                }
            }
        }
    }
}

internal fun playerCoverBounds(thumbnail: Rect, origin: Offset, full: Rect, open: Float): Rect =
    androidx.compose.ui.geometry.lerp(thumbnail.translate(-origin), full, open.coerceIn(0f, 1f))

/** Match ContentScale.Crop even when a wide video lands in a square thumbnail. */
internal fun playerCoverCrop(image: Size, bounds: Rect): Rect {
    if (image == Size.Unspecified || image.isEmpty()) return bounds
    val scale = maxOf(bounds.width / image.width, bounds.height / image.height)
    val size = image * scale
    return Rect(bounds.center - Offset(size.width / 2f, size.height / 2f), size)
}

private fun Float.roundToIntCompat(): Int = kotlin.math.round(this).toInt()

private data class MornyePlayerMorphShape(
    val widthPx: Float,
    val heightPx: Float,
    val cornerRadiusPx: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = widthPx.coerceAtLeast(1f)
        val h = heightPx.coerceAtLeast(1f)
        val r = cornerRadiusPx.coerceIn(0f, minOf(w, h) / 2f)
        return Outline.Rounded(RoundRect(0f, 0f, w, h, CornerRadius(r)))
    }
}

internal data class PlayerMorphPose(
    val offsetX: Float,
    val offsetY: Float,
    val scaleX: Float,
    val unscaledClipHeightPx: Float,
    val unscaledCornerPx: Float,
    val surfaceAlpha: Float,
)

// Keep the player identifiable down to the last part of the trip. Only crossfade
// its controls when the clip is close to the size of the mini-player.
internal fun playerMorphContentAlpha(open: Float): Float =
    ((open - 0.04f) / 0.20f).coerceIn(0f, 1f)

internal fun computePlayerMorphPose(
    openFraction: Float,
    isClosing: Boolean,
    closingStartTopPx: Float,
    sheetWidthPx: Float,
    sheetHeightPx: Float,
    pillRect: Rect,
    pillCornerPx: Float,
    isDismissing: Boolean = isClosing,
    expandedCornerPx: Float = 0f,
): PlayerMorphPose {
    val open = openFraction.coerceIn(0f, 1f)
    val safeW = sheetWidthPx.coerceAtLeast(1f)
    val safeH = sheetHeightPx.coerceAtLeast(1f)
    val currentRect = Rect(
        left = lerp(pillRect.left, 0f, open),
        top = lerp(pillRect.top, 0f, open),
        right = lerp(pillRect.right, safeW, open),
        bottom = lerp(pillRect.bottom, safeH, open),
    )
    val cornerPx = if (isDismissing && (!isClosing || closingStartTopPx > 0.5f)) {
        maxOf(lerp(pillCornerPx, 0f, open), minOf((1f - open) * safeH, pillCornerPx))
    } else {
        lerp(pillCornerPx, expandedCornerPx, open)
    }
    // Symmetric reverse of opening: keep the full card opaque (1.0) down until open <= 0.22
    // so it warps solidly into the mini-player pill instead of fading into a ghost rectangle mid-screen.
    val surfaceAlpha = if (isDismissing) {
        (open / 0.22f).coerceIn(0f, 1f)
    } else {
        (open / 0.20f).coerceIn(0f, 1f)
    }
    val sx = (currentRect.width / safeW).coerceIn(0.05f, 1.05f)
    val clipH = (currentRect.height / sx).coerceAtLeast(1f)
    val unscaledCorner = (cornerPx / sx).coerceAtLeast(0f)
    return PlayerMorphPose(
        offsetX = currentRect.left,
        offsetY = currentRect.top,
        scaleX = sx,
        unscaledClipHeightPx = clipH,
        unscaledCornerPx = unscaledCorner,
        surfaceAlpha = surfaceAlpha,
    )
}

/** M3's own scrim strength, which the player's dim stands in for. */
private const val PLAYER_SCRIM_ALPHA = 0.32f

/**
 * The player sheet's shape: square, as a plain rectangle would be, but reaching
 * a whole sheet's height above the sheet's top edge.
 *
 * The sheet's Surface clips its content to this shape, and on the way down to
 * the mini player the artwork travels ahead of the sheet carrying it — up
 * above the sheet's top edge, where a plain rectangle cut it off mid-air,
 * leaving only its lower part to arrive in the bar. Nothing else is drawn
 * outside the sheet (its background is transparent and it casts no shadow),
 * so at rest this is the rectangle it replaces.
 */
private object PlayerSheetShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rectangle(Rect(0f, -size.height, size.width, size.height))
}
