package com.music.bitchord

import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.MusicSearchIndex
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.musicSearchText
import com.music.bitchord.playback.QueueCoordinator
import com.music.bitchord.playback.QueueSource
import com.music.bitchord.playback.shuffleStartIndex
import com.music.bitchord.ui.components.MusicSearchResult
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class HistoryPlaybackTest {
    private val history = listOf(
        Song("new", "Café", "Bloom", null, albumName = "Sky"),
        Song("other", "Café", "Bloom", null, albumName = "Sea"),
        Song("old", "Café", "Rain", null, artists = listOf(ArtistRef("Bloom")), albumName = "Sky"),
    )
    private val index = MusicSearchIndex(history, Song::musicSearchText)
    private fun search(query: String) = MusicSearchResult(query, index.matching(query))

    @Test
    fun resultsCanStayVisibleWhileOnlyTheLatestFilterCanStartPlayback() {
        val previous = search("cafe")
        assertEquals(history, previous.rows)
        assertNull(previous.rowsFor("cafe sky"))
        assertNull(previous.rowsFor(""))
        assertSame(history, search("").rowsFor("   "))
        assertNull(shuffleStartIndex(search("unknown").rows))
    }

    @Test
    fun tapsAndShuffleKeepHistoryOrderAndSourceAndExcludeNonMatches() {
        val query = "sky cafe bloom"
        val songs = search(query).rowsFor(query)!!
        assertEquals(listOf("new", "old"), songs.map { it.videoId })
        val source = QueueSource("History", PlaybackSourceType.HISTORY)
        for (start in listOf(0, 1, shuffleStartIndex(songs, Random(3))!!)) {
            val queue = QueueCoordinator.buildContextQueue(emptyList(), -1, songs, start, source)
            assertEquals(songs.map { it.videoId }, queue.timeline.map { it.videoId })
            assertEquals(songs[start].videoId, queue.timeline[queue.startIndex].videoId)
            queue.timeline.forEach { assertEquals(PlaybackSourceType.HISTORY, it.playbackSourceType) }
        }
    }
}
