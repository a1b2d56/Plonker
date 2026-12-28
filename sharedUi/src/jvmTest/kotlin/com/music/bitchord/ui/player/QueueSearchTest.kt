package com.music.bitchord.ui.player

import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.MusicSearchIndex
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.musicSearchText
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueSearchTest {
    private val repeated = Song("id", "Café Moon", "Mira", null, albumName = "Night Sky")
    private val songs = listOf(
        Song("old", "Yesterday", "Mira", null),
        Song("playing", "Today", "Player", null),
        repeated.copy(queueTier = QueueTier.USER_QUEUE),
        Song("jp", "東京", "Artist", null, artists = listOf(ArtistRef("Guest"))),
        repeated.copy(queueTier = QueueTier.AUTOPLAY),
    )

    private fun QueueTracks.index() = MusicSearchIndex(searchRows()) { it.song.musicSearchText() }

    private fun search(query: String, history: Boolean = false) =
        splitQueue(songs, 1, history).index().matching(query)

    @Test
    fun searchCombinesTitleAlbumAndArtistAndKeepsDuplicatePositions() {
        val matches = search("  SKY   mira cafe  ")
        assertEquals(listOf(2, 4), matches.map { it.timelineIndex })
        assertEquals(2, matches.map { it.key }.distinct().size)
    }

    @Test
    fun creditedArtistsAndNonLatinTitlesAreSearchable() {
        assertEquals(3, search("Guest 東京").single().timelineIndex)
        assertTrue(search("Guest missing").isEmpty())
    }

    @Test
    fun searchFindsTitlesWithAndWithoutTypographicPunctuation() {
        val track = repeated.copy(title = "L’été à Paris", artist = "Jean-Luc")
        val index = splitQueue(listOf(songs[1], track, track), 0).index()
        assertEquals(listOf(1, 2), index.matching("lete jeanluc").map { it.timelineIndex })
        assertEquals(listOf(1, 2), index.matching("l'ete jean-luc").map { it.timelineIndex })
    }

    @Test
    fun onlyVisibleHistoryIsSearchedAndClearingRestoresVisibleOrder() {
        assertTrue(search("yesterday").isEmpty())
        assertEquals(0, search("yesterday", history = true).single().timelineIndex)
        assertEquals(listOf(1, 2, 3, 4), search("  ").map { it.timelineIndex })
        assertEquals(listOf(0, 1, 2, 3, 4), search("", history = true).map { it.timelineIndex })
    }

    @Test
    fun backgroundMatchesKeepTheOrderAndPositionsOfRepeatedTracks() = runBlocking {
        val index = splitQueue(songs, 1, showHistory = true).index()
        assertEquals(listOf(2, 4), index.matchingInBackground("sky cafe").map { it.timelineIndex })
        assertEquals(index.matching(""), index.matchingInBackground("  "))
    }

    @Test
    fun supersededSearchStopsBeforeReadingTheWholeList() = runBlocking {
        lateinit var work: Job
        var searching = false
        var reads = 0
        val rows = object : AbstractList<Int>() {
            override val size = 10_000
            override fun get(index: Int): Int {
                if (searching && ++reads == 10) work.cancel()
                return index
            }
        }
        val index = MusicSearchIndex(rows) { "track $it" }
        searching = true
        work = launch(start = CoroutineStart.LAZY) { index.matchingInBackground("track") }
        work.start()
        work.join()
        assertTrue(work.isCancelled)
        assertTrue("Visited $reads rows", reads in 10 until rows.size)
    }

    @Test
    fun returnControlAppearsBeyondThePlayingRowAndItsHeading() {
        val header = nowPlayingItemIndex(splitQueue(songs, 1))
        assertEquals(0, header)
        assertFalse(queuePlayingOffscreen(header, 0, 4))
        assertFalse(queuePlayingOffscreen(header, 1, 5))
        assertTrue(queuePlayingOffscreen(header, 2, 5))
    }

    @Test
    fun returnControlAlsoWorksAboveThePlayingRowInHistory() {
        val header = nowPlayingItemIndex(splitQueue(songs, 3, showHistory = true))
        assertEquals(4, header)
        assertTrue(queuePlayingOffscreen(header, 0, 3))
        assertFalse(queuePlayingOffscreen(header, 1, 4))
        assertFalse(queuePlayingOffscreen(header, 5, 6))
        assertTrue(queuePlayingOffscreen(header, 6, 7))
    }

    @Test
    fun refreshedQueueDoesNotUseIndexesFromBeforeAReorder() {
        val reordered = listOf(songs[1], songs[3], songs[2], songs[4])
        val index = splitQueue(reordered, 0).index()
        assertEquals(1, index.matching("東京").single().timelineIndex)
        assertTrue(QueueTracks.EMPTY.index().matching("").isEmpty())
    }
}
