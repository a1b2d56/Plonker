package com.music.bitchord

import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.UiState
import com.music.bitchord.ui.SearchKey
import com.music.bitchord.ui.SearchRequests
import com.music.bitchord.ui.canLoadSearchPage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRequestsTest {
    private val requests = SearchRequests()

    @Test
    fun `scroll may advance a ready page but only an explicit retry can repeat a failure`() {
        val error = UiState.Error("offline")
        assertFalse(error.canLoadSearchPage(retry = false))
        assertTrue(error.canLoadSearchPage(retry = true))
        assertTrue(UiState.Success(2).canLoadSearchPage(retry = false))
        assertFalse(UiState.Success(2).canLoadSearchPage(retry = true))
        for (retry in listOf(true, false)) {
            assertFalse(UiState.Loading.canLoadSearchPage(retry))
            assertFalse(null.canLoadSearchPage(retry))
        }
    }

    @Test(timeout = 3000)
    fun `submitting the same text retires suggestions and media cards`() = runBlocking {
        requests.edit("yellow")
        val edit = requests.edits.first()
        requests.submit(edit.text, SearchFilter.ALL, recordHistory = true)
        assertFalse(requests.isCurrent(edit))
        assertTrue(requests.isCurrent(requests.submissions.first()))
    }

    @Test(timeout = 3000)
    fun `retyping an old query cannot revive an earlier edit`() = runBlocking {
        requests.edit("moon")
        val old = requests.edits.first()
        requests.edit("moons")
        requests.edit("moon")
        assertFalse(requests.isCurrent(old))
        assertTrue(requests.isCurrent(requests.edits.first()))
    }

    @Test(timeout = 3000)
    fun `clearing changing source or resubmitting retires pending pages`() = runBlocking {
        requests.submit("same", SearchFilter.SONGS, recordHistory = false)
        val first = requests.submissions.first()
        requests.submit("same", SearchFilter.SONGS, recordHistory = false)
        val second = requests.submissions.first()
        assertEquals(first.key, second.key)
        assertFalse(requests.isCurrent(first))
        requests.clear()
        assertFalse(requests.isCurrent(second))
        requests.submit("same", SearchFilter.SONGS, recordHistory = false)
        val third = requests.submissions.first()
        requests.edit("same day")
        assertFalse(requests.isCurrent(third))
    }

    @Test(timeout = 3000)
    fun `only recorded searches and account library requests use the signed in path`() = runBlocking {
        requests.submit(" sky ", SearchFilter.SONGS, recordHistory = false)
        val anonymous = requests.submissions.first().key
        assertEquals(SearchKey("sky", SearchFilter.SONGS, anonymous = true), anonymous)
        requests.submit("sky", SearchFilter.SONGS, recordHistory = true)
        assertFalse(requests.submissions.first().key.anonymous)
        requests.submit("sky", SearchFilter.LIBRARY, recordHistory = false)
        assertFalse(requests.submissions.first().key.anonymous)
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
