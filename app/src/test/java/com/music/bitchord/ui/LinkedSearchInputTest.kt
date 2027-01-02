package com.music.bitchord.ui

import com.music.bitchord.data.YtMusicRepository.SearchPage
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.YouTubeLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkedSearchInputTest {
    private val song = Song("abc-DEF_123", "Night", "Solo", null)
    private val track = SearchResult.Track(song)
    private val url = "https://music.youtube.com/watch?v=${song.videoId}&si=tracking"
    private val key = SearchKey(url, SearchFilter.ALL, anonymous = true)
    private val unexpectedSearch: suspend (String, SearchFilter, Boolean) -> Result<SearchPage> =
        { _, _, _ -> error("A URL must never become a text query") }

    @Test
    fun addonsOnlyReceiveResolvedMusicMetadata() = runTest {
        val terms = addonSearchTerms("Personal caption: $url") { target, anonymous ->
            assertEquals(YouTubeLink.Track(song.videoId), target)
            assertTrue(anonymous)
            Result.success(track)
        }
        assertEquals("night solo", terms)
        assertEquals("night song", addonSearchTerms("https://music.youtube.com/search?q=night+song&si=tracking"))
        assertEquals("night solo", addonSearchTerms(" night solo ") { _, _ -> error("unexpected lookup") })
    }

    @Test
    fun invalidLinksAndLookupMissesNeverReachAddons() = runTest {
        assertNull(addonSearchTerms("https://unrelated.example/watch?v=ignored"))
        assertNull(addonSearchTerms("https://youtube.com/playlist?list=PLexample"))
        assertNull(addonSearchTerms(url) { _, _ -> Result.success(null) })
        assertNull(addonSearchTerms(url) { _, _ -> Result.success(SearchResult.Track(song.copy(videoId = "other"))) })
        assertNull(addonSearchTerms(url) { _, _ -> delay(30_000); Result.success(track) })
    }

    @Test
    fun linkPromotesOnlyItsRecordingAndKeepsSessionMode() = runTest {
        for (mode in listOf(true, false)) {
            val result = key.copy(anonymous = mode).loadPage(
                lookup = { target, anonymous ->
                    assertEquals(YouTubeLink.Track(song.videoId), target)
                    assertEquals(mode, anonymous)
                    Result.success(track)
                },
                search = unexpectedSearch,
            ).getOrThrow()
            assertEquals(listOf(SearchResult.TopTrack(song)), result.rows)
            assertNull(result.nextToken)
        }
    }

    @Test
    fun unrelatedOrUnavailableLinksNeverFallThroughToKeywordSearch() = runTest {
        for (query in listOf(url, "https://example.org/?v=unrelated", "https://youtu.be/bad")) {
            val page = key.copy(query = query).loadPage(
                lookup = { _, _ -> Result.success(null) },
                search = unexpectedSearch,
            ).getOrThrow()
            assertTrue(page.rows.isEmpty())
        }
        val failure = key.loadPage({ _, _ -> Result.failure(IllegalStateException("missing")) }, unexpectedSearch)
        assertTrue(failure.isFailure)
    }

    @Test
    fun normalTitlesAndPrivateLibraryFiltersOnlyUseTextSearch() = runTest {
        val input = listOf(key.copy(query = "Celebration"), key.copy(query = song.videoId, filter = SearchFilter.LIBRARY, anonymous = false))
        input.forEach { request ->
            request.loadPage(
                lookup = { _, _ -> error("Unexpected direct lookup") },
                search = { text, filter, mode ->
                    assertEquals(request, SearchKey(text, filter, mode))
                    Result.success(SearchPage(emptyList(), null))
                },
            ).getOrThrow()
        }
    }

    @Test
    fun aBareIdStillRespectsTheSelectedMediaType() = runTest {
        val video = SearchResult.Track(song.copy(isVideo = true))
        val input = key.copy(query = song.videoId, filter = SearchFilter.VIDEOS)
        val exact = input.loadPage({ _, _ -> Result.success(video) }, unexpectedSearch).getOrThrow()
        assertEquals(listOf(video), exact.rows)
        for ((filter, wrongType) in listOf(SearchFilter.VIDEOS to track, SearchFilter.SONGS to video)) {
            val result = input.copy(filter = filter).loadPage(
                lookup = { _, _ -> Result.success(wrongType) },
                search = { _, requested, _ ->
                    assertEquals(filter, requested)
                    Result.success(SearchPage(emptyList(), "next"))
                },
            ).getOrThrow()
            assertTrue(result.rows.isEmpty())
            assertEquals("next", result.nextToken)
        }
    }

    @Test
    fun aBareIdCanMissOrTimeOutWithoutBreakingAnOrdinarySearch() = runTest {
        val input = key.copy(query = song.videoId, filter = SearchFilter.SONGS)
        val fallback = SearchPage(listOf(track), "next")
        val lookup = input.loadPage({ _, _ -> Result.success(track) }, unexpectedSearch).getOrThrow()
        assertEquals(listOf(track), lookup.rows)
        assertNull(lookup.nextToken)
        val result = input.loadPage(
            lookup = { _, _ -> delay(30_000); Result.success(track) },
            search = { term, _, _ ->
                assertEquals(song.videoId, term)
                Result.success(fallback)
            },
        ).getOrThrow()
        assertEquals(fallback, result)
        assertEquals(3_000L, testScheduler.currentTime)
    }

    @Test(expected = CancellationException::class)
    fun cancelledLookupsNeverLaunchAnotherQuery() = runTest {
        key.copy(query = song.videoId).loadPage({ _, _ -> throw CancellationException() }, unexpectedSearch)
        Unit
    }
}
