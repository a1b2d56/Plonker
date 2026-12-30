package com.music.bitchord

import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.toSong
import com.music.bitchord.data.model.withCorrectedType
import com.music.bitchord.data.settings.decodeRecentEntities
import com.music.bitchord.data.settings.decodeRecentQueries
import com.music.bitchord.data.settings.savedQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SearchHistoryTrackMappingTest {

    @Test
    fun `track entity converts to Song with matching fields`() {
        val entity = SearchHistoryEntity(
            id = "vid_123",
            title = "Test Song",
            subtitle = "Test Artist",
            artworkUrl = "https://example.com/art.jpg",
            entityType = EntityType.TRACK,
        )

        val song = entity.toSong()

        assertNotNull(song)
        assertEquals("vid_123", song!!.videoId)
        assertEquals("Test Song", song.title)
        assertEquals("Test Artist", song.artist)
        assertEquals("https://example.com/art.jpg", song.thumbnailUrl)
    }

    @Test
    fun `non-track entities return null song`() {
        val album = SearchHistoryEntity(
            id = "album_123",
            title = "Test Album",
            subtitle = "Test Artist",
            artworkUrl = "https://example.com/album.jpg",
            entityType = EntityType.ALBUM,
        )
        val artist = album.copy(entityType = EntityType.ARTIST)
        val playlist = album.copy(entityType = EntityType.PLAYLIST)

        assertNull(album.toSong())
        assertNull(artist.toSong())
        assertNull(playlist.toSong())
    }

    @Test
    fun `raw query entries return null song`() {
        val query = SearchHistoryEntity(
            id = "q:some search",
            title = "some search",
            subtitle = "",
            artworkUrl = null,
            entityType = EntityType.TRACK,
        )

        assertNull(query.toSong())
        assertEquals("some search", query.savedQuery)
    }

    @Test
    fun restoredEntitiesKeepCaseSensitiveIdsAndSkipBrokenOrDuplicateRows() {
        fun row(id: String, title: String) =
            """{"id":"$id","title":"$title","subtitle":"","artworkUrl":null,"entityType":"TRACK","timestamp":1}"""
        val rows = listOf(
            row("Ab", "new"), "null", "{}", row("ab", "other"), row("Ab", "old"),
            row(" ", "empty"), row("q:Query", "Query"), row("q:query", "query"),
        )
        val restored = decodeRecentEntities(rows.joinToString(",", "[", "]"))
        assertEquals(listOf("new", "other", "Query"), restored.map { it.title })
        assertNull(restored.first().savedQuery)
        assertEquals(emptyList<Any>(), decodeRecentEntities("broken"))
    }

    @Test
    fun legacyQueriesWithOnlyAPrefixReceiveUniqueKeysAndPlayableTracksStaySeparate() {
        fun row(id: String, title: String) =
            """{"id":"$id","title":"$title","subtitle":"","artworkUrl":null,"entityType":"TRACK","timestamp":1}"""
        val raw = listOf(row("q:", "Sky"), row("q:", "Sea"), row("q:sky", ""), row("q:", ""), row("Sea", "song"))
        val restored = decodeRecentEntities(raw.joinToString(",", "[", "]"))
        assertEquals(listOf("q:Sky", "q:Sea", "Sea"), restored.map { it.id })
        assertEquals(listOf("Sky", "Sea", null), restored.map { it.savedQuery })
    }

    @Test
    fun restoredAddonQueriesKeepTheNewestSpellingAndRespectTheLimit() {
        assertEquals(listOf("abc", "other"), decodeRecentQueries("""[" abc ",null,42," ","ABC","other"]"""))
        val many = (1..40).joinToString(",", "[", "]") { "\"$it\"" }
        assertEquals((1..20).map { it.toString() }, decodeRecentQueries(many))
    }

    @Test
    fun `podcast show saved as a track by an older build no longer plays`() {
        val show = SearchHistoryEntity(
            id = "MPSPPLE0Jo6NF_JYO5-phess8GKafKMtPv3tfZ",
            title = "Huberman Lab",
            subtitle = "Podcast",
            artworkUrl = null,
            entityType = EntityType.TRACK,
        ).withCorrectedType()

        assertEquals(EntityType.OTHER, show.entityType)
        assertNull(show.toSong())
    }

    @Test
    fun `correcting types leaves a real track alone`() {
        val track = SearchHistoryEntity(
            id = "vid_123",
            title = "Test Song",
            subtitle = "Test Artist",
            artworkUrl = null,
            entityType = EntityType.TRACK,
        )

        assertEquals(track, track.withCorrectedType())
    }
}
