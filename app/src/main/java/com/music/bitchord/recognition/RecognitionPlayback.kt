package com.music.bitchord.recognition

import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.TrackMatcher
import com.music.bitchord.data.spotify.youtubeTrackId

internal val RecognitionHistoryEntry.searchText: String
    get() = listOf(title.trim(), artist.trim()).filter(String::isNotEmpty).joinToString(" ")

/** Older history rows sometimes kept everything after "v=", including the rest of the URL. */
internal suspend fun RecognitionHistoryEntry.resolveSong(
    search: suspend (String) -> List<SearchResult>,
): Song? {
    val linked = youtubeTrackId(videoId) ?: youtubeTrackId(videoId?.substringBefore('&')?.substringBefore('#'))
    if (linked != null) {
        return Song(
            videoId = linked,
            title = title,
            artist = artist,
            albumName = album,
            thumbnailUrl = artworkUrl,
        )
    }
    if (title.isBlank()) return null
    val candidates = search(searchText).mapNotNull { row ->
        when (row) {
            is SearchResult.Track -> row.song
            is SearchResult.TopTrack -> row.song
            else -> null
        }
    }
    return TrackMatcher.best(candidates, TrackMatcher.Target(title, artist, album = album))
}
