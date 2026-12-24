package com.music.bitchord.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize

internal enum class PlayerCoverKind {
    Sleeve, Banner, Video;

    fun flightAlpha(open: Float): Float = when (this) {
        Sleeve -> 1f
        // A banner dissolves as the page itself begins to fade.
        Banner -> ((0.7f - open) / 0.2f).coerceIn(0f, 1f)
        // Transfer the video to its still while their edges still coincide.
        Video -> ((1f - open) / 0.08f).coerceIn(0f, 1f)
    }
}

/**
 * The mini player the expanded player docks into, for a host that has one.
 *
 * Opening and closing the player is one movement on screen: the sheet's
 * artwork travels between its own place and the mini player's cover while the
 * rest of the player fades — see the sleeve in [NowPlayingScreen]. The two are
 * in different windows on a phone (the player is a modal sheet over the page),
 * so nothing here is shared layout; it is the two ends of the movement, each
 * reported by the side that owns it, and met in screen coordinates.
 *
 * Read in layout and draw only. Nothing in it is worth a recomposition: a
 * frame of the sheet's travel moves the artwork and re-tints a layer, and that
 * is all it does.
 */
@Stable
class PlayerDock {
    /**
     * The mini player's cover, as last laid out. Held as coordinates rather than
     * as a rect, and only turned into one when the player asks: the bar moves
     * on every scroll that folds it, and working out a screen position for each
     * of those frames would be paid for by a player that isn't open.
     */
    private var miniArt: LayoutCoordinates? by mutableStateOf(null)
    private var miniArtCorner: Dp = 8.dp
    private val activeMiniArts = mutableListOf<Pair<LayoutCoordinates, Dp>>()

    private var miniSurface: LayoutCoordinates? = null
    private var miniSurfaceCorner: Dp = 28.dp
    private val activeMiniSurfaces = mutableListOf<Pair<LayoutCoordinates, Dp>>()

    var surfaceMorphActive by mutableStateOf(false)
    internal var playerHost: LayoutCoordinates? by mutableStateOf(null)
    internal var playerArt: LayoutCoordinates? by mutableStateOf(null)
    var playerArtCorner by mutableStateOf(8.dp)
        internal set
    internal var coverKind by mutableStateOf(PlayerCoverKind.Sleeve)

    // Reuse the two Coil results. The thumbnail is already available on a cold
    // open, including when the larger image is still loading or unavailable.
    internal var artwork: PlayerArtwork? by mutableStateOf(null)
    internal var remoteArt: String? by mutableStateOf(null)
    private var thumbnail by mutableStateOf<Pair<String, Painter>?>(null)

    fun reportThumbnail(url: String?, painter: Painter?) {
        thumbnail = if (url != null && painter != null) url to painter else null
    }

    val coverPainter: Painter?
        get() = artwork?.painter ?: thumbnail?.takeIf { it.first == remoteArt }?.second

    val flyingCoverActive by derivedStateOf {
        surfaceMorphActive && attached && openFraction().let { it > 0f && it < 1f } &&
            coverPainter != null && miniArt?.isAttached == true &&
            playerHost?.isAttached == true && playerArt?.isAttached == true
    }

    val coverFlightAlpha: Float
        get() = if (flyingCoverActive) coverKind.flightAlpha(openFraction()) else 0f

    /** Measured inside the moving surface so its scale and clip are excluded. */
    fun playerArtBounds(): Rect? {
        val host = playerHost?.takeIf { it.isAttached } ?: return null
        val art = playerArt?.takeIf { it.isAttached } ?: return null
        return host.localBoundingBoxOf(art, clipBounds = false)
    }

    /**
     * How far the player sheet sits below fully open, in pixels. Set by the
     * host while the sheet is up, null while it is not. `NaN` before the sheet
     * has been laid out.
     */
    var sheetOffset: (() -> Float)? by mutableStateOf(null)

    /** How far the sheet travels from fully open to gone, in pixels. */
    var sheetTravel by mutableFloatStateOf(0f)

    /** Set on first placement in the player's window. */
    var attached by mutableStateOf(false)
        internal set

    /** Reported by the mini player's cover whenever it is placed. */
    fun reportMiniArt(coordinates: LayoutCoordinates, corner: Dp) {
        activeMiniArts.removeAll { it.first === coordinates }
        activeMiniArts.add(coordinates to corner)
        miniArt = coordinates
        miniArtCorner = corner
    }

    /** From the cover leaving composition, so a stale rect is never flown to. */
    fun releaseMiniArt(coordinates: LayoutCoordinates) {
        activeMiniArts.removeAll { it.first === coordinates }
        if (miniArt === coordinates) {
            val fallback = activeMiniArts.lastOrNull { it.first.isAttached }
            miniArt = fallback?.first
            if (fallback != null) miniArtCorner = fallback.second
        }
    }

