package com.music.bitchord

import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.settings.SongSort
import com.music.bitchord.ui.screens.DetailPlaybackOrder
import com.music.bitchord.ui.screens.detailPlayback
import com.music.bitchord.ui.screens.detailPlaybackOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailPlaybackTest {
    private val first = Song("song", "Café", "Artist", null, setVideoId = "one")
    private val second = first.copy(setVideoId = "two")
    private val other = Song("other", "Elsewhere", "Guest", null)
    private val page = DetailPage(
        browseId = "VL1",
        title = "Mix",
        subtitle = "",
        thumbnailUrl = null,
        songs = UiState.Success(listOf(other, first, second)),
        type = BrowseType.PLAYLIST,
        continuation = "next",
    )

    @Test
    fun aFilteredPlaylistOnlyPlaysTheMatchingRows() {
        val visible = listOf(first, second)
        val order = detailPlaybackOrder(page.type, SongSort.DEFAULT, "cafe", false)
        val plan = detailPlayback(visible, 1, order, false, false) { error("Requested the unfiltered page") }!!
        assertSame(visible, plan.songs)
        assertEquals(1, plan.startIndex)
        assertFalse(plan.bounded)
        assertNull(plan.continuation)
    }

    @Test
    fun sortedReleasesFoldersAndArtistHighlightsUseTheDisplayedOrder() {
        val visible = listOf(second, first, other)
        val orders = listOf(
            detailPlaybackOrder(BrowseType.ALBUM, SongSort.TITLE_ASC, "", false),
            detailPlaybackOrder(page.type, SongSort.DATE_ADDED_DESC, "", false),
            detailPlaybackOrder(page.type, SongSort.DEFAULT, "", true),
            detailPlaybackOrder(BrowseType.ARTIST, SongSort.DEFAULT, "", false),
        )
        for (order in orders) {
            val plan = detailPlayback(visible, 0, order, false, false) { error("Unexpected refresh") }!!
            assertSame(visible, plan.songs)
            assertEquals(0, plan.startIndex)
            assertNull(plan.continuation)
        }
    }

    @Test
    fun unfilteredReleaseFindsTheTappedSlotAfterARefreshAndUsesItsNewToken() {
        val order = detailPlaybackOrder(page.type, SongSort.DEFAULT, "   ", false)
        val plan = detailPlayback(listOf(first, second), 1, order, false, false) { page }!!
        assertEquals(listOf(other, first, second), plan.songs)
        assertEquals(2, plan.startIndex)
        assertTrue(plan.bounded)
        assertEquals("next", plan.continuation)
    }

    @Test
    fun completedAlbumsDoNotReuseExpiredTokensOrReintroduceHiddenSongs() {
        val latest = page.copy(
            type = BrowseType.ALBUM,
            songs = UiState.Success(listOf(other.copy(isExplicit = true), first, second)),
            continuation = null,
        )
        val order = detailPlaybackOrder(latest.type, SongSort.DEFAULT, "", false)
        val plan = detailPlayback(listOf(first), 0, order, false, true) { latest }!!
        assertEquals(listOf(first, second), plan.songs)
        assertNull(plan.continuation)
    }

    @Test
    fun castAndARefreshThatLostTheTapKeepTheOriginalSelection() {
        val visible = listOf(first, other)
        val order = DetailPlaybackOrder.PAGE
        val cast = detailPlayback(visible, 1, order, true, false) { error("Cast must keep visible rows") }!!
        val removed = detailPlayback(visible, 1, order, false, false) {
            page.copy(songs = UiState.Success(listOf(first, second)))
        }!!
        assertSame(visible, cast.songs)
        assertEquals(cast, removed)
        assertEquals(1, removed.startIndex)
        assertNull(removed.continuation)
        assertNull(detailPlayback(visible, 2, order, false, false) { error("Invalid tap") })
    }
}
