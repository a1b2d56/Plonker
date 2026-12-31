package com.music.bitchord.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.music.bitchord.R
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.playback.SectionRepeat
import com.music.bitchord.playback.SleepTimer
import com.music.bitchord.playback.TrackBookmarks
import com.music.bitchord.playback.bookmarkPosition
import com.music.bitchord.playback.canMarkTrack
import com.music.bitchord.playback.cast.CastController
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.player.ThinSlider
import com.music.bitchord.wear.WearBridge
import kotlinx.coroutines.delay

@Composable
internal fun rememberCanBookmark(player: Player?, mediaId: String): Boolean {
    if (player == null) return false
    var enabled by remember(player, mediaId) { mutableStateOf(player.canMarkTrack(mediaId)) }
    DisposableEffect(player, mediaId) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                enabled = player.canMarkTrack(mediaId)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    return enabled
}

private fun timestamp(ms: Long) = DateUtils.formatElapsedTime(ms / 1_000L)

@Composable
internal fun sectionRepeatAvailable(): Boolean {
    val party by ListenTogether.state.collectAsStateWithLifecycle()
    val cast by CastController.state.collectAsStateWithLifecycle()
    val watch by WearBridge.watchOutput.collectAsStateWithLifecycle()
    val timer by SleepTimer.state.collectAsStateWithLifecycle()
    return !party.inParty && !cast.casting && !watch.active && timer !is SleepTimer.Songs
}

@Composable
internal fun bookmarkMenuTitle(showRepeat: Boolean): String =
    stringResource(if (showRepeat) R.string.bookmarks_repeat else R.string.track_bookmarks)

@Composable
internal fun TrackBookmarksPage(
    player: Player,
    mediaId: String,
    showRepeat: Boolean,
    onBack: () -> Unit,
    onJump: () -> Unit,
) = key(mediaId) {
    val context = LocalContext.current.applicationContext
    val party by ListenTogether.state.collectAsStateWithLifecycle()
    val store by produceState<TrackBookmarks?>(null, mediaId) {
        value = TrackBookmarks.open(context, mediaId)
    }
    var marks by remember(store) { mutableStateOf(store?.initial.orEmpty()) }
    fun update(positions: List<Long>) {
        store?.save(positions)
        marks = positions
    }
    val position by produceState(player.currentPosition, player) {
        while (true) {
            value = player.currentPosition
            delay(250)
        }
    }
    val duration = player.duration
    var preview by remember(player) { mutableStateOf<Long?>(null) }
    val displayed = preview ?: position
    val now = bookmarkPosition(displayed, duration)
    SongMenuHeader(title = bookmarkMenuTitle(showRepeat), onBack = onBack)
    if (showRepeat && duration >= 2_000L) {
        val selected by SectionRepeat.state.collectAsStateWithLifecycle()
        val section = selected?.takeIf { it.mediaId == mediaId }
        val ink = iosMenuColors().label
        ThinSlider(
            value = displayed.toFloat() / duration,
            onValueChange = { preview = (it * duration).toLong().coerceIn(0, duration - 1_000L) },
            onValueChangeFinished = {
                val target = preview
                preview = null
                if (target != null && player.canMarkTrack(mediaId) && !ListenTogether.state.value.inParty) {
                    player.seekTo(target.coerceAtMost(player.duration - 1_000L))
                }
            },
            modifier = Modifier.padding(horizontal = 20.dp),
            transitionWindow = section?.window?.let { it.start..it.end },
            activeColor = ink,
            inactiveColor = ink.copy(alpha = 0.2f),
            markerColor = ink.copy(alpha = 0.6f),
            semanticsLabel = stringResource(R.string.playback),
        )
        if (section?.endMs == null) {
            IosMenuRow(
                label = stringResource(if (section == null) R.string.loop_mark_start else R.string.loop_mark_end),
                icon = BitChordIcons.Repeat,
                value = timestamp(displayed),
                enabled = SectionRepeat.canMark(mediaId, displayed, duration),
                onClick = {
                    if (player.canMarkTrack(mediaId) && !ListenTogether.state.value.inParty) {
                        SectionRepeat.mark(mediaId, player.currentPosition, player.duration)
                    }
                },
            )
        }
        if (section != null) {
            IosMenuRow(
                label = stringResource(R.string.loop_clear),
                icon = SfIcons.Close,
                value = section.endMs?.let { timestamp(section.startMs) + " – " + timestamp(it) }
                    ?: "A · " + timestamp(section.startMs),
                onClick = SectionRepeat::clear,
            )
        }
    }
    IosMenuSeparator()
    IosMenuRow(
        label = stringResource(R.string.bookmark_save),
        value = now?.let(::timestamp),
        icon = if (now in marks) SfIcons.Check else SfIcons.Pin,
        enabled = store != null && now != null && now !in marks,
        onClick = {
            if (player.canMarkTrack(mediaId)) {
                val point = bookmarkPosition(player.currentPosition, player.duration)
                if (point != null && point !in marks) update((marks + point).sorted())
            }
        },
    )
    if (marks.isNotEmpty()) IosMenuSeparator()
    for (point in marks) key(point) {
        val time = timestamp(point)
        IosMenuRow(
            label = time,
            icon = SfIcons.Play,
            enabled = !party.controlsLocked && point < player.duration,
            onClick = {
                if (player.canMarkTrack(mediaId) && !ListenTogether.state.value.controlsLocked) {
                    bookmarkPosition(point, player.duration)?.let {
                        player.seekTo(it)
                        onJump()
                    }
                }
            },
        ) {
            IconButton(onClick = { update(marks - point) }, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = SfIcons.Trash,
                    contentDescription = stringResource(R.string.bookmark_delete, time),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