    internal fun hasMiniArt(): Boolean {
        val current = miniArt
        if (current != null && current.isAttached) return true
        val fallback = activeMiniArts.lastOrNull { it.first.isAttached }
        if (fallback != null) {
            miniArt = fallback.first
            miniArtCorner = fallback.second
            return true
        }
        return false
    }

    /**
     * Both corners mapped through every transform above the cover, not its
     * position plus its laid-out size: the glass bar draws its player scaled,
     * and the artwork landed on a cover a fifth bigger than the one on screen.
     */
    fun miniArtOnScreen(): Rect? {
        val coordinates = miniArt?.takeIf { it.isAttached }
            ?: activeMiniArts.lastOrNull { it.first.isAttached }?.let {
                miniArt = it.first
                miniArtCorner = it.second
                it.first
            }
            ?: return null
        val size = coordinates.size.toSize()
        return Rect(
            coordinates.localToScreen(Offset.Zero),
            coordinates.localToScreen(Offset(size.width, size.height)),
        )
    }

    fun miniArtCorner(): Dp = miniArtCorner

    /** Reported by the mini player's floating capsule surface whenever placed. */
    fun reportMiniSurface(coordinates: LayoutCoordinates, corner: Dp) {
        activeMiniSurfaces.removeAll { it.first === coordinates }
        activeMiniSurfaces.add(coordinates to corner)
        miniSurface = coordinates
        miniSurfaceCorner = corner
    }

    /** Removed when the floating capsule leaves composition. */
    fun releaseMiniSurface(coordinates: LayoutCoordinates) {
        activeMiniSurfaces.removeAll { it.first === coordinates }
        if (miniSurface === coordinates) {
            val fallback = activeMiniSurfaces.lastOrNull { it.first.isAttached }
            miniSurface = fallback?.first
            if (fallback != null) miniSurfaceCorner = fallback.second
        }
    }

    fun hasMiniSurface(): Boolean {
        val current = miniSurface
        if (current != null && current.isAttached) return true
        val fallback = activeMiniSurfaces.lastOrNull { it.first.isAttached }
        if (fallback != null) {
            miniSurface = fallback.first
            miniSurfaceCorner = fallback.second
            return true
        }
        return false
    }

    fun miniSurfaceOnScreen(): Rect? {
        val coordinates = miniSurface?.takeIf { it.isAttached }
            ?: activeMiniSurfaces.lastOrNull { it.first.isAttached }?.let {
                miniSurface = it.first
                miniSurfaceCorner = it.second
                it.first
            }
            ?: return null
        val size = coordinates.size.toSize()
        if (size.width <= 0f || size.height <= 0f) return null
        return Rect(
            coordinates.localToScreen(Offset.Zero),
            coordinates.localToScreen(Offset(size.width, size.height)),
        )
    }

    fun miniSurfaceCorner(): Dp = miniSurfaceCorner

    /** The sheet's offset this frame, or null with no sheet laid out. */
    internal fun offset(): Float? = sheetOffset?.invoke()?.takeUnless { it.isNaN() }

    /**
     * 1 with the player fully open, 0 down on the mini player. 0 too while
     * there is no sheet yet, which is where an opening player starts.
     */
    fun openFraction(): Float {
        val travel = sheetTravel
        val offset = offset() ?: return 0f
        if (travel <= 0f) return 0f
        return (1f - offset / travel).coerceIn(0f, 1f)
    }

    /**
     * Whether the mini player's own cover should stand aside, because the
     * player's is on its way to or from it. Not before the sheet has moved at
     * all: the sheet's window can land a frame after the page's, and a cover
     * hidden in that frame is a hole in the bar.
     */
    val coversMiniArt: Boolean
        get() = coversMiniArtState.value

    // Derived, so a reader hears about it twice a transition — when it flips
    // — rather than on every frame of the sheet's travel. Read straight off
    // the fraction, the cover's layer re-ran every frame of an open or a close,
    // and every one of those invalidated the page's whole window behind the
    // player: a full redraw, liquid glass and all, for a cover that hadn't
    // changed.
    private val coversMiniArtState = derivedStateOf {
        (!surfaceMorphActive || flyingCoverActive) && attached && hasMiniArt() && openFraction() > 0f
    }
}

/** Only the visible sleeve or video owns the full-size end of the transition. */
@Composable
internal fun Modifier.playerCoverAnchor(
    dock: PlayerDock?,
    kind: PlayerCoverKind,
    corner: () -> Dp,
): Modifier {
    if (dock == null) return this
    val placed = remember(dock) { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(dock) {
        onDispose {
            if (dock.playerArt === placed[0]) dock.playerArt = null
        }
    }
    return onPlaced {
        placed[0] = it
        dock.playerArt = it
        dock.playerArtCorner = corner()
        dock.coverKind = kind
    }
}

/** The [PlayerDock] around the player, if its host has a mini player to dock into. */
val LocalPlayerDock = staticCompositionLocalOf<PlayerDock?> { null }
