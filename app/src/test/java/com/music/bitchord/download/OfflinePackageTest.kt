package com.music.bitchord.download

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** A saved package is only ever replaced by a finished one. */
class OfflinePackageTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun savedPackage(): File = File(folder.root, "1a2b3c").apply {
        mkdirs()
        File(this, "playlist.m3u8").writeText("old playlist")
        File(this, "segment-00000.m4s").writeText("old audio")
    }

    private fun staging(root: File) = File(root.parentFile, root.name + OfflinePackage.STAGING_SUFFIX)

    @Test
    fun `a download that fails leaves the copy saved before it`() {
        val root = savedPackage()
        try {
            OfflinePackage.replace(root) { staging ->
                File(staging, "segment-00000.m4s").writeText("half of the new audio")
                error("HLS fragment failed (HTTP 503)")
            }
            fail("the failure should reach the caller")
        } catch (e: IllegalStateException) {
            assertEquals("HLS fragment failed (HTTP 503)", e.message)
        }
        assertEquals("old playlist", File(root, "playlist.m3u8").readText())
        assertEquals("old audio", File(root, "segment-00000.m4s").readText())
        assertFalse(staging(root).exists())
    }

    @Test
    fun `a finished download takes the old copy's place whole`() {
        val root = savedPackage()
        OfflinePackage.replace(root) { staging ->
            File(staging, "playlist.m3u8").writeText("new playlist")
        }
        assertEquals("new playlist", File(root, "playlist.m3u8").readText())
        // Nothing of the old package is left mixed in with the new one.
        assertFalse(File(root, "segment-00000.m4s").exists())
        assertFalse(staging(root).exists())
    }

    @Test
    fun `a first download needs nothing to be there already`() {
        val root = File(File(folder.root, "offline-hls"), "9f8e7d")
        OfflinePackage.replace(root) { staging ->
            File(staging, "playlist.m3u8").writeText("playlist")
        }
        assertTrue(File(root, "playlist.m3u8").isFile)
    }

    @Test
    fun `what an interrupted download left behind is cleared before the next`() {
        val root = savedPackage()
        staging(root).apply { mkdirs(); File(this, "segment-00007.m4s").writeText("stale") }
        OfflinePackage.replace(root) { staging ->
            assertEquals(emptyList<String>(), staging.list()?.toList())
            File(staging, "playlist.m3u8").writeText("new playlist")
        }
        assertEquals(listOf("playlist.m3u8"), root.list()?.toList())
    }

    @Test
    fun `fetchSegments downloads in bounded parallel batches with monotonic progress and throttled space checks`() = runBlocking {
        val root = folder.newFolder("segments")
        val segments = (0 until 17).map { i -> "https://example.test/seg-$i" to "segment-$i.m4s" }
        val inFlight = AtomicInteger(0)
        val peakInFlight = AtomicInteger(0)
        val spaceChecks = AtomicInteger(0)
        val progressHistory = mutableListOf<Long>()

        OfflinePackage.fetchSegments(
            segments = segments,
            root = root,
            fetch = { url, dest ->
                val active = inFlight.incrementAndGet()
                peakInFlight.accumulateAndGet(active, ::maxOf)
                delay(15L)
                dest.writeText(url)
                inFlight.decrementAndGet()
            },
            onProgress = { done, total ->
                assertEquals(17L, total)
                progressHistory += done
            },
            checkSpace = { spaceChecks.incrementAndGet() },
        )

        assertTrue("Expected parallel fetches, peak=$peakInFlight", peakInFlight.get() > 1)
        assertTrue("Expected peak <= ${OfflinePackage.SEGMENT_CONCURRENCY}", peakInFlight.get() <= OfflinePackage.SEGMENT_CONCURRENCY)
        assertEquals(17L, progressHistory.last())
        assertEquals(progressHistory, progressHistory.sorted())
        // Initial segment (1), multiples of 8 (8/9..), and final segment (17) -> far fewer than 17 checks.
        assertTrue("Expected throttled space checks (<17), got ${spaceChecks.get()}", spaceChecks.get() in 2..6)
        segments.forEach { (url, local) ->
            assertEquals(url, File(root, local).readText())
        }
    }
}
