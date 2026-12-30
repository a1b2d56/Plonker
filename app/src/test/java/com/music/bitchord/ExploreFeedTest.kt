package com.music.bitchord

import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.UiState
import com.music.bitchord.ui.ExploreFeed
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreFeedTest {
    private fun grid(vararg names: String) =
        listOf(MoodGenreSection("Moods", names.map { MoodGenre(it, "category", it) }))

    private fun ExploreFeed.items() = (state.value as UiState.Success).data.single().items

    @Test
    fun startsOnlyOnFirstObservationAndReloadsForTheNextListener() = runTest {
        var calls = 0
        val feed = ExploreFeed(backgroundScope, { Result.success(grid("visit ${++calls}")) }, { null }, { "error" })
        runCurrent()
        assertEquals(0, calls)
        val observer = backgroundScope.launch { feed.state.collect() }
        runCurrent()
        assertEquals("visit 1", feed.items().single().title)
        observer.cancel()
        runCurrent()
        val second = backgroundScope.launch { feed.state.collect() }
        runCurrent()
        assertEquals(1, calls)
        feed.reset()
        runCurrent()
        assertEquals("visit 2", feed.items().single().title)
        second.cancel()
        runCurrent()
        feed.reset()
        runCurrent()
        assertSame(UiState.Loading, feed.state.value)
        assertEquals(2, calls)
    }

    @Test
    fun refreshRetainsExistingArtworkByEndpointAndRetriesMissingCovers() = runTest {
        val requests = mutableListOf<String>()
        var response = Result.success(grid("Jazz", "Rock"))
        val feed = ExploreFeed(backgroundScope, { response }, { item ->
            requests.add(item.title)
            if (item.title == "Rock" && requests.size == 2) null else "cover/${item.title}"
        }, { "error" })
        feed.load()
        runCurrent()
        assertNull(feed.items()[1].thumbnailUrl)
        response = Result.success(grid("Rock", "Jazz", "Pop"))
        feed.refresh()
        assertEquals("cover/Jazz", feed.items()[1].thumbnailUrl)
        runCurrent()
        assertEquals(listOf("Jazz", "Rock", "Rock", "Pop"), requests)
        assertEquals(listOf("cover/Rock", "cover/Jazz", "cover/Pop"), feed.items().map { it.thumbnailUrl })
    }

    @Test
    fun emptyOrFailedRefreshKeepsAGoodGridButInitialFailureIsVisible() = runTest {
        var response: Result<List<MoodGenreSection>> = Result.failure(IllegalStateException())
        val feed = ExploreFeed(backgroundScope, { response }, { null }, { if (it == null) "empty" else "offline" })
        feed.load()
        runCurrent()
        assertEquals(UiState.Error("offline"), feed.state.value)
        response = Result.success(grid("A"))
        feed.refresh()
        runCurrent()
        val good = feed.state.value
        response = Result.success(emptyList())
        feed.refresh()
        assertSame(good, feed.state.value)
        response = Result.failure(IllegalStateException())
        feed.refresh()
        assertSame(good, feed.state.value)
    }

    @Test
    fun replacingTheGridCancelsOldWorkersBeforeStartingTheNextBatch() = runTest {
        var sections = grid("a", "b", "c", "d", "e", "f")
        val started = mutableListOf<String>()
        var active = 0
        var peak = 0
        val feed = ExploreFeed(backgroundScope, { Result.success(sections) }, { item ->
            started += item.title
            peak = maxOf(peak, ++active)
            try {
                if (item.title == "fresh") "cover" else awaitCancellation()
            } finally {
                active--
            }
        }, { "error" })
        feed.load()
        runCurrent()
        assertEquals(4, active)
        sections = grid("fresh")
        feed.refresh()
        runCurrent()
        assertEquals(4, peak)
        assertEquals(0, active)
        assertEquals(listOf("a", "b", "c", "d", "fresh"), started)
        assertEquals("cover", feed.items().single().thumbnailUrl)
    }

    @Test
    fun aLateCategoryResponseCannotReplaceANewerGrid() = runTest {
        val old = CompletableDeferred<List<MoodGenreSection>>()
        var requests = 0
        val feed = ExploreFeed(backgroundScope, {
            Result.success(if (++requests == 1) old.await() else grid("fresh"))
        }, { null }, { "error" })
        feed.load()
        runCurrent()
        feed.refresh()
        old.complete(grid("obsolete"))
        runCurrent()
        assertEquals("fresh", feed.items().single().title)
    }
}
