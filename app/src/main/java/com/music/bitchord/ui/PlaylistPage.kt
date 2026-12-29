package com.music.bitchord.ui

import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.spotify.LocalPlaylist
import kotlinx.coroutines.CancellationException

internal data class PlaylistAdditions(val songs: List<Song>, val failed: Boolean)

/** Only the destination's response can identify a new row for later removal. */
internal suspend fun addPlaylistBatches(
    songs: List<Song>,
    existing: Set<String>,
    add: suspend (List<String>) -> Result<Map<String, String>>,
): PlaylistAdditions {
    val known = existing.toMutableSet()
    val fresh = songs.filter { it.videoId.isNotBlank() && known.add(it.videoId) }
    val added = ArrayList<Song>(fresh.size)
    var failed = false
    for (batch in fresh.chunked(50)) {
        add(batch.map { it.videoId }).fold(
            onSuccess = { entries ->
                batch.mapTo(added) { it.copy(setVideoId = entries[it.videoId]) }
            },
            onFailure = {
                if (it is CancellationException) throw it
                failed = true
            },
        )
    }
    return PlaylistAdditions(added, failed)
}

internal fun DetailPage.withAddedPlaylistSongs(added: List<Song>, emptyMessage: String): DetailPage {
    val existing = when (val state = songs) {
        is UiState.Success -> state.data
        is UiState.Error -> if (state.message == emptyMessage) emptyList() else return this
        UiState.Loading -> return this
    }
    val known = existing.mapTo(HashSet()) { it.videoId }
    val fresh = added.filter { known.add(it.videoId) }.map { song ->
        if (song.thumbnailUrl == null) song.copy(thumbnailUrl = thumbnailUrl) else song
    }
    val suggestions = suggestedSongs.filterNot { it.videoId in known }
    if (fresh.isEmpty() && suggestions.size == suggestedSongs.size) return this
    return copy(songs = UiState.Success(existing + fresh), suggestedSongs = suggestions)
}

/** Keep the rows, count and cover on the same revision of a device import. */
internal fun DetailPage.withImportedPlaylist(
    playlist: LocalPlaylist,
    countLabel: String,
    emptyMessage: String,
): DetailPage {
    if (browseId != playlist.browseId) return this
    val rows = playlist.songs
    val suggestions = if (rows.isEmpty() || suggestedSongs.isEmpty()) emptyList() else {
        val ids = rows.mapTo(HashSet()) { it.videoId }
        suggestedSongs.filterNot { it.videoId in ids }
    }
    return copy(
        title = playlist.title,
        subtitle = countLabel,
        thumbnailUrl = rows.firstNotNullOfOrNull { it.thumbnailUrl?.takeIf(String::isNotBlank) },
        songs = if (rows.isEmpty()) UiState.Error(emptyMessage) else UiState.Success(rows),
        suggestedSongs = suggestions,
    )
}
