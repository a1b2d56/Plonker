package com.music.bitchord.data

import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.YouTubeLink
import kotlinx.serialization.json.JsonObject

/** A watch response is a whole radio queue. Only the requested recording is a hit. */
internal fun linkedSearchResult(target: YouTubeLink.Target, response: JsonObject): SearchResult? = when (target) {
    is YouTubeLink.Track -> InnertubeParser.parseWatchQueue(response)
        .firstOrNull { it.videoId == target.videoId }
        ?.let { SearchResult.Track(it) }
    is YouTubeLink.Page -> target.browseItem(response)?.let { SearchResult.Browse(it) }
}

private fun YouTubeLink.Page.browseItem(response: JsonObject): BrowseItem? {
    if (type == BrowseType.ARTIST) {
        val artist = InnertubeParser.parseArtistPage(response)
        val name = artist.name?.takeIf { it.isNotBlank() } ?: return null
        return BrowseItem(browseId, name, "", artist.thumbnailUrl, type)
    }
    val header = InnertubeParser.parseBrowseHeader(response) ?: return null
    return BrowseItem(browseId, header.title, header.subtitle, header.thumbnailUrl, type)
}
