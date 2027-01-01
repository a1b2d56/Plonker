package com.music.bitchord.recognition

import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.youtubeTrackId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecognitionPlaybackTest {
    private val entry = RecognitionHistoryEntry(
        trackKey = "shazam:42",
        title = "Northern Lights",
        artist = "Luna",
        album = "Atlas",
        artworkUrl = "https://img.example/cover.jpg",
        recognizedAt = 1,
    )
    private val id = "abc-DEF_123"

    @Test
    fun acceptsOnlyTrackLinksAndStripsUnrelatedParameters() {
        assertEquals(id, youtubeTrackId("https://music.youtube.com/watch?list=abc&v=$id&feature=share"))
        assertEquals(id, youtubeTrackId("https://youtu.be/$id?si=xyz"))
        assertEquals(id, youtubeTrackId("https://www.youtube.com/shorts/$id#start"))
        assertNull(youtubeTrackId("https://example.org/watch?v=$id"))
        assertNull(youtubeTrackId("https://youtube.com/playlist?list=$id"))
        assertNull(youtubeTrackId("https://youtu.be/short"))
    }

    @Test
    fun linkedTracksAndOlderRowsWithTrailingParametersPlayWithoutSearching() = runBlocking {
        for (link in listOf(id, "$id&list=wrong", "$id#start", "https://youtu.be/$id")) {
            val song = entry.copy(videoId = link).resolveSong { error("Unexpected search") }!!
            assertEquals(id, song.videoId)
            assertEquals(entry.album, song.albumName)
            assertEquals(entry.artworkUrl, song.thumbnailUrl)
        }
    }

    @Test
    fun aWrongArtistOrDifferentRecordingDoesNotWinByBeingFirst() = runBlocking {
        val right = Song(id, entry.title, entry.artist, null)
        val wrong = listOf(
            SearchResult.TopTrack(right.copy(videoId = "a", artist = "Somebody Else")),
            SearchResult.Track(right.copy(videoId = "b", title = "Northern Lights (Live)")),
        )
        assertNull(entry.resolveSong { wrong })
        assertEquals(right, entry.copy(videoId = " ").resolveSong { query ->
            assertEquals("Northern Lights Luna", query)
            wrong + SearchResult.Track(right)
        })
    }

    @Test
    fun anEmptyIdentificationDoesNotTriggerANetworkLookup() = runBlocking {
        assertNull(entry.copy(title = " ").resolveSong { error("Unexpected search") })
    }
}
