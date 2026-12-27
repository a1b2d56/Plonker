package com.music.bitchord.ui.components

import android.text.format.DateUtils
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
import com.music.bitchord.playback.TrackBookmarks
import com.music.bitchord.playback.bookmarkPosition
import com.music.bitchord.playback.canMarkTrack
import com.music.bitchord.ui.icons.SfIcons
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
internal fun TrackBookmarksPage(
    player: Player,
    mediaId: String,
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
    fun position() = if (player.canMarkTrack(mediaId)) {
        bookmarkPosition(player.currentPosition, player.duration)
    } else null

    val now by produceState(position(), player) {
        while (true) {
            value = position()
            delay(250)
        }
    }
    SongMenuHeader(title = stringResource(R.string.track_bookmarks), onBack = onBack)
    IosMenuSeparator()
    IosMenuRow(
        label = stringResource(R.string.bookmark_save),
        value = now?.let(::timestamp),
        icon = if (now in marks) SfIcons.Check else SfIcons.Pin,
        enabled = store != null && now != null && now !in marks,
        onClick = {
            val point = position()
            if (point != null && point !in marks) update((marks + point).sorted())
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
