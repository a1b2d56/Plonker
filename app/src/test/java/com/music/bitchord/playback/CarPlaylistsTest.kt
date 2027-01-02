package com.music.bitchord.playback

import com.music.bitchord.data.OfflinePlaylist
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CarPlaylistsTest {
    private val one = Song("a", "One", "Artist", null, localUri = "content://media/external/audio/media/7")
    private val two = Song("b", "Two", "Artist", null, localUri = "file:///music/b.flac")
    private val stream = one.copy(videoId = "stream", localUri = "https://example.org/file")
    private val liked = OfflinePlaylist(OfflinePlaylists.LIKED_ID, "Liked", listOf(one))
    private val list = OfflinePlaylist("test", "Drive", listOf(two, stream, one))
    private val cloud = ShelfItem("Online", "", null, null, "VL123")

    @Test
    fun localLikesAndPlaylistsKeepTheirOrderWithoutStreamingOrEmptyFolders() {
        val empty = OfflinePlaylist("empty", "Empty", emptyList())
        val online = OfflinePlaylist("online", "Streams", listOf(stream))
        val device = listOf(liked, empty, list, online).forCarBrowser()
        assertEquals(listOf(liked, list), device)
        assertEquals(listOf(two, one), list.deviceTracks())
    }

    @Test
    fun partialNamesAreBrowsableButCannotStartTheWrongPlaylistByVoice() {
        val night = list.copy(id = "night", title = "Night Drive")
        val playlists = listOf(list, night)
        assertEquals(playlists, playlists.matchingTitles("dri"))
        assertEquals(listOf(night), playlists.matchingTitles("dri night"))
        assertEquals(list, playlists.voicePlaylist("drive"))
        assertNull(playlists.voicePlaylist("Dri"))
        assertNull(playlists.voicePlaylist("..."))
        assertNull((playlists + list.copy(id = "duplicate")).voicePlaylist("Drive"))
    }

    @Test
    fun playlistNamesUseTheSameAccentAndPunctuationRulesAsSongs() {
        val morning = list.copy(title = "Café – Today’s Picks")
        assertEquals(morning, listOf(morning).voicePlaylist("Cafe Todays Picks"))
    }

    @Test
    fun playlistAndShuffleShortcutsKeepTheDeviceFolder() {
        val row = autoBrowseRowId("session", 1, one.videoId, list.browseId)
        val shuffle = autoShuffleId("session", list.browseId)
        assertEquals(list.browseId, carFolderId(parseAutoBrowseRowId(row)!!.parentId!!))
        assertEquals(list.browseId, carFolderId(parseAutoShuffleId(shuffle)!!.second!!))
    }

    @Test
    fun playingTheFolderSkipsRemovedFilesAndStopsAtFirstPlayableList() = runBlocking {
        val visited = mutableListOf<String>()
        val result = listOf(liked, list, list.copy(id = "later")).firstPlayableTracks { playlist ->
            visited += playlist.id
            playlist.deviceTracks().filterNot { it.videoId == one.videoId }
        }
        assertEquals(listOf(liked.id, list.id), visited)
        assertEquals(listOf(two), result)
        assertEquals(emptyList<Song>(), listOf(liked).firstPlayableTracks { emptyList() })
    }

    @Test
    fun accountSwitchOrSignOutCannotExposeTheCachedGrid() {
        val snapshot = CarPlaylistSnapshot("first", 17L, listOf(cloud))
        assertEquals(listOf(cloud), snapshot.forAccount("first")?.cards)
        assertNull(snapshot.forAccount("second"))
        assertNull(snapshot.forAccount(null))
    }

    @Test
    fun successfulRefreshCanClearTheLastCloudPlaylistWithoutDuplicatingLikes() {
        val snapshot = CarPlaylistSnapshot("first", 18L, listOf(
            cloud.copy(browseId = "VLLM"), cloud.copy(browseId = "LM"), cloud.copy(browseId = null),
        ))
        assertEquals(emptyList<ShelfItem>(), snapshot.forAccount("first")?.cards)
        assertEquals(18L, snapshot.loadedAt)
    }
}
