package com.music.bitchord.data

import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.YouTubeLink
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LinkedSearchTest {
    @Test
    fun onlyTheLinkedTrackCanBeReturnedFromARadioQueue() {
        val response = Json.parseToJsonElement("""
            {"contents":[
                {"playlistPanelVideoRenderer":{"videoId":"not-the-one","title":{"runs":[{"text":"Unrelated"}]}}},
                {"playlistPanelVideoRenderer":{"videoId":"Abc-DEF_123","title":{"runs":[{"text":"Requested"}]}}}
            ]}
        """).jsonObject
        val result = linkedSearchResult(YouTubeLink.Track("Abc-DEF_123"), response) as SearchResult.Track
        assertEquals("Requested", result.song.title)
        assertNull(linkedSearchResult(YouTubeLink.Track("unavailable"), response))
    }

    @Test
    fun albumSharesKeepThePlaylistDestinationAndDisplayTheReleaseHeader() {
        val response = Json.parseToJsonElement("""
            {"header":{"musicResponsiveHeaderRenderer":{
                "title":{"runs":[{"text":"Morning"}]},
                "straplineTextOne":{"runs":[{"text":"Solo"}]},
                "subtitle":{"runs":[{"text":"Album"}]}
            }}}
        """).jsonObject
        val target = YouTubeLink.Page("VLOLAK5uy_123")
        val result = (linkedSearchResult(target, response) as SearchResult.Browse).item
        assertEquals(BrowseType.ALBUM, result.type)
        assertEquals("Morning", result.title)
        assertEquals("Solo • Album", result.subtitle)
        assertEquals(target.browseId, result.browseId)
    }

    @Test
    fun artistUsesTheChannelHeaderAndRejectsMissingMetadata() {
        val header = Json.parseToJsonElement("""
            {"header":{"musicImmersiveHeaderRenderer":{"title":{"runs":[{"text":"Solo"}]}}}}
        """).jsonObject
        val artist = YouTubeLink.Page("UCexample")
        val result = (linkedSearchResult(artist, header) as SearchResult.Browse).item
        assertEquals("Solo", result.title)
        assertEquals(BrowseType.ARTIST, result.type)
        val empty = Json.parseToJsonElement("{}").jsonObject
        assertNull(linkedSearchResult(artist, empty))
        assertNull(linkedSearchResult(YouTubeLink.Page("VLPLmissing"), empty))
    }
}
