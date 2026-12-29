package com.music.bitchord.data

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.LocalPlaylistStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * What the two on-device playlist stores make of what they find on disk. The
 * rule both follow: a row that can't be read costs that row, never the rest.
 */
class PlaylistStoresTest {

    private fun song(id: String, title: String, album: String? = null) =
        Song(videoId = id, title = title, artist = "Artist", thumbnailUrl = null, albumName = album)

    // ---- Imported (local) playlists ----------------------------------------

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun playlistWriterSkipsInitialLoadAndKeepsTheLatestRevisionOfRapidEdits() = runTest {
        val loaded = listOf("first")
        val playlists = MutableStateFlow(loaded)
        val saved = mutableListOf<List<String>>()
        backgroundScope.persistPlaylistChanges(playlists) { saved.add(it) }
        playlists.value = listOf("edited immediately")
        assertEquals(0, saved.size)
        runCurrent()
        assertEquals(listOf(listOf("edited immediately")), saved)
        repeat(50) { playlists.value = listOf("edit $it") }
        runCurrent()
        assertEquals(listOf("edit 49"), saved.last())
        assertEquals(2, saved.size)
        playlists.value = loaded
        runCurrent()
        assertEquals(loaded, saved.last())
    }

    @Test
    fun `local playlists come back as they were saved`() {
        val saved = listOf(
            LocalPlaylist("sp_local_2", "Second", listOf(song("b", "B", album = "Album"))),
            LocalPlaylist("sp_local_1", "First", listOf(song("a", "A"), song("c", "C"))),
        )
        assertEquals(saved, LocalPlaylistStore.parse(LocalPlaylistStore.encode(saved)))
    }

    @Test
    fun `one unreadable local playlist does not take the others with it`() {
        val raw = """
            [{"id":"sp_local_1","title":"Kept","songs":[{"videoId":"a","title":"A","artist":"Artist"}]},
             {"title":"No id","songs":[]},
             "not a playlist",
             {"id":"sp_local_3","title":"Also kept","songs":[]}]
        """.trimIndent()
        val parsed = LocalPlaylistStore.parse(raw)
        assertEquals(listOf("sp_local_1", "sp_local_3"), parsed?.map { it.id })
        assertEquals(listOf("a"), parsed?.first()?.songs?.map { it.videoId })
    }

    @Test
    fun `a local playlist with no song list is an empty playlist`() {
        val parsed = LocalPlaylistStore.parse("""[{"id":"sp_local_1","title":"Empty"}]""")
        assertEquals(emptyList<Song>(), parsed?.single()?.songs)
    }

    @Test
    fun `an optional field an old build wrote as the text null is absent`() {
        val raw = """[{"id":"x","title":"T","songs":[
            {"videoId":"a","title":"A","artist":"B","albumName":"null","artistId":null,"thumbnailUrl":""}]}]"""
        val song = LocalPlaylistStore.parse(raw)!!.single().songs.single()
        assertNull(song.albumName)
        assertNull(song.artistId)
        assertNull(song.thumbnailUrl)
    }

    @Test
    fun `a document that is not a list at all is reported, not read as empty`() {
        assertNull(LocalPlaylistStore.parse("{\"id\":\"x\"}"))
        assertNull(LocalPlaylistStore.parse("[{\"id\":"))
        assertNotNull(LocalPlaylistStore.parse("[]"))
    }

    @Test
    fun `m3u songs parse with artist, title, duration and youtube links`() {
        val m3u = """
            #EXTM3U
            #PLAYLIST:My Test Playlist
            #EXTINF:210,Kavinsky - Nightcall
            https://music.youtube.com/watch?v=MV_3Dpw-BRY
            #EXTINF:180,Midnight Club FM - Round About Midnight
            https://youtu.be/abc123xyz
            #EXTINF:60,Local Song
            /storage/emulated/0/Music/song.flac
        """.trimIndent()
        val songs = LocalPlaylistStore.parseM3uSongs(m3u)
        assertEquals(3, songs.size)
        assertEquals("MV_3Dpw-BRY", songs[0].videoId)
        assertEquals("Nightcall", songs[0].title)
        assertEquals("Kavinsky", songs[0].artist)
        assertEquals("3:30", songs[0].durationText)

        assertEquals("abc123xyz", songs[1].videoId)
        assertEquals("Round About Midnight", songs[1].title)
        assertEquals("Midnight Club FM", songs[1].artist)
        assertEquals("3:00", songs[1].durationText)

        assertEquals("/storage/emulated/0/Music/song.flac", songs[2].videoId)
        assertEquals("Local Song", songs[2].title)
        assertEquals("1:00", songs[2].durationText)
    }

