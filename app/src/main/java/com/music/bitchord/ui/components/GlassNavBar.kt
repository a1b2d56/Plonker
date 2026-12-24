/*
 * The bar's structure and its inline/expanded behaviour are
 * EchoMusicApp/Echo-Music's AppFloatingNavBar + FloatingMiniPlayer (GPL-3.0),
 * over the FloatingTabBar vendored in [com.music.bitchord.ui.components.floatingtabbar].
 * BitChord's own tabs, song model, transport and haptics are wired through it in
 * place of Echo's Screens routing and PlayerConnection.
 */
package com.music.bitchord.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import dev.chrisbanes.haze.HazeState
import com.music.bitchord.ui.components.floatingtabbar.FloatingTabBar
import com.music.bitchord.ui.components.floatingtabbar.FloatingTabBarDefaults
import com.music.bitchord.ui.components.floatingtabbar.FloatingTabBarScrollConnection
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.playback.MusicOnlyPlayback
import com.music.bitchord.ui.player.PlayerDock
import com.music.bitchord.ui.player.AndroidMusicVideo
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.fillMaxSize
import com.music.bitchord.ui.motion.MornyeMotion
import com.music.bitchord.ui.motion.rememberMotionPace
import com.music.bitchord.ui.motion.rememberReduceMotion

/**
 * The liquid glass navigation bar: the iOS 26 shape where the now playing
 * controls and the tabs are one component rather than two stacked bars.
 *
 * Expanded, it is a full width now playing pill sitting over the tab pill, with
 * Search as the pill's last tab. Scrolling down collapses it inline — the tabs
 * fold down to just the selected one, the now playing controls narrow into the
 * gap between it and Search, and the whole thing becomes a single row the width
 * of the screen. Scrolling back up expands it. The fold is driven by
 * [scrollConnection], which the page's scroll has to be dispatched into for any
 * of this to move; see MainActivity's `nestedScroll`.
 *
 * Every surface here samples the app backdrop through [Modifier.liquidGlass], so
 * this is only ever used where that is supported and switched on — off either,
 * MainActivity draws [MiniPlayer] and [AppTabBar] instead.
 *
 * [song] null means nothing is playing, and the accessory is simply absent: the
 * bar is then the tab pill and Search alone, and the collapse still works.
 */
