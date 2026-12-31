package com.music.bitchord.download

import com.music.bitchord.data.BlockedArtist
import com.music.bitchord.data.OfflinePlaylist
import com.music.bitchord.data.RecommendationFilter
import com.music.bitchord.data.model.AiChannelList
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.ShelfLayout
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.navigation.offlinePickFilter
import com.music.bitchord.ui.navigation.offlineShelves
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentDownloadsTest {
    private fun record(id: String, added: Long = 1) =
        SavedSongMetadata(id, "Title $id", "Artist", uri = "file:///$id", dateAddedSeconds = added)

    private fun List<SavedSongMetadata>.index() = associate { it.videoId to it.uri }

    @Test
    fun newestAvailableTracksFillTheShelfAndOnlyVisibleFilesAreProbed() {
        val entries = (1..100).map { record("$it", it.toLong()) }
        val extra = listOf(
            record("old", 104), record("", 103), record("deleted", 102),
            record("alias", 101).copy(uri = "file:///100"),
        )
        val current = (entries + extra).index() + ("old" to "file:///replacement")
        val probes = mutableListOf<String>()
        val songs = recentDownloads(entries + extra, current, null) {
            probes += it
            it != "file:///deleted"
        }
        assertEquals(listOf("alias") + (99 downTo 81).map { "$it" }, songs.map { it.videoId })
        assertEquals("file:///100", songs.first().localUri)
        assertEquals(21, probes.size)
        assertEquals(probes.size, probes.distinct().size)
    }

    @Test
    fun filteringOneAliasExcludesTheFileBeforeAnyIo() {
        val rows = listOf(
            record("video"), record("audio").copy(uri = "file:///video"),
            record("collab").copy(artists = listOf(DownloadArtist("Guest", "UCguest"))),
            record("ai").copy(artistId = "UCai"), record("explicit").copy(isExplicit = true),
            record("converted").copy(isVideoOrigin = true), record("legacy"),
        )
        val rules = RecommendationFilter.Rules(setOf("audio"), listOf(BlockedArtist("UCguest", "Blocked")))
        val allow = offlinePickFilter(true, true, AiChannelList.of(sequenceOf("UCai")), rules)
        val result = recentDownloads(rows, rows.index(), allow) {
            assertEquals("file:///legacy", it)
            true
        }
        assertEquals(listOf("legacy"), result.map { it.videoId })
        assertEquals(null, offlinePickFilter(false, false, null, null))
    }

    @Test
    fun replacementsAndRemovedFilesCannotResurfaceFromStaleMetadata() {
        val old = record("id")
        val fresh = old.copy(uri = "file:///new")
        fun read(row: SavedSongMetadata, index: Map<String, String>) =
            recentDownloads(listOf(row), index, null) { true }.map { it.localUri }
        assertEquals(listOf(old.uri), read(old, mapOf("id" to old.uri)))
        assertTrue(read(old, mapOf("id" to fresh.uri)).isEmpty())
        assertEquals(listOf(fresh.uri), read(fresh, mapOf("id" to fresh.uri)))
        assertTrue(read(fresh, emptyMap()).isEmpty())
    }

    @Test
    fun offlineHomeUsesLocalPlaylistIdsAndKeepsVisibleQueueOrder() {
        val tracks = listOf(record("b").toSong(), record("a").copy(thumbnailUrl = "cover").toSong())
        val liked = OfflinePlaylist("liked", "Liked", tracks)
        val empty = OfflinePlaylist("empty", "Empty", emptyList())
        val release = ShelfItem("Saved", "", null, null, "local:playlist:album")
        fun shelves(picks: List<Song>, local: List<OfflinePlaylist>, saved: List<ShelfItem>) =
            offlineShelves(picks, local, saved, "Picks", "Playlists", "On Device")
        assertTrue(shelves(emptyList(), listOf(empty), emptyList()).isEmpty())
        val home = shelves(tracks, listOf(liked, empty), listOf(release))
        assertEquals(listOf("Picks", "Playlists", "On Device"), home.map { it.title })
        assertEquals(ShelfLayout.LIST, home.first().layout)
        assertEquals(listOf("b", "a"), home.first().items.map { it.videoId })
        assertEquals(liked.browseId, home[1].items.single().browseId)
        assertEquals("cover", home[1].items.single().thumbnailUrl)
        assertEquals(release, home.last().items.single())
    }
}
