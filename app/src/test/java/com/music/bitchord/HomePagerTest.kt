package com.music.bitchord

import com.music.bitchord.data.model.HomeFeed
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UiState
import com.music.bitchord.ui.HomePager
import com.music.bitchord.ui.HomeRecovery
import com.music.bitchord.ui.homeRecovery
import com.music.bitchord.ui.newHomeShelves
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class HomePagerTest {
    private val pager = HomePager()
    private val describe: (Throwable) -> String = { "offline" }
    private fun shelf(name: String, id: String) =
        HomeShelf(name, listOf(ShelfItem(id, "", null, videoId = null, browseId = id)))

    @Test
    fun connectionRestoresOnlyTheFeedThatNeedsIt() {
        val error = UiState.Error("offline")
        val ready = UiState.Success(listOf(shelf("Current", "album")))
        assertEquals(HomeRecovery.LOAD, homeRecovery(UiState.Loading, false, null))
        assertEquals(HomeRecovery.LOAD, homeRecovery(error, false, null))
        assertEquals(HomeRecovery.REFRESH, homeRecovery(ready, true, null))
        assertEquals(HomeRecovery.KEEP, homeRecovery(ready, false, null))
        assertEquals(HomeRecovery.REFRESH, homeRecovery(ready, false, error))
        assertEquals(HomeRecovery.KEEP, homeRecovery(error, false, ready))
    }

    @Test
    fun duplicateAndEmptyPagesAdvanceUntilTokenCycles() = runBlocking {
        val initial = listOf(shelf("Albums", "one"))
        pager.reset("a")
        val seen = mutableListOf<String>()
        suspend fun load(page: HomeFeed) = pager.next(false, describe) {
            seen += it
            Result.success(page)
        }
        val duplicate = load(HomeFeed(listOf(shelf("Changed title", "one")), "b"))
        assertEquals(emptyList<HomeShelf>(), duplicate!!.shelves.newHomeShelves(initial))
        assertEquals(UiState.Success(2), pager.state.value)
        load(HomeFeed(emptyList(), "c"))
        assertEquals(UiState.Success(3), pager.state.value)
        val final = HomeFeed(listOf(shelf("More", "two")), "a")
        assertSame(final, load(final))
        assertNull(load(final))
        assertNull(pager.state.value)
        assertEquals(listOf("a", "b", "c"), seen)
    }

    @Test
    fun failedTokenWaitsForRetryAndPreservesTheLastPage() = runBlocking {
        pager.reset("one")
        assertNull(pager.next(false, describe) { Result.failure(IllegalStateException()) })
        assertEquals(UiState.Error("offline"), pager.state.value)
        assertNull(pager.next(false, describe) { error("unexpected automatic retry") })
        val final = HomeFeed(listOf(shelf("Mix", "mix")), "one")
        assertSame(final, pager.next(true, describe) {
            assertEquals("one", it)
            Result.success(final)
        })
        assertNull(pager.state.value)
    }

    @Test
    fun resetDuringFetchRejectsOldPageEvenIfTheNewTokenIsIdentical() = runBlocking {
        val old = CompletableDeferred<HomeFeed>()
        pager.reset("same")
        val request = async(start = CoroutineStart.UNDISPATCHED) {
            pager.next(false, describe) { Result.success(old.await()) }
        }
        assertNull(pager.next(false, describe) { error("duplicate fetch") })
        pager.reset("same")
        val fresh = CompletableDeferred<HomeFeed>()
        val replacement = async(start = CoroutineStart.UNDISPATCHED) {
            pager.next(false, describe) { Result.success(fresh.await()) }
        }
        old.complete(HomeFeed(emptyList(), "obsolete"))
        assertNull(request.await())
        assertSame(UiState.Loading, pager.state.value)
        val page = HomeFeed(listOf(shelf("New", "new")), null)
        fresh.complete(page)
        assertSame(page, replacement.await())
        assertNull(pager.state.value)
    }

    @Test
    fun cancelledLoadReleasesTheSpinnerWithoutConsumingTheToken() = runBlocking {
        pager.reset("first")
        val request = launch(start = CoroutineStart.UNDISPATCHED) {
            pager.next(false, describe) { awaitCancellation() }
        }
        request.cancelAndJoin()
        assertEquals(UiState.Success(1), pager.state.value)
        pager.next(false, describe) {
            assertEquals("first", it)
            Result.success(HomeFeed(emptyList(), "  "))
        }
        assertNull(pager.state.value)
    }

    @Test
    fun discardedTitleCannotHideAnUnrelatedShelfWithSimilarContents() {
        val shown = listOf(shelf("Songs", "one"))
        val replacement = shelf("More", "two")
        val incoming = listOf(shelf(" SONGS ", "two"), HomeShelf("More", emptyList()), replacement)
        assertEquals(listOf(replacement), incoming.newHomeShelves(shown))
    }
}
