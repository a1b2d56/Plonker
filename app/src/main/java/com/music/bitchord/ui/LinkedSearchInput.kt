package com.music.bitchord.ui

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.YtMusicRepository.SearchPage
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.YouTubeLink
import kotlinx.coroutines.withTimeoutOrNull

/** Direct links are definitive, while an 11-character search term might just be a name. */
internal suspend fun SearchKey.loadPage(
    lookup: suspend (YouTubeLink.Target, Boolean) -> Result<SearchResult?> = YtMusicRepository::searchTarget,
    search: suspend (String, SearchFilter, Boolean) -> Result<SearchPage> = YtMusicRepository::searchPage,
): Result<SearchPage> {
    if (isLink) {
        return when (val link = YouTubeLink.fromText(query)) {
            is YouTubeLink.Target -> lookup(link, anonymous).map { row -> singleHit(row) }
            is YouTubeLink.Search -> search(link.query, filter, anonymous)
            null -> Result.success(SearchPage(emptyList(), null))
        }
    }
    if (filter == SearchFilter.ALL || filter == SearchFilter.SONGS || filter == SearchFilter.VIDEOS) {
        val id = YouTubeLink.possibleId(query)
        if (id != null) {
            // Leave most of the request deadline for an ordinary search on a miss.
            val hit = withTimeoutOrNull(3_000L) { lookup(YouTubeLink.Track(id), anonymous).getOrNull() }
            if (hit is SearchResult.Track && hit.song.videoId == id) return Result.success(singleHit(hit))
        }
    }
    return search(query, filter, anonymous)
}

private fun SearchKey.singleHit(row: SearchResult?): SearchPage {
    val hit = if (filter == SearchFilter.ALL && row is SearchResult.Track) SearchResult.TopTrack(row.song) else row
    return SearchPage(listOfNotNull(hit), continuation = null)
}
