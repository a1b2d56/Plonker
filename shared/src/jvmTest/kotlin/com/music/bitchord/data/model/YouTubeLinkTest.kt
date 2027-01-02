package com.music.bitchord.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class YouTubeLinkTest {
    private val id = "Abc-DEF_123"
    private val expected = YouTubeLink.Track(id)

    @Test
    fun shareCaptionsAndTrackingParametersDoNotBecomeSearchText() {
        assertEquals(expected, YouTubeLink.fromText("https://example.org\nSong (HTTPS://YouTu.Be/$id)."))
        assertEquals(expected, YouTubeLink.fromText("Music: https://music.youtube.com/watch?list=PL1&v=$id&si=ref#t=5"))
        assertEquals(expected, YouTubeLink.parse("https://youtube.com/watch?v=Abc%2DDEF_123"))
        for (type in listOf("shorts", "v", "embed", "live")) {
            assertEquals(expected, YouTubeLink.parse("https://www.youtube.com/$type/$id?t=33"))
        }
    }

    @Test
    fun pageLinksKeepTheirTypesAndNeverDoublePrefix() {
        fun page(path: String) = YouTubeLink.parse("https://music.youtube.com/$path") as YouTubeLink.Page
        assertEquals("VLPLabc", page("playlist?list=VLPLabc").browseId)
        assertEquals("VLPLabc", page("watch?list=PLabc").browseId)
        assertEquals(BrowseType.ARTIST, page("channel/UCabc").type)
        assertEquals(BrowseType.ALBUM, page("browse/MPREb123").type)
        assertEquals(BrowseType.ALBUM, page("playlist?list=OLAK5uy_test").type)
        assertEquals(BrowseType.PLAYLIST, page("browse/VLPLabc").type)
    }

    @Test
    fun decodesOnlyTheSharedSearchTerms() {
        val search = YouTubeLink.Search("café & tea")
        assertEquals(search, YouTubeLink.parse("https://music.youtube.com/search?q=caf%C3%A9+%26+tea&si=x"))
        assertEquals(search, YouTubeLink.parse("https://m.youtube.com/results?search_query=café+%26+tea"))
        assertNull(YouTubeLink.parse("https://youtube.com/search?q=https%3A%2F%2Fexample.org"))
    }

    @Test
    fun malformedTargetsAndUnrelatedHostsAreIgnored() {
        listOf(
            "https://youtube.com.evil.test/watch?v=$id", "https://example.org@youtube.com/watch?v=$id",
            "https://youtube.com:1234/watch?v=$id", "file://youtube.com/watch?v=$id",
            "https://youtube.com/watch?v=short&list=PL1", "https://youtu.be/$id/other",
            "https://youtube.com/browse/local%3Aall", "https://youtube.com/browse/local:cache",
            "https://youtube.com/channel/UCabc/extra", "https://youtube.com/playlist?list=%zz",
            "https://youtube.com/watch?v=$id%0A", "https://youtu.be/",
        ).forEach { assertNull(YouTubeLink.parse(it), it) }
    }

    @Test
    fun ambiguousWordsAreTextAndLegacyPlaylistIdsStayImportable() {
        listOf("Celebration", "celebration", "CELEBRATION", "two words").forEach {
            assertNull(YouTubeLink.possibleId(it))
        }
        assertEquals(id, YouTubeLink.possibleId(" $id "))
        assertEquals("abc123xyz", YouTubeLink.playlistEntry("https://youtu.be/abc123xyz"))
        assertNull(YouTubeLink.parse("https://youtu.be/abc123xyz"))
        val stream = "https://example.org/live"
        assertEquals(stream, YouTubeLink.playlistEntry(stream))
    }
}
