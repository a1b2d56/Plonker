package com.music.bitchord

import com.music.bitchord.ui.FeedRefreshes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedRefreshesTest {
    @Test
    fun pullsOnDifferentFeedsAreIndependentAndDuplicatePullsAreIgnored() = runBlocking {
        val requests = FeedRefreshes<String>(this)
        val home = CompletableDeferred<Unit>()
        val library = CompletableDeferred<Unit>()
        requests.start("home") { home.await() }
        requests.start("home") { error("unexpected duplicate") }
        requests.start("library") { library.await() }
        yield()
        assertEquals(setOf("home", "library"), requests.active.value)
        home.complete(Unit)
        yield()
        assertEquals(setOf("library"), requests.active.value)
        requests.cancelAll()
        assertTrue(requests.active.value.isEmpty())
    }

    @Test
    fun lateCancellationCannotClearTheReplacementSpinner() = runBlocking {
        val requests = FeedRefreshes<String>(this)
        val cleanup = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()
        requests.start("home") {
            try {
                awaitCancellation()
            } finally {
                withContext(NonCancellable) { cleanup.await() }
                finished.complete(Unit)
            }
        }
        yield()
        requests.cancel("home")
        assertTrue(requests.active.value.isEmpty())
        requests.start("home") { awaitCancellation() }
        cleanup.complete(Unit)
        finished.await()
        assertEquals(setOf("home"), requests.active.value)
        requests.cancelAll()
    }

    @Test
    fun synchronousCompletionFailureAndOwnerCancellationReleaseRefreshState() {
        val errors = mutableListOf<Throwable>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + CoroutineExceptionHandler { _, e -> errors += e })
        val requests = FeedRefreshes<String>(scope)
        try {
            requests.start("home") { }
            assertTrue(requests.active.value.isEmpty())
            requests.start("home") { error("failed") }
            assertEquals("failed", errors.single().message)
            assertTrue(requests.active.value.isEmpty())
            requests.start("home") { awaitCancellation() }
            requests.start("library") { awaitCancellation() }
        } finally {
            scope.cancel()
        }
        assertTrue(requests.active.value.isEmpty())
    }
}
