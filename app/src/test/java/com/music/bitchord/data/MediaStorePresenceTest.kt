package com.music.bitchord.data

import com.music.bitchord.data.LocalMediaRepository.confirmedMissingMediaIds
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaStorePresenceTest {
    @Test
    fun nullCursorKeepsTracksWhileAnEmptyCursorConfirmsDeletion() {
        val tracks = listOf(7L, 7L, 8L)
        assertEquals(emptySet<Long>(), confirmedMissingMediaIds(tracks) { null })
        assertEquals(setOf(7L, 8L), confirmedMissingMediaIds(tracks) { emptySet() })
    }

    @Test
    fun failedBatchesCannotHideTracksOrUndoSuccessfulBatches() {
        val calls = mutableListOf<Int>()
        val missing = confirmedMissingMediaIds((1L..1503L).toList() + 4L) { ids ->
            calls += ids.size
            when (ids.first()) {
                1L -> ids.drop(1).toSet()
                501L -> null
                1001L -> throw SecurityException("Access revoked")
                else -> setOf(1503L)
            }
        }
        assertEquals(listOf(500, 500, 500, 3), calls)
        assertEquals(setOf(1L, 1501L, 1502L), missing)
    }

    @Test
    fun filesOutsideMediaStoreDoNotTriggerQueries() {
        assertEquals(emptySet<Long>(), confirmedMissingMediaIds(emptyList()) { throw AssertionError("unexpected lookup") })
    }
}
