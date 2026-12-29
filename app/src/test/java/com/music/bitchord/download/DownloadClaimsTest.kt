package com.music.bitchord.download

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadClaimsTest {
    private val song = Song("track", "Track", "Artist", null)
    private val running = DownloadClaims()

    @Test
    fun aLargeSyncUsesFourWorkersAndVisitsEachClaimOnce() = runTest {
        val claims = List(2000) { running.claim(song.copy(videoId = it.toString()), fromSync = true) }
        val workers = mutableSetOf<Job>()
        val handled = mutableSetOf<String>()
        runSyncBatch(claims, canContinue = { true }) { claim ->
            workers.add(checkNotNull(coroutineContext[Job]))
            assertTrue(handled.add(claim.id))
            delay(1)
        }
        assertEquals(4, workers.size)
        assertEquals(claims.size, handled.size)
    }

    @Test
    fun disablingSyncLetsStartedTracksFinishWithoutStartingMore() = runTest {
        val claims = List(100) { running.claim(song.copy(videoId = it.toString()), fromSync = true) }
        var allowed = true
        val finished = mutableSetOf<String>()
        runSyncBatch(claims, canContinue = { allowed }) { claim ->
            delay(1)
            allowed = false
            finished += claim.id
        }
        assertEquals(setOf("0", "1", "2", "3"), finished)
    }

    @Test
    fun progressSkipsBufferBurstsAndLateSegmentsButAlwaysFinishes() {
        val claim = running.claim(song, fromSync = false)
        assertTrue(claim.shouldReport(0f, 0L))
        repeat(1000) { assertFalse(claim.shouldReport(it / 2000f, it * 50_000L)) }
        assertTrue(claim.shouldReport(0.6f, 100_000_000L))
        assertFalse(claim.shouldReport(0.5f, 210_000_000L))
        assertTrue(claim.shouldReport(0.75f, 220_000_000L))
        assertTrue(claim.shouldReport(1f, 220_000_001L))
        assertFalse(claim.shouldReport(1f, 220_000_002L))
        assertFalse(claim.shouldReport(Float.NaN, 340_000_000L))
    }

    @Test
    fun cancellationBeforeAttachCannotStartAnOldWorkerOverARetry() {
        val old = running.claim(song, fromSync = false)
        assertNull(running.cancel(song.videoId))
        val retry = running.claim(song, fromSync = false)
        val job = Job()
        assertFalse(running.attach(old, Job()))
        assertTrue(running.attach(retry, job))
        assertFalse(running.finish(old))
        assertTrue(running.owns(retry))
        assertSame(job, running.cancel(song.videoId))
        assertFalse(running.serviceBusy())
    }

    @Test
    fun cancelledSyncCannotCleanUpANewServiceDownload() {
        val sync = running.claim(song, fromSync = true)
        val job = Job()
        running.attach(sync, job)
        running.cancel(sync.id)?.cancel()
        val retry = running.claim(song, fromSync = false)
        assertTrue(job.isCancelled)
        assertFalse(running.owns(sync))
        assertFalse(running.finish(sync))
        assertTrue(running.serviceBusy())
        assertTrue(running.finish(retry))
    }

    @Test
    fun stoppingTheServiceKeepsSyncWorkAndRejectsLateCallbacksAfterRecovery() {
        val sync = running.claim(song.copy(videoId = "sync"), fromSync = true)
        val first = running.claim(song, fromSync = false)
        assertEquals(listOf("track"), running.releaseService())
        assertFalse(running.serviceBusy())
        val recovered = running.claim(song, fromSync = false)
        assertFalse(running.finish(first))
        assertTrue(running.owns(recovered))
        assertTrue(running.owns(sync))
    }
}