    // ---- Offline playlists -------------------------------------------------

    @Test
    fun badOptionalFileMetadataCannotDropALikedPlaylist() {
        val raw = """
            [{"id":"liked","title":"Liked","songs":[
                {"localUri":"content://media/1","added":null,"modified":"bad","track":"1/9"},
                {"localUri":"content://media/2","added":"123","modified":321,"track":2}]}]
        """.trimIndent()
        val songs = OfflinePlaylists.parse(raw, restoring = true)!!.single().songs
        assertEquals(2, songs.size)
        assertNull(songs.first().localDateAddedSeconds)
        assertNull(songs.first().localDateModifiedSeconds)
        assertNull(songs.first().trackNumber)
        assertEquals(123L, songs.last().localDateAddedSeconds)
        assertEquals(321L, songs.last().localDateModifiedSeconds)
        assertEquals(2, songs.last().trackNumber)
    }

    @Test
    fun startupSalvagesPlayableRowsButRestoringCannotReplaceCollectionsWithPartialData() {
        val raw = """
            [{"id":"p1","title":"Mix","songs":[{"videoId":"v","localUri":"content://media/1"},{}]}]
        """.trimIndent()
        assertEquals("v", OfflinePlaylists.parse(raw)!!.single().songs.single().videoId)
        assertEquals("v", LocalPlaylistStore.parse(raw)!!.single().songs.single().videoId)
        val row = """{"id":"p1","title":"Mix","songs":[]}"""
        for (invalid in listOf(raw, "[$row,$row]", "[$row,42]", "[$row] extra",
            """[{"id":"p1","title":"Mix","songs":false}]""")) {
            assertNull(OfflinePlaylists.parse(invalid, restoring = true))
            assertNull(LocalPlaylistStore.parse(invalid, restoring = true))
        }
        assertEquals("Mix", LocalPlaylistStore.parse("[$row]", restoring = true)!!.single().title)
        assertEquals("Mix", OfflinePlaylists.parse("[$row]", restoring = true)!!.single().title)
    }

    @Test
    fun rapidCreationsKeepIndependentPlaylistIdsAndEdits() {
        val before = OfflinePlaylists.playlists.value
        try {
            val created = List(20) { OfflinePlaylists.create("Mix") }
            assertEquals(20, created.map { it.id }.toSet().size)
            OfflinePlaylists.delete(created.first().browseId)
            assertEquals(created.last(), OfflinePlaylists.get(created.last().browseId))
            assertEquals(before.size + 19, OfflinePlaylists.playlists.value.size)
        } finally {
            OfflinePlaylists.replaceAll(before)
        }
    }

    @Test
    fun `one unreadable offline playlist does not take Liked with it`() {
        val raw = """
            [{"id":"liked","title":"Liked","songs":[
                {"videoId":"v","title":"A","artist":"B","localUri":"content://media/1"},
                {"title":"no file"},
                7]},
             {"title":"No id","songs":[]},
             {"id":"p1","title":"Mine"}]
        """.trimIndent()
        val parsed = OfflinePlaylists.parse(raw)
        assertEquals(listOf("liked", "p1"), parsed?.map { it.id })
        assertEquals(listOf("content://media/1"), parsed?.first()?.songs?.map { it.localUri })
        assertEquals(emptyList<Song>(), parsed?.last()?.songs)
    }

    @Test
    fun `offline playlists that are not a list at all are reported, not read as empty`() {
        assertNull(OfflinePlaylists.parse("not json"))
        assertNotNull(OfflinePlaylists.parse("[]"))
    }
}
