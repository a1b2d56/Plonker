package com.music.bitchord.ui

import com.music.bitchord.data.OfflinePlaylist
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.LocalPlaylistStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistDestinationsTest {
    private val a = Song("a", "A", "Artist", null)
    private val b = a.copy(videoId = "b")
    private val file = a.copy(videoId = "content://media/35", localUri = "content://media/35")
    private val second = file.copy(videoId = "file:///disc.mp3", localUri = "file:///disc.mp3")
    private val playlist = UserPlaylist("same", "Playlist", "", null)

    @Test
    fun separatesFilesFromLibraryAndPreservesRelativeQueueOrder() {
        val picked = PlaylistSelection.from(listOf(file, b, second, file, a, b))!!
        assertTrue(picked.mixed)
        assertEquals(listOf(b, a), picked.library)
        assertEquals(listOf(file, second), picked.files)
        assertTrue(PlaylistSelection.from(listOf(file, second))!!.startOnDevice)
        assertTrue(PlaylistSelection.create(device = true).creating)
    }

    @Test
    fun downloadedSongsKeepCatalogueIdentityUntilUsingTheDeviceCopyOffline() {
        val cached = a.copy(localUri = file.localUri)
        assertEquals(listOf(cached), PlaylistSelection.from(listOf(cached))!!.library)
        assertEquals(listOf(cached), PlaylistSelection.from(listOf(cached, file), offline = true)!!.files)
    }

    @Test
    fun privateLocationsAndPlaceholderIdsNeverEnterTheAccountWriter() {
        val invalid = listOf("content://media/99", "webdav:https://host/music", "https://host/private",
            "file:///music", "tidal_pending:23", "sp-miss:3", "  ", "/storage/shared/file").map { a.copy(videoId = it) }
        assertNull(PlaylistSelection.from(invalid))
        assertEquals(listOf(a), PlaylistSelection.from(invalid + a)!!.library)
    }

    @Test
    fun duplicateRowsInTheSameDestinationOnlyCountOnce() {
        val selection = PlaylistSelection.from(listOf(a, b, file))!!
        assertEquals(1, selection.presentIn(listOf(a, a), device = false))
        assertEquals(1, selection.presentIn(listOf(file.copy(videoId = "other")), device = true))
        assertTrue(selection.canAddTo(PlaylistDestination(PlaylistStore.IMPORTED, playlist, 1)))
        assertFalse(selection.canAddTo(PlaylistDestination(PlaylistStore.FILES, playlist, 1)))
    }

    @Test
    fun saveAcrossThreeStoresWithIdenticalIdsAndReportDeletedDestinations() = runBlocking {
        val previousLists = LocalPlaylistStore.playlists.value
        val previousFiles = OfflinePlaylists.playlists.value
        try {
            LocalPlaylistStore.replaceAll(listOf(LocalPlaylist("same", "Imported", listOf(a))))
            OfflinePlaylists.replaceAll(listOf(OfflinePlaylist("same", "Device", emptyList())))
            val selected = PlaylistSelection.from(listOf(a, file, b))!!
            val choices = PlaylistStore.entries.map { PlaylistDestination(it, playlist) }
            val deleted = PlaylistDestination(PlaylistStore.IMPORTED, playlist.copy(playlistId = "gone"))
            val calls = mutableListOf<List<Song>>()
            val result = selected.addTo(choices + choices + deleted) { _, songs ->
                calls.add(songs)
                PlaylistAdditions(songs, failed = false)
            }
            assertEquals(listOf(listOf(a, b)), calls)
            assertEquals(listOf(a, b), LocalPlaylistStore.getPlaylist("same")!!.songs)
            assertEquals(listOf(file), OfflinePlaylists.get(OfflinePlaylists.PREFIX + "same")!!.songs)
            assertEquals(3, result.playlists)
            assertEquals(3, result.tracks)
            assertEquals(1, result.failed)
            val repeat = selected.addTo(choices.filterNot { it.store == PlaylistStore.ACCOUNT }) { _, _ ->
                error("Local changes must not call YouTube")
            }
            assertEquals(2, repeat.alreadyThere)
        } finally {
            LocalPlaylistStore.replaceAll(previousLists)
            OfflinePlaylists.replaceAll(previousFiles)
        }
    }
}
