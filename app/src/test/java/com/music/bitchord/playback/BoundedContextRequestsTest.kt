package com.music.bitchord.playback

import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.ui.withPlaybackSnapshot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoundedContextRequestsTest {

    @After
    fun tearDown() {
        BoundedContextRequests.clear()
    }

    @Test
    fun `take consumes only the matching newest token and keeps snapshot`() {
        val first = request("first")
        val staleToken = BoundedContextRequests.put(first)
        val newestToken = BoundedContextRequests.put(request("newest"))

        assertNull(BoundedContextRequests.take(staleToken))
        val taken = BoundedContextRequests.take(newestToken)

        assertEquals("newest", taken?.songs?.single()?.videoId)
        assertEquals(newestToken, taken?.handoffToken)
        assertEquals("newest", BoundedContextRequests.snapshot.value?.songs?.single()?.videoId)
        assertNull(BoundedContextRequests.take(newestToken))
    }

    @Test
    fun aFixedQueueNeverTakesOverPageLoading() {
        val token = BoundedContextRequests.put(request("one"))
        val taken = requireNotNull(BoundedContextRequests.take(token))
        assertFalse(taken.followsPage)
        assertTrue(BoundedContextRequests.publish(taken, listOf(song("one")), null))
        assertFalse(requireNotNull(BoundedContextRequests.snapshot.value).request.followsPage)
    }

    @Test
    fun pageCanCatchUpAcrossSeveralServiceEmissionsWithoutReplacingItsOwnMetadata() {
        val first = song("one")
        val second = song("two")
        val third = song("three")
        val page = DetailPage(
            "VLrelease", "Release", "", "art", UiState.Success(listOf(first)),
            type = BrowseType.PLAYLIST, continuation = "second",
        )
        val token = BoundedContextRequests.put(request("one", "second"))
        assertNull(listOf(page).withPlaybackSnapshot(requireNotNull(BoundedContextRequests.snapshot.value)))
        val taken = requireNotNull(BoundedContextRequests.take(token))
        BoundedContextRequests.publish(taken, listOf(first, second), "third")
        BoundedContextRequests.publish(taken, listOf(first, second, third), null)
        val snapshot = requireNotNull(BoundedContextRequests.snapshot.value)
        val partial = page.copy(songs = UiState.Success(listOf(first, second)), continuation = "third")
        val pages = requireNotNull(listOf(page, partial).withPlaybackSnapshot(snapshot))
        for (updated in pages) {
            val rows = (updated.songs as UiState.Success).data
            assertEquals(listOf("one", "two", "three"), rows.map { it.videoId })
            assertEquals("art", rows.last().thumbnailUrl)
            assertEquals(first, rows.first())
            assertNull(updated.continuation)
        }
    }

    @Test
    fun oldQueueDoesNotRestoreRemovedRowsOrRewindAReopenedPlaylist() {
        val first = song("same").copy(setVideoId = "first")
        val last = first.copy(setVideoId = "last")
        val rows = listOf(first, last)
        val page = DetailPage(
            "VLrelease", "Release", "", null, UiState.Success(rows),
            type = BrowseType.PLAYLIST, continuation = "next",
        )
        val token = BoundedContextRequests.put(request("same", "next").copy(songs = rows))
        val taken = requireNotNull(BoundedContextRequests.take(token))
        BoundedContextRequests.publish(taken, rows + song("more"), null)
        val snapshot = requireNotNull(BoundedContextRequests.snapshot.value)
        for (edited in listOf(
            page.copy(songs = UiState.Success(listOf(first))),
            page.copy(songs = UiState.Success(rows.reversed())),
            page.copy(continuation = "new-listing"),
            page.copy(continuation = null),
        )) {
            assertNull(listOf(edited).withPlaybackSnapshot(snapshot))
        }
    }

    @Test
    fun theFinalContinuationStillUpdatesThePage() {
        val token = BoundedContextRequests.put(request("one", continuation = "last"))
        val taken = requireNotNull(BoundedContextRequests.take(token))
        assertTrue(BoundedContextRequests.publish(taken, listOf(song("one"), song("two")), null))
        val snapshot = requireNotNull(BoundedContextRequests.snapshot.value)
        assertNull(snapshot.continuationToken)
        assertTrue(snapshot.request.followsPage)
    }

    @Test
    fun `publish grows the process snapshot and rejects a stale handoff`() {
        val token = BoundedContextRequests.put(request("one", continuation = "next"))
        val taken = requireNotNull(BoundedContextRequests.take(token))
        val second = song("two")

        assertTrue(BoundedContextRequests.publish(taken, listOf(song("one"), second), "last"))
        val snapshot = requireNotNull(BoundedContextRequests.snapshot.value)
        assertEquals(listOf("one", "two"), snapshot.songs.map(Song::videoId))
        assertEquals("last", snapshot.continuationToken)
        assertEquals(token, snapshot.request.handoffToken)

        assertFalse(BoundedContextRequests.publish("stale", listOf(second), null))
        assertEquals("last", BoundedContextRequests.snapshot.value?.continuationToken)
    }

    private fun request(id: String, continuation: String? = null) =
        BoundedContextRequests.Request(
            songs = listOf(song(id)),
            startIndex = 0,
            source = QueueSource("Release", PlaybackSourceType.BROWSE, "VLrelease"),
            continuationToken = continuation,
            shuffle = false,
        )

    private fun song(id: String) = Song(
        videoId = id,
        title = id,
        artist = "Artist",
        thumbnailUrl = null,
    )
}
