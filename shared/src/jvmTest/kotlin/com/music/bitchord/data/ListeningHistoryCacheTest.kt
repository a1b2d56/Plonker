package com.music.bitchord.data

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart.UNDISPATCHED
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ListeningHistoryCacheTest {
    private fun row(id: String) = Song(id, id, "artist", null)

    @Test
    fun browseSnapshotsRespectAgeAndDisappearOnRemovalOrProfileChange() = runBlocking {
        var listener: String? = "personal"
        var now = 0L
        var calls = 0
        val cache = ListeningHistoryCache({ listener }, { now }) {
            if (++calls == 1) listOf(row("one")) else emptyList()
        }
        assertNull(cache.peek())
        val first = cache.read(5_000)
        now = 29_999
        assertEquals(first, cache.peek(30_000))
        now++
        assertNull(cache.peek(30_000))
        assertEquals(first, cache.peek())
        listener = "brand"
        assertNull(cache.peek())
        listener = null
        assertNull(cache.peek())
        listener = "personal"
        cache.invalidate()
        assertNull(cache.peek())
        assertTrue(cache.read(5_000).isEmpty())
        assertEquals(emptyList(), cache.peek(30_000))
        assertEquals(2, calls)
    }

    @Test
    fun profilesSharingALoginNeverShareHistory() = runBlocking {
        var listener: String? = "account|personal"
        var calls = 0
        val cache = ListeningHistoryCache({ listener }) { listOf(row((++calls).toString())) }
        assertEquals("1", cache.read(5_000).single().videoId)
        listener = "account|brand"
        assertEquals("2", cache.read(120_000).single().videoId)
        listener = null
        assertTrue(cache.read(5_000).isEmpty())
        assertEquals(2, calls)
    }

    @Test
    fun changingProfileDropsBothTheOldResponseAndTheWaitingReader() = runBlocking {
        var listener = "personal"
        val response = CompletableDeferred<Unit>()
        val cache = ListeningHistoryCache({ listener }) {
            val requested = listener
            response.await()
            listOf(row(requested))
        }
        val first = async(start = UNDISPATCHED) { cache.read(5_000) }
        val second = async(start = UNDISPATCHED) { cache.read(120_000) }
        listener = "brand"
        response.complete(Unit)
        assertTrue(first.await().isEmpty())
        assertTrue(second.await().isEmpty())
        assertEquals("brand", cache.read(120_000).single().videoId)
    }

    @Test
    fun removalDuringFetchCannotReinstateTheOldResult() = runBlocking {
        val response = CompletableDeferred<Unit>()
        var calls = 0
        val cache = ListeningHistoryCache({ "me" }) {
            if (++calls == 1) {
                response.await()
                listOf(row("removed"))
            } else emptyList()
        }
        val loading = async(start = UNDISPATCHED) { cache.read(5_000) }
        cache.invalidate()
        response.complete(Unit)
        assertTrue(loading.await().isEmpty())
        assertTrue(cache.read(120_000).isEmpty())
        assertEquals(2, calls)
    }

    @Test
    fun callersShareRequestsAndRespectTheirOwnFreshnessLimits() = runBlocking {
        var now = 0L
        var calls = 0
        val response = CompletableDeferred<Unit>()
        val cache = ListeningHistoryCache({ "me" }, { now }) {
            calls++
            response.await()
            listOf(row(calls.toString()))
        }
        val first = async(start = UNDISPATCHED) { cache.read(5_000) }
        val second = async(start = UNDISPATCHED) { cache.read(5_000) }
        response.complete(Unit)
        assertEquals(first.await(), second.await())
        assertEquals(1, calls)
        now = 5_000
        assertEquals("1", cache.read(120_000).single().videoId)
        assertEquals("2", cache.read(5_000).single().videoId)
        now = 0
        assertEquals("3", cache.read(120_000).single().videoId)
    }
}
