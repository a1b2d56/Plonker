package com.music.bitchord

import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.UiState
import com.music.bitchord.ui.SearchKey
import com.music.bitchord.ui.SearchRequests
import com.music.bitchord.ui.canLoadPage
import com.music.bitchord.ui.searchWithDeadline
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRequestsTest {
    private val requests = SearchRequests()

    @Test
    fun `pasting shared text retires typeahead and cached prefix results`() = runBlocking {
        requests.edit("night")
        val edit = requests.edits.filterNotNull().first()
        val shared = "night https://youtu.be/abc-DEF_123?si=ref"
        requests.edit(shared)
        assertFalse(requests.isCurrent(edit))
        assertTrue(requests.edits.first() == null)
        val prefix = SearchKey("night", SearchFilter.ALL, anonymous = true)
        assertFalse(prefix.isPrefixOf(prefix.copy(query = shared)))
    }

    @Test
    fun `scroll may advance a ready page but only an explicit retry can repeat a failure`() {
        val error = UiState.Error("offline")
        assertFalse(error.canLoadPage(retry = false))
        assertTrue(error.canLoadPage(retry = true))
        assertTrue(UiState.Success(2).canLoadPage(retry = false))
        assertFalse(UiState.Success(2).canLoadPage(retry = true))
        for (retry in listOf(true, false)) {
            assertFalse(UiState.Loading.canLoadPage(retry))
            assertFalse(null.canLoadPage(retry))
        }
    }

    @Test(timeout = 3000)
    fun `submitting the same text retires suggestions and media cards`() = runBlocking {
        requests.edit("yellow")
        val edit = requests.edits.filterNotNull().first()
        requests.submit(edit.text, SearchFilter.ALL, recordHistory = true)
        assertFalse(requests.isCurrent(edit))
        assertTrue(requests.isCurrent(requests.submissions.filterNotNull().first()))
    }

    @Test(timeout = 3000)
    fun `retyping an old query cannot revive an earlier edit`() = runBlocking {
        requests.edit("moon")
        val old = requests.edits.filterNotNull().first()
        requests.edit("moons")
        requests.edit("moon")
        assertFalse(requests.isCurrent(old))
        assertTrue(requests.isCurrent(requests.edits.filterNotNull().first()))
    }

    @Test(timeout = 3000)
    fun `clearing changing source or resubmitting retires pending pages`() = runBlocking {
        requests.submit("same", SearchFilter.SONGS, recordHistory = false)
        val first = requests.submissions.filterNotNull().first()
        requests.submit("same", SearchFilter.SONGS, recordHistory = false)
        val second = requests.submissions.filterNotNull().first()
        assertEquals(first.key, second.key)
        assertFalse(requests.isCurrent(first))
        requests.clear()
        assertFalse(requests.isCurrent(second))
        requests.submit("same", SearchFilter.SONGS, recordHistory = false)
        val third = requests.submissions.filterNotNull().first()
        requests.edit("same day")
        assertFalse(requests.isCurrent(third))
    }

    @Test(timeout = 3000)
    fun `only recorded searches and account library requests use the signed in path`() = runBlocking {
        requests.submit(" sky ", SearchFilter.SONGS, recordHistory = false)
        val anonymous = requests.submissions.filterNotNull().first().key
        assertEquals(SearchKey("sky", SearchFilter.SONGS, anonymous = true), anonymous)
        requests.submit("sky", SearchFilter.SONGS, recordHistory = true)
        assertFalse(requests.submissions.filterNotNull().first().key.anonymous)
        requests.submit("sky", SearchFilter.LIBRARY, recordHistory = false)
        assertFalse(requests.submissions.filterNotNull().first().key.anonymous)
    }

    @Test
    fun `filters preserve explicit submissions without promoting library or private lookups`() {
        requests.submit(" sky ", SearchFilter.SONGS, recordHistory = true)
        assertTrue(requests.continueRecording("sky", historyAllowed = true))
        assertFalse(requests.continueRecording("sky", historyAllowed = false))
        assertFalse(requests.continueRecording("sky blue", historyAllowed = true))
        requests.submit("sky", SearchFilter.LIBRARY, recordHistory = false)
        assertFalse(requests.continueRecording("sky", historyAllowed = true))
        requests.submit("sky", SearchFilter.PLAYLISTS, recordHistory = false)
        assertFalse(requests.continueRecording("sky", historyAllowed = true))
        requests.submit("sky", SearchFilter.ALL, recordHistory = true)
        requests.edit("sky")
        assertFalse(requests.continueRecording("sky", historyAllowed = true))
    }

    @Test
    fun `submit cancels an active suggestion and clearing cancels an active search`() = runTest {
        val suggestionStarted = CompletableDeferred<Unit>()
        val suggestionStopped = CompletableDeferred<Unit>()
        val searchStarted = CompletableDeferred<Unit>()
        val searchStopped = CompletableDeferred<Unit>()
        val suggestions = launch {
            requests.edits.collectLatest {
                if (it == null) return@collectLatest
                suggestionStarted.complete(Unit)
                try { awaitCancellation() } finally { suggestionStopped.complete(Unit) }
            }
        }
        val searches = launch {
            requests.submissions.collectLatest {
                if (it == null) return@collectLatest
                searchStarted.complete(Unit)
                try { awaitCancellation() } finally { searchStopped.complete(Unit) }
            }
        }
        requests.edit("sky")
        suggestionStarted.await()
        requests.submit("sky", SearchFilter.ALL, recordHistory = true)
        searchStarted.await()
        suggestionStopped.await()
        requests.clear()
        searchStopped.await()
        suggestions.cancelAndJoin()
        searches.cancelAndJoin()
    }

    @Test
    fun `a stuck page gets a deadline and a quick page returns normally`() = runTest {
        val timeout = searchWithDeadline { delay(30_000L); Result.success("late") }
        assertTrue(timeout.exceptionOrNull() is java.net.SocketTimeoutException)
        assertEquals(15_000L, testScheduler.currentTime)
        assertEquals("done", searchWithDeadline { Result.success("done") }.getOrThrow())
    }

    @Test
    fun `cached previews never cross account mode or filter`() {
        val prefix = SearchKey("sky", SearchFilter.ALL, anonymous = true)
        val longer = prefix.copy(query = "Sky full")
        assertTrue(prefix.isPrefixOf(longer))
        assertFalse(prefix.isPrefixOf(longer.copy(anonymous = false)))
        assertFalse(prefix.isPrefixOf(longer.copy(filter = SearchFilter.ALBUMS)))
        assertFalse(longer.isPrefixOf(prefix))
    }
}