@Composable
fun GlassNavBar(
    tabs: List<BottomTab>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    scrollConnection: FloatingTabBarScrollConnection,
    song: Song?,
    isPlaying: Boolean,
    isLoading: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    /** Action to dismiss playback and stop the audio session. */
    onDismissPlayback: (() -> Unit)? = null,
    /** @see com.music.bitchord.data.listentogether.ListenTogether.State.controlsLocked */
    controlsLocked: Boolean = false,
    onBlockedControl: () -> Unit = {},
    /** Where the player's artwork lands when it closes into this bar. */
    dock: PlayerDock? = null,
    /** Dragging the bar's player up into the full player. */
    pull: MiniPlayerPull? = null,
    hazeState: HazeState? = null,
    modifier: Modifier = Modifier,
) {
    // Held for the same reason [tabs] is. The glass factory below closes over
    // this shape, and a fresh RoundedCornerShape each pass means a fresh factory
    // lambda, which the tab bar sees as a changed argument and recomposes on.
    val pillShape = remember { RoundedCornerShape(percent = 50) }
    val useGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    val contentColor = if (useGlass) glassContentColor() else MaterialTheme.colorScheme.onSurface
    val selectedColor = if (useGlass) contentColor else MaterialTheme.colorScheme.primary
    val unselectedColor = if (useGlass) contentColor.copy(alpha = 0.65f) else MaterialTheme.colorScheme.onSurfaceVariant
    val indicatorColor = if (useGlass) glassIndicatorColor() else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val haptics = rememberHaptics()
    val liquidHaptics = rememberLiquidGlassHaptics()

    // The tab content lambdas below are captured once per contentKey and held
    // until it changes, so a click handler that reached back to this call's
    // `onTabSelected` would go stale the moment anything it closes over moved.
    // Held through a state that is always current instead, which also keeps the
    // handler out of the key.
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)

    // Search is the odd one out when collapsed: a circle of its own at the end
    // of the row. It is the last tab in BitChord's order, which is where the
    // shape wants it anyway. Expanded, it is folded back into the pill.
    val standaloneIndex = tabs.lastIndex

    // Samples the backdrop through liquidGlass when on; falls back to the frosted
    // haze or container surface when off, preserving the folding capsule layout in both.
    val glassSurface: @Composable () -> Modifier = {
        Modifier.tabBarSurface(shape = pillShape, hazeState = hazeState)
    }

    var lastSong by remember { mutableStateOf(song) }
    LaunchedEffect(song) {
        if (song != null) lastSong = song
    }
    val currentSong = song ?: lastSong

    FloatingTabBar(
        selectedTabKey = selectedIndex,
        scrollConnection = scrollConnection,
        modifier = modifier
            .windowInsetsPadding(floatingBarInsets)
            .padding(horizontal = NAV_BAR_GUTTER)
            .padding(bottom = NAV_BAR_LIFT)
            .fillMaxWidth(),
        tabBarContentModifier = glassSurface,
        continuousAccessory = if (song != null && currentSong != null) {
            { accessoryModifier, isInline, foldFraction ->
                GlassNowPlaying(
                    song = currentSong,
                    isInline = isInline,
                    foldFraction = foldFraction,
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    contentColor = contentColor,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onExpand = onExpand,
                    onDismissPlayback = onDismissPlayback,
                    controlsLocked = controlsLocked,
                    onBlockedControl = onBlockedControl,
                    dock = dock,
                    pull = pull,
                    modifier = accessoryModifier.then(glassSurface()),
                )
            }
        } else null,
        // Transparent: the glass surface underneath is the background, and a
        // colour over it would be the thing you saw instead of the backdrop.
        colors = FloatingTabBarDefaults.colors(
            backgroundColor = Color.Transparent,
            accessoryBackgroundColor = Color.Transparent,
            indicatorColor = indicatorColor,
        ),
        // Flat on glass, because the glass draws its own shadow as part of the
        // backdrop pass. Standard elevation when glass is off gives the floating pill depth.
        elevations = FloatingTabBarDefaults.elevations(
            inlineElevation = if (useGlass) 0.dp else 4.dp,
            expandedElevation = if (useGlass) 0.dp else 8.dp,
        ),
        // Expanded, this is meant to be the plain [AppTabBar] with a
        // different material — same outer width, same pill inset, same tab
        // padding, same glyph — so the two bars measure identically and the
        // toggle changes the surface rather than the layout. The horizontal tab
        // padding is gone with it: the tabs divide the pill by weight now, the
        // way the plain bar's do, so a per-tab horizontal padding would only
        // inset the ripple.
        sizes = FloatingTabBarDefaults.sizes(
            tabBarContentPadding = PaddingValues(PILL_INSET),
            tabExpandedContentPadding = PaddingValues(vertical = TAB_VERTICAL_PADDING),
            // Inline spacing matches Mornye's 52dp side circles + 8dp gap on the same outer gutter.
            inlineComponentSpacing = 8.dp,
            inlineBarPadding = PaddingValues(0.dp),
        ),
        // Held too: this is declared `Any?`, so a fresh list every pass is a
        // changed argument by identity and defeats skipping on its own.
        contentKey = remember(selectedIndex, tabs, contentColor) {
            listOf(selectedIndex, tabs, contentColor)
        },
        // Expanded, Search shares the tab pill; collapsed, it is the circle at
        // the end of the row.
        mergeStandaloneWhenExpanded = true,
    ) {
        tabs.forEachIndexed { index, tab ->
            val isSelected = index == selectedIndex
            val tint = if (isSelected) selectedColor else unselectedColor
            val onClick = {
                if (!isSelected) {
                    haptics.play(Haptic.Select)
                    liquidHaptics()
                }
                currentOnTabSelected(index)
            }
            val icon = @Composable {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = tint,
                    modifier = Modifier.size(TAB_ICON_SIZE),
                )
            }
            val title = @Composable {
                Text(
                    text = tab.label,
                    style = tabLabelStyle(),
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // The library's Tab stacks the glyph and the label
                    // with nothing between them; the plain bar spaces
                    // them, and this is where that gap goes.
                    modifier = Modifier.padding(top = TAB_ICON_LABEL_GAP),
                )
            }
            if (index == standaloneIndex) {
                // Titled for the expanded bar, where it is the pill's last tab.
                standaloneTab(key = index, icon = icon, onClick = onClick, title = title)
            } else {
                tab(key = index, icon = icon, title = title, onClick = onClick)
            }
        }
    }
}

