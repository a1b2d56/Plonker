package com.music.bitchord.ui

import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.spotify.LocalPlaylist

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
