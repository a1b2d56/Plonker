package com.music.bitchord.data

import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.LocalPlaylistStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class LocalPlaylistTransferTest {
    private fun song(id: String, duration: String? = null) =
        Song(id, "Title", "Artist", null, durationText = duration)

    @Test
    fun m3uRoundTripKeepsPathsUrlsRepeatedTracksAndLongMixes() {
        val songs = listOf(
            song("/storage/emulated/0/Live set.flac", "1:02:33"),
            song("../Music/song.ogg", "62:10"),
            song("track.mp3", "90"),
            song("content://media/external/audio/104"),
            song("https://example.org/stream?id=some-track", "LIVE"),
            song("webdav:collection/tracks/song"),
            song("MV_3Dpw-BRY", "3:30"),
            song("MV_3Dpw-BRY", "3:30"),
        )
        val m3u = LocalPlaylistStore.encodeM3u(LocalPlaylist("id", "Mix", songs))
        assertTrue(m3u.contains("https://music.youtube.com/watch?v=MV_3Dpw-BRY"))
        val tracks = LocalPlaylistStore.parseM3uSongs(m3u)
        assertEquals(songs.map { it.videoId }, tracks.map { it.videoId })
        assertEquals(3_753_000L, tracks[0].durationMillis())
        assertEquals(3_730_000L, tracks[1].durationMillis())
        assertEquals(90_000L, tracks[2].durationMillis())
        assertNull(tracks[4].durationText)
    }

    @Test
    fun m3uUnderstandsSharedLinksAndDropsBadRowsWithTheirMetadata() {
        val tracks = LocalPlaylistStore.parseM3uSongs(
            "\uFEFF#EXTM3U\n" + """
                #EXTINF:12,Discard - Invalid
                https://music.youtube.com/watch?v=&list=PL
                https://m.youtube.com/watch?list=PL&v=abc_DEF-123&t=12#part
                https://youtu.be/abc_DEF-123#part
                https://www.youtube.com/shorts/short_12345?si=123
                https://youtube.com.example.org/watch?v=example
            """.trimIndent(),
        )
        assertEquals(
            listOf("abc_DEF-123", "abc_DEF-123", "short_12345", "https://youtube.com.example.org/watch?v=example"),
            tracks.map { it.videoId },
        )
        assertEquals("abc_DEF-123", tracks.first().title)
        assertEquals("", tracks.first().artist)
        assertNull(tracks.first().durationText)
    }

    @Test
    fun hlsSegmentsAndVariantsAreNotPlaylistTracks() {
        assertTrue(LocalPlaylistStore.parseM3uSongs("#EXTM3U\n#EXTINF:2,\npart.ts\n#EXT-X-ENDLIST").isEmpty())
        assertTrue(LocalPlaylistStore.parseM3uSongs("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=10\nlow.m3u8").isEmpty())
    }

    @Test
    fun multilineMetadataCannotInsertExtraRowsIntoAPlaylist() {
        val track = song("MV_3Dpw-BRY", "1:75").copy(artist = "A\rB", title = "Title\nsong.mp3")
        val m3u = LocalPlaylistStore.encodeM3u(LocalPlaylist("id", "Mix\r\nsecond.ogg", listOf(track)))
        val parsed = LocalPlaylistStore.parseM3uSongs(m3u).single()
        assertEquals(track.videoId, parsed.videoId)
        assertEquals("A B", parsed.artist)
        assertEquals("Title song.mp3", parsed.title)
        assertNull(parsed.durationText)
    }

    @Test
    fun importedPlaylistActionsUseTheExactLocalPageAndKeepOtherListsIntact() {
        val before = LocalPlaylistStore.playlists.value
        try {
            val tracks = listOf(song("track"))
            val playlist = LocalPlaylistStore.savePlaylist("Mix", tracks)
            val other = LocalPlaylistStore.savePlaylist("Mix", tracks)
            assertNull(LocalPlaylistStore.byBrowseId("VL" + playlist.id))
            assertNull(LocalPlaylistStore.byBrowseId("local:playlist:VL" + playlist.id))
            assertNull(LocalPlaylistStore.byBrowseId(playlist.id))
            LocalPlaylistStore.renamePlaylist(playlist.browseId, "  Road trip  ")
            LocalPlaylistStore.renamePlaylist(playlist.browseId, "  ")
            assertEquals(playlist.copy(title = "Road trip"), LocalPlaylistStore.byBrowseId(playlist.browseId))
            LocalPlaylistStore.deletePlaylist(playlist.browseId)
            assertNull(LocalPlaylistStore.byBrowseId(playlist.browseId))
            assertEquals(other, LocalPlaylistStore.getPlaylist(other.id))
        } finally {
            LocalPlaylistStore.replaceAll(before)
        }
    }

    @Test
    fun importedCreditsAndPlaybackFlagsSurviveReload() {
        val saved = listOf(LocalPlaylist("mix", "Mix", listOf(
            song("collab").copy(
                artists = listOf(ArtistRef("Lead", "channel"), ArtistRef("Guest")),
                isExplicit = true,
                isVideoOrigin = true,
            ),
            song("clean").copy(isExplicit = false),
            song("episode").copy(isPodcast = true),
            song("video").copy(isVideo = true, isVideoOrigin = true),
        )))
        assertEquals(saved, LocalPlaylistStore.parse(LocalPlaylistStore.encode(saved)))
    }

    @Test
    fun concurrentAdditionsKeepEveryDistinctSongOnce() {
        val before = LocalPlaylistStore.playlists.value
        val playlist = LocalPlaylistStore.savePlaylist("Mix", emptyList())
        val pool = Executors.newFixedThreadPool(4)
        val start = CountDownLatch(1)
        try {
            val tasks = List(80) { index ->
                pool.submit {
                    start.await()
                    LocalPlaylistStore.addSong(playlist.browseId, song("track-${index % 40}"))
                }
            }
            start.countDown()
            tasks.forEach { it.get(5, TimeUnit.SECONDS) }
            val ids = LocalPlaylistStore.getPlaylist(playlist.id)!!.songs.map { it.videoId }
            assertEquals(40, ids.size)
            assertEquals((0 until 40).map { "track-$it" }.toSet(), ids.toSet())
        } finally {
            pool.shutdownNow()
            LocalPlaylistStore.replaceAll(before)
        }
    }
}
