package com.music.bitchord.ui

import com.music.bitchord.data.YtMusicRepository.SongPage
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.settings.SongSort
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.ui.screens.indexedForDetail
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistPageTest {
    private val first = Song("a", "Track", "One", "cover A")
    private val other = Song("b", "Other", "Two", "cover B")

    @Test
    fun emptyAndRepeatedPagesAdvanceToLaterTracksAndClearTheLastToken() = runTest {
        var page = DetailPage("VL1", "Mix", "", "Cover", UiState.Success(listOf(first)), continuation = "two")
        val pages = mapOf(
            "two" to SongPage(listOf(first), "three", suggested = listOf(other)),
            "three" to SongPage(emptyList(), "four"),
            "four" to SongPage(listOf(other.copy(thumbnailUrl = null), first.copy(setVideoId = "again")), "last"),
            "last" to SongPage(emptyList(), null),
        )
        val complete = followDetailPages("two", { pages[it] }) { token, response ->
            page = requireNotNull(page.appendDetailPage(token, response, page.thumbnailUrl))
            true
        }
        assertTrue(complete)
        assertNull(page.continuation)
        assertTrue(page.suggestedSongs.isEmpty())
        val tracks = (page.songs as UiState.Success).data
        assertEquals(listOf("a", "b", "a"), tracks.map { it.videoId })
        assertEquals("Cover", tracks[1].thumbnailUrl)
    }

    @Test
    fun cyclesFailuresAndStalePagesCannotCompleteTheListing() = runTest {
        val requests = mutableListOf<String>()
        val complete = followDetailPages("one", {
            requests += it
            check(requests.size <= 2)
            SongPage(listOf(other), if (it == "one") "two" else "one")
        }) { _, _ -> true }
        assertFalse(complete)
        assertEquals(listOf("one", "two"), requests)
        assertFalse(followDetailPages("one", { null }) { _, _ -> error("no page") })
        assertFalse(followDetailPages(" ", { error("blank token") }) { _, _ -> true })
        val page = DetailPage("VL1", "Mix", "", null, UiState.Success(listOf(first)), continuation = "new")
        assertNull(page.appendDetailPage("old", SongPage(listOf(other), null), null))
    }

    @Test
    fun importKeepsTheFullOrderOnDeviceIfALaterBatchFails() = runTest {
        val before = LocalPlaylistStore.playlists.value
        val songs = (1..120).map { first.copy(videoId = "v$it") } + first.copy(videoId = "v1")
        try {
            val saved = savePlaylistImport("Mix", songs, true, create = { ids ->
                assertEquals(50, ids.size)
                Result.success("remote")
            }) { id, ids ->
                assertEquals("remote", id)
                if (ids.first() == "v51") Result.failure(IllegalStateException("offline"))
                else Result.success(emptyMap())
            }
            assertTrue(saved.partial)
            assertEquals(70, saved.onlineCount)
            assertEquals(121, saved.count)
            assertEquals(songs, LocalPlaylistStore.byBrowseId(saved.browseId)!!.songs)
        } finally {
            LocalPlaylistStore.replaceAll(before)
        }
    }

    @Test
    fun successfulImportReportsDistinctOnlineRowsWithoutSavingALocalCopy() = runTest {
        val songs = listOf(first, other, first)
        val saved = savePlaylistImport("Mix", songs, true, create = { ids ->
            assertEquals(listOf("a", "b"), ids)
            Result.success("remote")
        }) { _, _ -> error("unexpected batch") }
        assertNull(saved.local)
        assertFalse(saved.partial)
        assertEquals("VLremote", saved.browseId)
        assertEquals(2, saved.count)
    }

    @Test
    fun offlineImportPreservesDuplicatesWithoutAnyServiceCalls() = runTest {
        val before = LocalPlaylistStore.playlists.value
        val songs = listOf(first, other, first)
        try {
            val saved = savePlaylistImport("Mix", songs, false, create = { error("unexpected create") }) {
                _, _ -> error("unexpected append")
            }
            assertFalse(saved.partial)
            assertNull(saved.onlineId)
            assertEquals(songs, saved.local!!.songs)
        } finally {
            LocalPlaylistStore.replaceAll(before)
        }
    }

    @Test
    fun repeatDestinationsCountEachTrackOnceAndKeepPartialSuccessSeparateFromSkips() {
        val summary = PlaylistAddSummary()
        summary.record(PlaylistAdditions(listOf(first, other), failed = false))
        summary.record(PlaylistAdditions(listOf(first.copy(setVideoId = "new row")), failed = true))
        summary.record(PlaylistAdditions(emptyList(), failed = true))
        summary.record(PlaylistAdditions(emptyList(), failed = false))
        assertEquals(2, summary.tracks)
        assertEquals(2, summary.playlists)
        assertEquals(2, summary.failed)
        assertEquals(1, summary.alreadyThere)
    }

    @Test
    fun partialBatchFailureKeepsOnlyConfirmedRowsInOrderWithDestinationIds() = runTest {
        val tracks = (1..103).map { first.copy(videoId = "v$it", setVideoId = "old-$it") }
        val sent = mutableListOf<List<String>>()
        val result = addPlaylistBatches(tracks + tracks + first.copy(videoId = ""), setOf("v1")) { ids ->
            sent += ids
            if (sent.size == 2) Result.failure(IllegalStateException("offline"))
            else Result.success(ids.filterNot { it == "v103" }.associateWith { "new-$it" })
        }
        assertTrue(result.failed)
        assertEquals(listOf(50, 50, 2), sent.map { it.size })
        assertEquals((2..103).map { "v$it" }, sent.flatten())
        assertEquals(sent.first() + sent.last(), result.songs.map { it.videoId })
        assertEquals("new-v2", result.songs.first().setVideoId)
        assertNull(result.songs.last().setVideoId)
    }

    @Test
    fun fullyPresentTracksRequireNoRemoteEdit() = runTest {
        val result = addPlaylistBatches(listOf(first, first), setOf("a")) { error("Unexpected write") }
        assertFalse(result.failed)
        assertTrue(result.songs.isEmpty())
    }

    @Test
    fun additionsRemoveSuggestionsAndDoNotReplaceAnIncompleteOrFailedPage() {
        val page = DetailPage(
            "VL1", "Mix", "", "Cover", UiState.Success(listOf(first)),
            suggestedSongs = listOf(other, first.copy(videoId = "c")),
        )
        val song = other.copy(thumbnailUrl = null, setVideoId = "destination")
        val updated = page.withAddedPlaylistSongs(listOf(first, song, song), "Empty")
        assertEquals(listOf(first, song.copy(thumbnailUrl = "Cover")), (updated.songs as UiState.Success).data)
        assertEquals(listOf("c"), updated.suggestedSongs.map { it.videoId })
        for (unavailable in listOf(page.copy(songs = UiState.Loading), page.copy(songs = UiState.Error("Error")))) {
            assertSame(unavailable, unavailable.withAddedPlaylistSongs(listOf(song), "Empty"))
        }
    }

    @Test
    fun removalUsesTheHeldOccurrenceAfterSortAndFilterAndRejectsStaleActions() {
        val before = LocalPlaylistStore.playlists.value
        try {
            val saved = LocalPlaylistStore.savePlaylist("Mix", listOf(first, other, first))
            val held = saved.songs.indexedForDetail(SongSort.DATE_ADDED_DESC)
                .filter { it.value.title == "Track" }.first().value
            assertFalse(saved.containsRow(first.copy()))
            LocalPlaylistStore.removeRow(saved.browseId, held)
            LocalPlaylistStore.removeRow(saved.browseId, held)
            LocalPlaylistStore.removeRow(saved.browseId, first.copy())
            val remaining = LocalPlaylistStore.byBrowseId(saved.browseId)!!.songs
            assertEquals(listOf(first, other), remaining)
            assertSame(saved.songs.first(), remaining.first())
        } finally {
            LocalPlaylistStore.replaceAll(before)
        }
    }

    @Test
    fun editedPageUsesTheNewCoverCountAndRowsAndClearsAnEmptyPlaylist() {
        val before = LocalPlaylistStore.playlists.value
        try {
            val saved = LocalPlaylistStore.savePlaylist("Mix", listOf(first))
            val page = DetailPage(
                saved.browseId, saved.title, "1 track", first.thumbnailUrl, UiState.Success(saved.songs),
                type = BrowseType.PLAYLIST, suggestedSongs = listOf(other),
            )
            LocalPlaylistStore.addSong(saved.browseId, other)
            val updated = LocalPlaylistStore.byBrowseId(saved.browseId)!!
            val added = page.withImportedPlaylist(updated, "2 tracks", "Empty")
            assertEquals("2 tracks", added.subtitle)
            assertEquals(emptyList<Song>(), added.suggestedSongs)
            assertSame(updated.songs, (added.songs as UiState.Success).data)
            val removed = added.withImportedPlaylist(updated.copy(songs = updated.songs.drop(1)), "1 track", "Empty")
            assertEquals("cover B", removed.thumbnailUrl)
            val empty = removed.withImportedPlaylist(saved.copy(songs = emptyList()), "0 tracks", "Empty")
            assertNull(empty.thumbnailUrl)
            assertEquals("Empty", (empty.songs as UiState.Error).message)
            assertSame(page, page.withImportedPlaylist(saved.copy(id = "different"), "", ""))
        } finally {
            LocalPlaylistStore.replaceAll(before)
        }
    }
}
