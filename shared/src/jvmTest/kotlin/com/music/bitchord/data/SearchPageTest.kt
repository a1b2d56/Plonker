package com.music.bitchord.data

import com.music.bitchord.data.YtMusicRepository.SearchPage
import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class SearchPageTest {
    private val one = SearchResult.Track(Song("one", "First", "Artist", null))
    private val two = SearchResult.Track(Song("two", "Second", "Artist", null))

    @Test
    fun searchServiceRefusalsAreDifferentFromAnEmptyCatalogue() {
        fun parse(json: String) = InnertubeParser.parseSearchPage(Json.parseToJsonElement(json).jsonObject)
        for (payload in listOf(
            """{"error":{"code":403}}""",
            """{"error":{"status":"UNAUTHENTICATED"}}""",
            """{"contents":{"messageRenderer":{"text":{"runs":[{"text":"Sign in to confirm "},{"text":"you’re not a bot"}]}}}}""",
            """{"messageRenderer":{"text":{"simpleText":"Sign in to confirm you're not a bot."}}}""",
        )) {
            assertFailsWith<InnertubeParser.SearchRefused> { parse(payload) }
        }
        assertEquals(emptyList(), parse("""{"messageRenderer":{"text":{"simpleText":"No results for not a bot"}}}""").rows)
        assertEquals(emptyList(), parse("""{"query":"Sign in to confirm you're not a bot"}""").rows)
        assertEquals(emptyList(), parse("{}").rows)
    }

    @Test
    fun repeatedTokenKeepsFinalRowsAndStops() {
        val first = SearchPage(listOf(one), "a")
        val end = first.append(SearchPage(listOf(one, two), "a"))
        assertEquals(listOf(one, two), end.rows)
        assertNull(end.nextToken)
        assertSame(end, end.append(SearchPage(emptyList(), "unused")))
        assertEquals("a", first.nextToken)
    }

    @Test
    fun emptyAndDuplicatePagesAdvanceUntilTheTokenCycles() {
        val first = SearchPage(emptyList(), "a")
        val second = first.append(SearchPage(listOf(one), "b"))
        val third = second.append(SearchPage(listOf(one), "c"))
        assertEquals(3, third.pageNumber)
        assertEquals("c", third.nextToken)
        val restored = third.copy()
        val end = restored.append(SearchPage(listOf(two), "a"))
        assertNull(end.nextToken)
        assertEquals(listOf(one, two), end.rows)
    }

    @Test
    fun missingOrBlankTokensEndPaging() {
        for (token in listOf(null, "", "  ")) {
            assertNull(SearchPage(listOf(one), token).nextToken)
        }
    }

    @Test
    fun promotedMatchesDeduplicateWithSongsButKeepBrowseRows() {
        val card = SearchResult.TopTrack(one.song)
        val artist = SearchResult.Browse(BrowseItem("one", "Artist", "", null, BrowseType.ARTIST))
        val first = SearchPage(listOf(card, artist), "next")
        val end = first.append(SearchPage(listOf(one, artist, two), null))
        assertEquals(listOf(card, artist, two), end.rows)
    }

    @Test
    fun extraPromotedCardsAndFilteredCardsRemainPlayable() {
        val card = SearchResult.TopTrack(one.song)
        val parsed = InnertubeParser.SearchPage(listOf(card, one, SearchResult.TopTrack(two.song)), "a")
        with(YtMusicRepository) {
            assertEquals(listOf(card, two), parsed.toResults(promoteTop = true).rows)
            assertEquals(listOf(one, two), parsed.toResults(promoteTop = false).rows)
        }
    }
}
