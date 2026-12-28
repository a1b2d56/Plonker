package com.music.bitchord.ui.player

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.normalizedArtistName
import com.music.bitchord.sharedui.resources.*
import com.music.bitchord.ui.components.SearchField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** Index only visible entries, preserving their original keys and timeline positions. */
internal class QueueSearchIndex(val tracks: QueueTracks) {
    private val rows = buildList {
        addAll(tracks.history)
        tracks.nowPlaying?.let { add(it) }
        for (section in QueueSection.entries) addAll(tracks[section])
    }
    private val terms = rows.map { row ->
        val song = row.song
        normalizedArtistName(buildString {
            append(song.title).append(' ').append(song.artist)
            song.artists.forEach { append(' ').append(it.name) }
            song.albumName?.let { append(' ').append(it) }
        })
    }

    fun matching(query: String): List<QueueTrack> {
        val search = normalizedArtistName(query)
        if (search.isEmpty()) return rows
        val words = search.split(' ')
        return rows.filterIndexed { index, _ -> words.all { it in terms[index] } }
    }
}

/** Search has its own list state so cancelling leaves the original queue at the same row. */
@Composable
internal fun QueueSearchLayout(
    searching: Boolean,
    tracks: QueueTracks,
    controlsLocked: Boolean,
    reduceAnimation: Boolean,
    onJumpTo: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    PlayerBackHandler(enabled = searching, onBack = onClose)
    Crossfade(
        targetState = searching,
        modifier = modifier.fillMaxWidth(),
        animationSpec = tween(if (reduceAnimation) 0 else 160),
        label = "queueSearch",
    ) { open ->
        if (!open) {
            Column(Modifier.fillMaxWidth(), content = content)
        } else {
            QueueSearchPane(tracks, controlsLocked, onJumpTo, onClose)
        }
    }
}

@Composable
private fun QueueSearchPane(
    tracks: QueueTracks,
    controlsLocked: Boolean,
    onJumpTo: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var query by remember { mutableStateOf("") }
    val index by produceState<QueueSearchIndex?>(null, tracks) {
        value = withContext(Dispatchers.Default) { QueueSearchIndex(tracks) }
    }
    // A queue change invalidates every old timeline index, even during a search.
    val results = remember(index, tracks, query) { index?.takeIf { it.tracks === tracks }?.matching(query) }
    val list = remember(query) { LazyListState() }
    val scroll = remember(list) { keepScrollInList(list) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(list.isScrollInProgress) {
        if (list.isScrollInProgress) focusManager.clearFocus()
    }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.cancel), tint = Color.White)
            }
            SearchField(
                query = query,
                onQueryChange = { query = it },
                onSubmit = {},
                focusRequester = focus,
                placeholder = stringResource(Res.string.queue_search),
                modifier = Modifier.weight(1f),
            )
        }
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxWidth().weight(1f).nestedScroll(scroll),
        ) {
            if (results == null) return@LazyColumn
            if (results.isEmpty()) {
                item { Text(stringResource(Res.string.queue_no_matches), Modifier.padding(16.dp), color = Color.White) }
            }
            items(results, key = { it.key }) { row ->
                val current = row.key == tracks.nowPlaying?.key
                InlineQueueRow(
                    song = row.song,
                    isCurrent = current,
                    locked = controlsLocked,
                    onRemove = null,
                    onClick = {
                        onClose()
                        if (!current) onJumpTo(row.timelineIndex)
                    },
                )
            }
        }
    }
}
