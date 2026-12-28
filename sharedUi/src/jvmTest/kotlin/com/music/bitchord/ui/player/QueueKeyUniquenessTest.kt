package com.music.bitchord.ui.player

import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueKeyUniquenessTest {
    private fun song(id: String, entry: String?, tier: QueueTier = QueueTier.AUTOPLAY) =
        Song(videoId = id, title = id, artist = "Artist", thumbnailUrl = null, queueTier = tier, queueEntryId = entry)

    @Test
    fun `rows sharing an entry id still get distinct keys`() {
        val queue = listOf(
            song("now", "np", QueueTier.CONTEXT),
            song("a", "dup"),
            song("b", "dup"),
            song("c", "dup"),
        )
        val keys = splitQueue(queue, 0).autoplay.map { it.key }
        assertEquals(3, keys.toSet().size)
        assertEquals("autoplay_dup", keys.first())
    }

    @Test
    fun hiddenHistoryIsNotScannedWhenEntriesHaveIds() {
        val queue = object : AbstractList<Song>() {
            override val size = 10_000
            var reads = 0
            override fun get(index: Int): Song {
                reads++
                return song("track-$index", "entry-$index")
            }
        }
        val tracks = splitQueue(queue, queue.lastIndex - 1)
        assertEquals("autoplay_entry-9999", tracks.autoplay.single().key)
        assertTrue("Read ${queue.reads} rows for just two displayed entries", queue.reads < 10)
    }

    @Test
    fun fallbackKeysStillCountHiddenAndIdentifiedOccurrences() {
        val queue = listOf(song("a", "first"), song("a", null), song("a", "now"), song("a", null))
        assertEquals("autoplay_a#3", splitQueue(queue, 2).autoplay.single().key)
        assertEquals("autoplay_a#3", splitQueue(queue, 2, showHistory = true).autoplay.single().key)
    }

    @Test
    fun duplicateSuffixesSkipRealEntryIdsAndStayUniqueForLongRuns() {
        val queue = listOf(song("now", "np"), song("a", "dup"), song("b", "dup~1")) +
            List(3_000) { song("copy", "dup") } + song("c", "dup~1")
        val keys = splitQueue(queue, 0).autoplay.map { it.key }
        assertEquals("autoplay_dup~2", keys[2])
        assertEquals("autoplay_dup~3001", keys[keys.lastIndex - 1])
        assertEquals("autoplay_dup~1~1", keys.last())
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun `unique entry ids keep their plain keys`() {
        val queue = listOf(song("now", "np", QueueTier.CONTEXT), song("a", "x"), song("b", "y"))
        assertEquals(listOf("autoplay_x", "autoplay_y"), splitQueue(queue, 0).autoplay.map { it.key })
    }

    @Test
    fun `keys are unique across the whole split`() {
        val queue = listOf(song("now", "e", QueueTier.CONTEXT), song("a", "e"), song("b", "e"))
        val tracks = splitQueue(queue, 0, showHistory = true)
        val all = listOfNotNull(tracks.nowPlaying) + tracks.history + tracks.user + tracks.context + tracks.autoplay
        assertTrue(all.map { it.key }.let { it.size == it.toSet().size })
    }
}
