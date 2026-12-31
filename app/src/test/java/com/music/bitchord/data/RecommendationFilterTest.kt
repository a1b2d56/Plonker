package com.music.bitchord.data

import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationFilterTest {

    @Test
    fun blockedGuestAndTypePrefixedCreditsAreConsistentAcrossHomeAndSearch() {
        val credits = listOf(ArtistRef("Lead", "UC1"), ArtistRef("Alias", "UC2"))
        val song = Song("id", "Title", "Lead", null, artists = credits)
        val allowed = song.copy(videoId = "ok", artists = credits.take(1))
        val keep = ShelfItem("Blocked Name", "Song • Lead", null, "ok", null)
        RecommendationFilter.blockArtist("UC2", "Blocked Name")
        try {
            val shelf = HomeShelf("Mix", listOf(
                keep,
                ShelfItem("Track", "Song • Blocked Name • Album", null, "id1", null),
                ShelfItem("Track", "Song · Blocked Name", null, "id2", null),
                ShelfItem("Track", "Lead", null, "id3", null, channels = credits),
                ShelfItem("Blocked Name", "1M listeners", null, null, "UC3"),
            ))
            assertEquals(listOf(keep), RecommendationFilter.filterShelves(listOf(shelf)).single().items)
            assertEquals(listOf(allowed), RecommendationFilter.filterSongs(listOf(song, allowed)))
            val rows = listOf(
                SearchResult.TopTrack(song),
                SearchResult.Track(song),
                SearchResult.Browse(BrowseItem("album", "Album", "Lead", null, BrowseType.ALBUM, channels = credits)),
                SearchResult.Browse(BrowseItem("artist", "Blocked Name", "1M listeners", null, BrowseType.ARTIST)),
                SearchResult.Track(allowed),
            )
            assertEquals(listOf(rows.last()), RecommendationFilter.filterSearchResults(rows))
        } finally {
            RecommendationFilter.clearBlockedArtists()
        }
    }

    @Test
    fun `matches hidden videoId, blocked artist id, and collaborated artist names`() {
        val hidden = setOf("vid-1")
        val blockedIds = setOf("UC123")
        val blockedNames = setOf("bad artist")

        assertTrue(RecommendationFilter.isBlocked("vid-1", null, "Good Artist", hidden, blockedIds, blockedNames))
        assertTrue(RecommendationFilter.isBlocked("vid-2", "UC123", "Alias", hidden, blockedIds, blockedNames))
        assertTrue(RecommendationFilter.isBlocked("vid-2", null, "Good Artist feat. Bad Artist", hidden, blockedIds, blockedNames))
        assertTrue(RecommendationFilter.isBlocked("vid-2", null, "bad artist", hidden, blockedIds, blockedNames))
        assertFalse(RecommendationFilter.isBlocked("vid-2", "UC999", "Good Artist", hidden, blockedIds, blockedNames))
    }

    @Test
    fun `filterShelves drops empty shelves and retains matching items`() {
        RecommendationFilter.clearHiddenSongs()
        RecommendationFilter.clearBlockedArtists()
        RecommendationFilter.hideSong("hide-me")
        RecommendationFilter.blockArtist(null, "Blocked Name")
        try {
            val shelves = listOf(
                HomeShelf(
                    title = "Drop All",
                    items = listOf(
                        ShelfItem("A", "Artist", null, "hide-me", null),
                        ShelfItem("Blocked Name", "", null, null, "UC_BLOCKED_NAME"),
                    ),
                ),
                HomeShelf(
                    title = "Keep One",
                    items = listOf(
                        ShelfItem("A", "Artist", null, "hide-me", null),
                        ShelfItem("B", "Artist", null, "keep-me", null),
                    ),
                ),
            )
            val filtered = RecommendationFilter.filterShelves(shelves)
            assertEquals(1, filtered.size)
            assertEquals("Keep One", filtered.first().title)
            assertEquals(listOf("keep-me"), filtered.first().items.map { it.videoId })
        } finally {
            RecommendationFilter.clearHiddenSongs()
            RecommendationFilter.clearBlockedArtists()
        }
    }
}
