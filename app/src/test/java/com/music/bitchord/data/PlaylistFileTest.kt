package com.music.bitchord.data

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.PlaylistFormat
import com.music.bitchord.data.spotify.parsePlaylistFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistFileTest {
    private val song = Song("abc_DEF-123", "A, \"B\"\nC", "Singer", null, "3:42", albumName = "Album", isExplicit = true)
    private fun parse(text: String, name: String? = "Mix.csv") = parsePlaylistFile(text, name, "Untitled")
    private fun csv(vararg songs: Song) = PlaylistFormat.CSV.encode(LocalPlaylist("id", "Mix", songs.toList()))

    @Test
    fun exportedCsvRoundTripsQuotedMultilineMetadataAndRepeatsWithoutSearch() {
        val file = parse("\uFEFF" + csv(song, song), "My.mix.csv")!!
        assertEquals("My.mix", file.title)
        assertTrue(file.searches.isEmpty())
        assertEquals(listOf(song, song), file.songs().map { it.copy(thumbnailUrl = null) })
    }

    @Test
    fun acceptsLastWaveAndSpotifyHeadersInAnyOrder() {
        val basic = parse("Track,Artist\r\nCloud,Voice\r\nTrack,Artist\r\nSnow,Star", null)!!
        assertEquals(listOf("Cloud", "Snow"), basic.searches.map { it.title })
        assertEquals("Untitled", basic.title)
        val spotify = parse("Track URI;Artist Name(s);Duration (ms);Track Name;Album Name;Explicit\n" +
            "spotify:track:1;Artist;193500;\"Song; Name\";Record;false")!!.searches.single()
        assertEquals("Song; Name", spotify.title)
        assertEquals("Artist", spotify.artist)
        assertEquals("Record", spotify.album)
        assertEquals(false, spotify.isExplicit)
        assertEquals(193, spotify.durationSec)
    }

    @Test
    fun mixedFileKeepsLinksInOrderAndCountsUnusableRowsAndMisses() {
        val file = parse(
            "Title\tArtist\tURL\nFirst\tArtist\t\nSecond\tA\thttps://youtu.be/abc_DEF-123?t=3\n" +
                "Missing\tB\thttps://other.example/watch?v=abc_DEF-123\nNo artist\t\t\n" +
                "End\tA\thttps://music.youtube.com/watch?list=PL&v=abc_DEF-123",
            "List.txt",
        )!!
        assertEquals(5, file.total)
        assertEquals(2, file.linkedCount)
        assertEquals(listOf("First", "Missing"), file.searches.map { it.title })
        assertEquals(listOf("Second", "End"), file.songs().map { it.title })
        val matches = listOf(song.copy(title = "Matched"), null)
        assertEquals(listOf("Matched", "Second", "End"), file.songs(matches).map { it.title })
    }

    @Test
    fun directIdsAreValidatedAndUntrustedLocationsAreNeverUsedAsIds() {
        val file = parse("Video ID,Time Added\nabc_DEF-123,2024\nnot_an_id,2023\nfile:///abc_DEF-123,2022")!!
        assertEquals("abc_DEF-123", file.songs().single().videoId)
        assertEquals(3, file.total)
        assertNull(parse("YouTube URL\nhttps://youtube.com.evil.test/watch?v=abc_DEF-123"))
        assertNull(parse("YouTube URL\nhttps://youtu.be/bad-id"))
    }

    @Test
    fun spreadsheetCellsAreEscapedWithoutLeakingLocalPathsOrPrivateUrls() {
        val dangerous = song.copy(title = "=1+2", artist = "+Artist", albumName = "'Record")
        val raw = csv(dangerous, song.copy(videoId = "https://host.example/private?token=secret"),
            song.copy(videoId = "content://media/music/private"))
        assertFalse(raw.contains("private"))
        assertTrue(raw.contains("\"'=1+2\",\"'+Artist\",\"''Record\""))
        assertEquals(dangerous, parse(raw)!!.songs().single().copy(thumbnailUrl = null))
    }

    @Test
    fun malformedBinaryOversizedAndUnrecognizedFilesAreRejected() {
        assertNull(parse("Track,Artist\n\"Unclosed,Field"))
        assertNull(parse("Track,Artist\n\"abc\"bad,Field"))
        assertNull(parse("Track,Artist\nA,\u0000B"))
        assertNull(parse("Track,Artist\n" + "x".repeat(5000) + ",Artist"))
        assertNull(parse("Track,Artist\n" + ",".repeat(200)))
        assertNull(parse("Track,Artist\n"))
        assertNull(parse("Name,Value\nA,B"))
        assertNull(parse("Plain text", "notes.txt"))
    }

    @Test
    fun excessiveRowCountsNeverSilentlyImportAPartialPlaylist() {
        assertNull(parse("Track,Artist\n" + "A,B\n".repeat(10_001)))
        assertNull(parse("#EXTM3U\n" + "a.mp3\n".repeat(10_001), "Large.m3u"))
    }

    @Test
    fun longMixesAndNumericSecondsUseTheSameTimeInBothFormats() {
        val playlist = LocalPlaylist(
            "mix", "Long", listOf(song.copy(durationText = "1:02:03"), song.copy(durationText = "91")),
        )
        for (format in PlaylistFormat.entries) {
            val imported = parse(format.encode(playlist), "List.${format.extension}")!!
            assertEquals(listOf("62:03", "1:31"), imported.songs().map { it.durationText })
        }
    }

    @Test
    fun ordinaryM3uUsesEmbeddedTitleOrFilenameAndSkipsNetworkSearch() {
        val embedded = parse("\uFEFF#EXTM3U\n#PLAYLIST:Road\n../song.flac", "Trip.m3u8")!!
        assertEquals("Road", embedded.title)
        assertTrue(embedded.searches.isEmpty())
        assertEquals("../song.flac", embedded.songs().single().videoId)
        assertEquals("Trip", parse("relative.mp3", "Trip.m3u")!!.title)
        assertNull(parse("#EXTM3U\n#EXT-X-TARGETDURATION:10\npart.ts", "Live.m3u8"))
    }
}