/**
 * The now playing controls docked into [GlassNavBar] as its accessory.
 *
 * Two densities of the same row rather than two components, so the shared
 * element carrying it between the bar's states has one thing to interpolate:
 * [isInline] drops the skip button and draws the play button smaller. The
 * artwork and the type are the same at both, as they are in Apple's accessory,
 * which only changes width between its two placements.
 *
 * The content is [MiniPlayer]'s — same artwork, same transport, same haptics —
 * and not Echo's, which reaches into a player connection this app doesn't have.
 * The press response is Echo's, and belongs to the glass rather than the row:
 * a surface you can push on is the whole point of the material.
 */
@Composable
private fun GlassNowPlaying(
    song: Song,
    isInline: Boolean,
    foldFraction: Float,
    isPlaying: Boolean,
    isLoading: Boolean,
    contentColor: Color,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    onDismissPlayback: (() -> Unit)? = null,
    controlsLocked: Boolean,
    onBlockedControl: () -> Unit,
    dock: PlayerDock?,
    pull: MiniPlayerPull?,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val pace = rememberMotionPace()
    val reduceMotion = rememberReduceMotion()
    val pressSource = remember { MutableInteractionSource() }

    val titleStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = ACCESSORY_TITLE_SIZE,
        fontWeight = ACCESSORY_TITLE_WEIGHT,
        letterSpacing = ACCESSORY_TITLE_TRACKING,
    )
    val artistStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = ACCESSORY_ARTIST_SIZE,
        letterSpacing = ACCESSORY_ARTIST_TRACKING,
    )
    val glyphSlot = lerp(40.dp, 34.dp, foldFraction)
    val glyphSize = lerp(EXPANDED_GLYPH_SIZE, 24.dp, foldFraction)
    val artCorner = lerp(28.dp, 26.dp, foldFraction)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .miniPlayerGestures(
                pull = pull,
                onNext = onNext,
                onPrevious = onPrevious,
                onDismiss = onDismissPlayback?.let { dismiss ->
                    {
                        haptics.play(Haptic.Pause)
                        dismiss()
                    }
                },
                locked = controlsLocked,
                onBlocked = onBlockedControl,
            )
            .mornyeGlassPress(pressedScale = MORNYE_LIQUID_GLASS_PILL_SCALE)
            .playerDockSurface(dock, artCorner)
            .then(modifier)
            .clickable(
                interactionSource = pressSource,
                indication = null,
                onClick = onExpand,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = lerp(16.dp, 12.dp, foldFraction),
                    end = lerp(12.dp, 6.dp, foldFraction),
                    top = 4.dp,
                    bottom = 4.dp,
                ),
        ) {
            val showsPicture = song.isVideo && MusicOnlyPlayback.showsPicture(song.videoId)
            val artWidth by animateDpAsState(
                targetValue = if (showsPicture && !VideoThumbnails.square && !isInline) ACCESSORY_ART_SIZE * (16f / 9f) else ACCESSORY_ART_SIZE,
                animationSpec = MornyeMotion.standardSpring(pace = pace, reduceMotion = reduceMotion),
                label = "glassMiniArtWidth",
            )
            val remoteArt = rememberRemoteArtworkUrl(song)
            val artModel = remember(remoteArt) { remoteArt?.artworkAt(ROW_ART_PX) ?: remoteArt }
            Box(
                modifier = Modifier
                    .size(width = artWidth, height = ACCESSORY_ART_SIZE)
                    .playerDockArt(dock, ACCESSORY_ART_CORNER)
                    .clip(RoundedCornerShape(ACCESSORY_ART_CORNER))
                    .background(if (artModel == null) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent),
            ) {
                AsyncImage(
                    model = artModel,
                    onState = { dock?.reportThumbnail(remoteArt, it.painter) },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (showsPicture) {
                    AndroidMusicVideo(
                        videoId = song.videoId,
                        fit = false,
                        onRenderedChanged = {},
                        modifier = Modifier.fillMaxSize(),
                        priority = 0,
                    )
                }
            }
            Spacer(Modifier.width(lerp(9.dp, 8.dp, foldFraction)))
            Column(Modifier.weight(1f)) {
                val secondary = contentColor.copy(alpha = 0.7f)
                ExplicitSongTitle(
                    song = song,
                    style = titleStyle,
                    color = contentColor,
                    badgeColor = secondary,
                    fadeOverflow = true,
                )
                FadingLine(
                    text = song.artist,
                    style = artistStyle,
                    color = secondary,
                )
            }
            if (isLoading) {
                Box(Modifier.size(glyphSlot), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = contentColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(if (isInline) 18.dp else 20.dp),
                    )
                }
            } else {
                IconButton(
                    onClick = {
                        haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                        onPlayPause()
                    },
                    modifier = Modifier
                        .mornyeGlassPress(MORNYE_GLASS_SCALE)
                        .size(glyphSlot),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(if (isPlaying) R.string.pause else R.string.play),
                        tint = contentColor,
                        modifier = Modifier.size(glyphSize),
                    )
                }
            }
            AnimatedVisibility(
                visible = !isInline,
                enter = fadeIn(MornyeMotion.effectsFastSpring(pace = pace, reduceMotion = reduceMotion)) +
                    expandHorizontally(MornyeMotion.glassMorphSpring(pace = pace, reduceMotion = reduceMotion)),
                exit = fadeOut(MornyeMotion.effectsFastSpring(pace = pace, reduceMotion = reduceMotion)) +
                    shrinkHorizontally(MornyeMotion.fastSpring(pace = pace, reduceMotion = reduceMotion)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = {
                            haptics.play(Haptic.SkipNext)
                            onNext()
                        },
                        enabled = !controlsLocked,
                        modifier = Modifier
                            .mornyeGlassPress(MORNYE_GLASS_SCALE, enabled = !controlsLocked)
                            .size(glyphSlot),
                    ) {
                        MiniPlayerNextGlyph(
                            tint = contentColor.copy(alpha = if (controlsLocked) 0.3f else 1f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * The accessory's type, measured off Apple's, collapsed and expanded alike:
 * 13pt over 12pt, set looser than the scale's 16 and 14 as SF Pro Text spaces
 * these sizes — the title less so than measured, tuned by eye on device: in
 * Semibold +0.4 read loose and the cut's own spacing tight.
 */
private val ACCESSORY_TITLE_SIZE = 13.sp

/**
 * W700, which in this app's family draws the Semibold cut (see SFProDisplay):
 * Apple's accessory sets its title in Semibold, and the scale's W600 — the
 * Medium cut — read thin at 13sp.
 */
private val ACCESSORY_TITLE_WEIGHT = FontWeight.W700
private val ACCESSORY_TITLE_TRACKING = 0.15.sp
private val ACCESSORY_ARTIST_SIZE = 12.sp
private val ACCESSORY_ARTIST_TRACKING = 0.35.sp

/** The accessory's artwork, about Apple's 30pt at both densities, and its corner. */
private val ACCESSORY_ART_SIZE = 30.4.dp
private val ACCESSORY_ART_CORNER = 5.7.dp

/** The expanded play glyph: its triangle about Apple's 15pt tall. */
private val EXPANDED_GLYPH_SIZE = 29.dp
