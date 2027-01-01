package com.music.bitchord.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.isUnresolvedMatch
import com.music.bitchord.data.model.musicSearchText
import com.music.bitchord.data.model.playingRowMatcher
import com.music.bitchord.data.settings.SongSwipeAction
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.ROW_DIVIDER_INSET
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.ui.components.SongRow
import com.music.bitchord.ui.components.rememberMusicSearchResult
import com.music.bitchord.ui.components.songListSkeleton
import com.music.bitchord.ui.components.stableRowKeys
import com.music.bitchord.ui.components.trackRowMotion
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.motion.mornyeLoadedReveal
import com.music.bitchord.ui.motion.rememberMornyeLoadedAlphaState

/** Search the listener's history locally and play from the visible results, newest first. */
@Composable
fun HistoryScreen(
    state: UiState<List<Song>>,
    listState: LazyListState,
    onSongClick: (List<Song>, Int) -> Unit,
    onShuffle: (List<Song>) -> Unit,
    onSongLongPress: (Song) -> Unit,
    onSongSwipe: (Song, SongSwipeAction) -> Unit,
    onRetry: (() -> Unit)?,
    contentPadding: PaddingValues,
    currentSong: Song? = null,
    isPlaying: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val loadedAlpha = rememberMornyeLoadedAlphaState(state)
    val history = (state as? UiState.Success)?.data.orEmpty()
    var query by rememberSaveable { mutableStateOf("") }
    val filter = query.trim()
    val result = rememberMusicSearchResult(history, filter, Song::musicSearchText)
    val songs = result?.rows.orEmpty()
    val queue = result?.rowsFor(filter)
    val start = remember(queue) { queue?.indexOfFirst { !it.isUnresolvedMatch } ?: -1 }
    val keys = remember(songs) { stableRowKeys(songs.map { it.videoId }) }
    val isCurrentRow = remember(songs, currentSong) { playingRowMatcher(songs, currentSong) }

    Column(
        modifier.fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding())
            .mornyeLoadedReveal(loadedAlpha),
    ) {
        if (history.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchField(
                    query = query,
                    onQueryChange = { query = it },
                    onSubmit = {},
                    placeholder = stringResource(R.string.search_this_list),
                    modifier = Modifier.weight(1f),
                )
                CircleIconButton(
                    icon = BitChordIcons.Play,
                    contentDescription = stringResource(R.string.play),
                    onClick = { queue?.let { onSongClick(it, start) } },
                    haptic = Haptic.Resume,
                    size = 48.dp,
                    enabled = start >= 0,
                )
                CircleIconButton(
                    icon = BitChordIcons.Shuffle,
                    contentDescription = stringResource(R.string.shuffle),
                    onClick = { queue?.let(onShuffle) },
                    haptic = Haptic.Resume,
                    size = 48.dp,
                    enabled = start >= 0,
                )
            }
        }

        // Clearing a search returns to the track the listener had scrolled to.
        val scroll = if (filter.isBlank()) listState else key(filter) { rememberLazyListState() }
        LazyColumn(
            state = scroll,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
        ) {
            when {
                state is UiState.Loading -> songListSkeleton(count = 10, keyPrefix = "skeleton:history")
                state is UiState.Error -> item(key = "history:message") {
                    MessageState(
                        message = state.message,
                        actionLabel = if (onRetry != null) stringResource(R.string.try_again) else null,
                        onAction = onRetry,
                    )
                }
                history.isEmpty() -> item(key = "history:empty") {
                    MessageState(stringResource(R.string.history_empty))
                }
                queue != null && queue.isEmpty() -> item(key = "history:no-results") {
                    MessageState(stringResource(R.string.nothing_matches, filter))
                }
                else -> itemsIndexed(songs, key = { index, _ -> "history:song:${keys[index]}" }) { index, song ->
                    val current = isCurrentRow(song)
                    Column(trackRowMotion()) {
                        SongRow(
                            song = song,
                            onClick = { queue?.let { onSongClick(it, index) } },
                            onLongPress = { onSongLongPress(song) },
                            onSwipeAction = { onSongSwipe(song, it) },
                            isCurrent = current,
                            isPlaying = current && isPlaying,
                            searchPlayingStyle = true,
                        )
                        if (index < songs.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = ROW_DIVIDER_INSET),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }
        }
    }
}
