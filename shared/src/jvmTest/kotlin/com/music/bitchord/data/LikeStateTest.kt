package com.music.bitchord.data

import com.music.bitchord.data.model.LikeStatus.DISLIKE
import com.music.bitchord.data.model.LikeStatus.INDIFFERENT
import com.music.bitchord.data.model.LikeStatus.LIKE
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart.UNDISPATCHED
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class LikeStateTest {
    @AfterTest
    fun reset() = LikeState.clear()

    @Test
    fun aSecondTrackDoesNotWaitForOrCancelTheFirst() = runBlocking {
        val response = CompletableDeferred<Result<Unit>>()
        val first = async(start = UNDISPATCHED) { LikeState.rate("a", LIKE, INDIFFERENT) { response.await() } }
        LikeState.rate("b", LIKE, INDIFFERENT) { Result.success(Unit) }
        assertFalse(first.isCompleted)
        assertEquals(mapOf("a" to LIKE, "b" to LIKE), LikeState.overrides.value)
        assertEquals(mapOf("b" to LIKE), LikeState.confirmed.value)
        response.complete(Result.failure(IllegalStateException()))
        first.await()
        assertEquals(mapOf("a" to INDIFFERENT, "b" to LIKE), LikeState.overrides.value)
        assertEquals(mapOf("b" to LIKE), LikeState.confirmed.value)
    }

    @Test
    fun intermediateTapIsSkippedAndFailureRestoresTheConfirmedRating() = runBlocking {
        val response = CompletableDeferred<Result<Unit>>()
        val first = async(start = UNDISPATCHED) { LikeState.rate("a", LIKE, INDIFFERENT) { response.await() } }
        val middle = async(start = UNDISPATCHED) { LikeState.rate("a", INDIFFERENT, LIKE) { error("obsolete") } }
        val last = async(start = UNDISPATCHED) {
            LikeState.rate("a", DISLIKE, INDIFFERENT) { Result.failure(IllegalStateException()) }
        }
        assertEquals(DISLIKE, LikeState.overrides.value["a"])
        assertFalse(last.isCompleted)
        response.complete(Result.success(Unit))
        assertNull(first.await())
        assertNull(middle.await())
        assertEquals(LIKE, last.await()?.status)
        assertEquals(LIKE, LikeState.overrides.value["a"])
        assertEquals(mapOf("a" to LIKE), LikeState.confirmed.value)
    }

    @Test
    fun twoFailuresCannotRestoreAnOptimisticLike() = runBlocking {
        val response = CompletableDeferred<Result<Unit>>()
        val first = async(start = UNDISPATCHED) { LikeState.rate("a", LIKE, INDIFFERENT) { response.await() } }
        val last = async(start = UNDISPATCHED) {
            LikeState.rate("a", INDIFFERENT, LIKE) { Result.failure(IllegalStateException()) }
        }
        response.complete(Result.failure(IllegalStateException()))
        assertNull(first.await())
        assertEquals(INDIFFERENT, last.await()?.status)
        assertEquals(INDIFFERENT, LikeState.overrides.value["a"])
        assertEquals(emptyMap(), LikeState.confirmed.value)
    }

    @Test
    fun accountChangeDiscardsResponsesAndQueuedWritesEvenForTheSameSong() = runBlocking {
        val response = CompletableDeferred<Result<Unit>>()
        val first = async(start = UNDISPATCHED) { LikeState.rate("a", LIKE, INDIFFERENT) { response.await() } }
        val queued = async(start = UNDISPATCHED) { LikeState.rate("a", INDIFFERENT, LIKE) { error("wrong account") } }
        LikeState.clear()
        LikeState.set("a", DISLIKE)
        response.complete(Result.success(Unit))
        assertNull(first.await())
        assertNull(queued.await())
        assertEquals(DISLIKE, LikeState.overrides.value["a"])
        assertEquals(mapOf("a" to DISLIKE), LikeState.confirmed.value)
    }

    @Test
    fun staleSyncCanOnlyForgetSeededLikes() = runBlocking {
        val response = CompletableDeferred<Result<Unit>>()
        LikeState.seedLiked(setOf("stale"))
        LikeState.rate("confirmed", LIKE, INDIFFERENT) { Result.success(Unit) }
        val pending = async(start = UNDISPATCHED) { LikeState.rate("pending", LIKE, DISLIKE) { response.await() } }
        LikeState.forgetLiked(setOf("pending", "confirmed", "stale"))
        assertEquals(mapOf("pending" to LIKE, "confirmed" to LIKE), LikeState.overrides.value)
        pending.cancelAndJoin()
        assertEquals(DISLIKE, LikeState.overrides.value["pending"])
        assertEquals(mapOf("confirmed" to LIKE), LikeState.confirmed.value)
    }
}
