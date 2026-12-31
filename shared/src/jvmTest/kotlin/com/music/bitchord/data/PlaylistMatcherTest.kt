package com.music.bitchord.data

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.TrackMatcher.Target
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PlaylistMatcherTest {
    private val target = Target("Winter", "Echo")
    private val song = Song("winter", "Winter", "Echo", null)
    private val other = Song("other", "Another title", "Other artist", null)

    @Test
    fun repeatsShareOneLookupAndMissesKeepTheirPlace() = runBlocking {
        val calls = ConcurrentLinkedQueue<String>()
        val progress = mutableListOf<Int>()
        val missing = Target("Missing", "Singer")
        val results = PlaylistMatcher.resolve(
            listOf(target, missing, target, missing), null,
            { done, total -> assertEquals(4, total); progress.add(done) },
        ) { query ->
            calls.add(query)
            if (query == "Winter Echo") {
                delay(20)
                listOf(other, song)
            } else listOf(other)
        }
        assertEquals(listOf(song, null, song, null), results)
        assertEquals(listOf("Missing Singer", "Winter Echo"), calls.sorted())
        assertEquals(listOf(2, 4), progress)
    }

    @Test
    fun languagePreferenceCannotSelectAnUnrelatedHit() = runBlocking {
        val results = PlaylistMatcher.resolve(listOf(target), "Tamil", { _, _ -> }) { query ->
            assertEquals("Winter Echo Tamil", query)
            listOf(other, song.copy(albumName = "Collection (Hindi)"))
        }
        assertEquals("winter", results.single()?.videoId)
    }

    @Test
    fun failedMatchAndEmptyListsProduceNoInventedSongs() = runBlocking {
        val result = PlaylistMatcher.resolve(listOf(target), null, { _, _ -> }) { listOf(other) }
        assertEquals(listOf(null), result)
        assertTrue(PlaylistMatcher.resolve(emptyList(), null, { _, _ -> error("progress") }) { error("search") }.isEmpty())
    }

    @Test
    fun streamingUpdatesGroupOnlyEquivalentRecordings() = runBlocking {
        val updates = mutableMapOf<List<Int>, Song?>()
        val longVersion = target.copy(durationSec = 500)
        PlaylistMatcher.forEachMatch(
            listOf(target, longVersion, target), null, { listOf(song.copy(durationText = "3:00")) },
        ) { indices, match -> updates[indices] = match }
        assertEquals(setOf(listOf(0, 2), listOf(1)), updates.keys)
        assertEquals("winter", updates[listOf(0, 2)]?.videoId)
        assertEquals(null, updates[listOf(1)])
    }

    @Test
    fun cancelledLookupAbortsImport() {
        assertFailsWith<CancellationException> {
            runBlocking {
                PlaylistMatcher.resolve(listOf(target), null, { _, _ -> error("progress") }) {
                    throw CancellationException()
                }
            }
        }
    }
}
