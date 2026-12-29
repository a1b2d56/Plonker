package com.music.bitchord

import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.settings.SongSort
import com.music.bitchord.ui.components.BrowseTarget
import com.music.bitchord.ui.screens.DetailPlaybackOrder
import com.music.bitchord.ui.screens.albumTrackNumber
import com.music.bitchord.ui.screens.artistSongColumns
import com.music.bitchord.ui.screens.detailPlayback
import com.music.bitchord.ui.screens.detailPlaybackOrder
import com.music.bitchord.ui.screens.indexedForDetail
import com.music.bitchord.ui.screens.sortedForDetail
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
    fun overflowActionsUseTheSameFilterAndOrderBeforeAndAfterPaging() {
        val rows = listOf(other, first.copy(isExplicit = true), second)
        val target = BrowseTarget(
            "VL1", "Mix", "", type = BrowseType.PLAYLIST, songs = rows, songSort = SongSort.TITLE_ASC,
        )
        val expected = target.actionSongs(target.songs, hideExplicit = true)
        assertEquals(listOf("two", null), expected.map { it.setVideoId })
        assertEquals(expected, target.copy(songs = emptyList()).actionSongs(rows, hideExplicit = true))
        assertEquals(3, target.actionSongs(rows, hideExplicit = false).size)
        assertTrue(target.actionSongs(listOf(rows[1]), hideExplicit = true).isEmpty())
        assertTrue(expected.all { it.playbackSourceId == "VL1" && it.albumName == null })
    }

    @Test
    fun menuPreservesDeviceFilesAndOnlyFillsAbsentAlbumNames() {
        val rows = listOf(first.copy(isExplicit = true), other.copy(albumName = "Original"))
        val target = BrowseTarget("local:all", "Collection", "", type = BrowseType.ALBUM)
        assertEquals(listOf("Collection", "Original"), target.actionSongs(rows, true).map { it.albumName })
        assertEquals(2, target.copy(browseId = null).actionSongs(rows, true).size)
    }

    @Test
    fun topSongsStartAtTheTappedOccurrenceAcrossArtistColumns() {
        val top = listOf(first, other, second, other, first)
        val columns = top.artistSongColumns()
        val tap = columns[1].single()
        assertSame(first, tap.value)
        val plan = detailPlayback(top, tap.index, DetailPlaybackOrder.VISIBLE, false, false) {
            error("Top songs already contain the playback list")
        }!!
        assertEquals(4, plan.startIndex)
        assertTrue(emptyList<Song>().artistSongColumns().isEmpty())
    }

    @Test
    fun repeatedTracksKeepOriginalAlbumNumbersThroughSortAndFilter() {
        val album = listOf(first, other, first)
        val sorted = album.indexedForDetail(SongSort.DATE_ADDED_DESC)
        val matches = sorted.filter { it.value.videoId == first.videoId }
        assertEquals(listOf(3, 1), matches.map { it.albumTrackNumber(false) })
        val tagged = first.copy(trackNumber = 8)
        assertEquals(8, IndexedValue(2, tagged).albumTrackNumber(true))
        assertEquals(3, IndexedValue(2, tagged).albumTrackNumber(false))
    }

    @Test
    fun detailRowsAndTheMenuAgreeForEverySort() {
        val songs = listOf(other, first, second)
        for (sort in SongSort.entries) {
            val entries = songs.indexedForDetail(sort)
            assertEquals(songs.sortedForDetail(sort), entries.map { it.value })
            for (entry in entries) assertSame(songs[entry.index], entry.value)
        }
        assertEquals(listOf(1, 2, 0), songs.indexedForDetail(SongSort.TITLE_ASC).map { it.index })
    }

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
