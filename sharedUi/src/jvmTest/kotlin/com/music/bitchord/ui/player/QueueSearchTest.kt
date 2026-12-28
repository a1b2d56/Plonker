package com.music.bitchord.ui.player

import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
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

    private fun search(query: String, history: Boolean = false) =
        QueueSearchIndex(splitQueue(songs, 1, history)).matching(query)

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
        val index = QueueSearchIndex(splitQueue(listOf(songs[1], track, track), 0))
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
    fun refreshedQueueDoesNotUseIndexesFromBeforeAReorder() {
        val reordered = listOf(songs[1], songs[3], songs[2], songs[4])
        val index = QueueSearchIndex(splitQueue(reordered, 0))
        assertEquals(1, index.matching("東京").single().timelineIndex)
        assertTrue(QueueSearchIndex(QueueTracks.EMPTY).matching("").isEmpty())
    }
}
