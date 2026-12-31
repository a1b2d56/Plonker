package com.music.bitchord.data

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.TIDAL_PENDING_PREFIX
import com.music.bitchord.data.spotify.LocalPlaylistStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistBatchTest {
    private fun track(id: String) = Song(id, "Title", "Artist", null, setVideoId = "source-row")
    private fun file(id: String) = track(id).copy(localUri = "content://media/$id")

    @Test
    fun importedDestinationsKeepOldRepeatsAndAppendOnlyMissingSongsInOrder() {
        val before = LocalPlaylistStore.playlists.value
        try {
            val first = LocalPlaylistStore.savePlaylist("First", listOf(track("a"), track("a")))
            val second = LocalPlaylistStore.savePlaylist("Second", listOf(track("b")))
            val ids = setOf(first.id, second.id, "deleted")
            val songs = listOf(track("a"), track("b"), track("b"), track("c"), track(TIDAL_PENDING_PREFIX + "1"))
            val changed = LocalPlaylistStore.addSongs(ids, songs)
            assertEquals(listOf("b", "c"), changed.getValue(first.id).map { it.videoId })
            assertEquals(listOf("a", "c"), changed.getValue(second.id).map { it.videoId })
            assertFalse("deleted" in changed)
            assertTrue(changed.values.flatten().all { it.setVideoId == null })
            assertEquals(listOf("a", "a", "b", "c"), LocalPlaylistStore.getPlaylist(first.id)!!.songs.map { it.videoId })
            assertTrue(LocalPlaylistStore.addSongs(ids, songs).values.all { it.isEmpty() })
        } finally {
            LocalPlaylistStore.replaceAll(before)
        }
    }

    @Test
    fun deviceBatchesDeduplicateByUriAndPrependToLikedOnly() {
        val before = OfflinePlaylists.playlists.value
        try {
            OfflinePlaylists.replaceAll(listOf(
                OfflinePlaylist(OfflinePlaylists.LIKED_ID, "Liked", listOf(file("a"))),
            ))
            val mix = OfflinePlaylists.create("Road", listOf(file("a"), file("bad").copy(localUri = " ")))
            val incoming = listOf(file("b"), file("b").copy(videoId = "alias"), file("c"), file("a"), track("web"))
            val ids = setOf(mix.id, OfflinePlaylists.LIKED_ID)
            val added = OfflinePlaylists.addSongs(ids, incoming)
            assertEquals(listOf("b", "c"), added.getValue(mix.id).map { it.videoId })
            assertNull(added.getValue(mix.id).first().setVideoId)
            assertEquals(listOf("a", "b", "c"), OfflinePlaylists.get(mix.browseId)!!.songs.map { it.videoId })
            assertEquals(listOf("b", "c", "a"), OfflinePlaylists.playlists.value.first().songs.map { it.videoId })
            assertTrue(OfflinePlaylists.addSongs(ids, incoming).values.all { it.isEmpty() })
            assertTrue(OfflinePlaylists.isLiked(file("c")))
        } finally {
            OfflinePlaylists.replaceAll(before)
        }
    }
}
