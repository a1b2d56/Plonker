package com.music.bitchord.ui

import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.settings.SongSort
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.ui.screens.indexedForDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PlaylistPageTest {
    private val first = Song("a", "Track", "One", "cover A")
    private val other = Song("b", "Other", "Two", "cover B")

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
