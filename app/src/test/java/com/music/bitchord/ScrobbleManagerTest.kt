package com.music.bitchord

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.scrobbling.ScrobbleManager
import com.music.bitchord.data.scrobbling.scrobbleDurationMs
import com.music.bitchord.data.scrobbling.scrobbleSeconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScrobbleManagerTest {
    private data class Listen(val title: String, val duration: Int?, val start: Long)
    private val sent = mutableListOf<Listen>()
    private val track = Song("one", "One", "Artist", null, durationText = "1:00")
    private var wallTime = 123L

    private fun TestScope.manager() = ScrobbleManager(
        scope = this,
        elapsedMs = { testScheduler.currentTime },
        timestampSeconds = { wallTime },
        submit = { _, title, _, seconds, timestamp -> sent += Listen(title, seconds, timestamp) },
    ).apply { useNowPlaying = false }

    @Test
    fun repeatedPlayNotificationsCannotResetOrRepeatTheTimer() = runTest {
        val manager = manager()
        manager.onSongStart(track)
        advanceTimeBy(20_000)
        manager.onPlayerStateChanged(true, track)
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(listOf(Listen("One", 60, 123)), sent)
        manager.onPlayerStateChanged(true, track)
        manager.onPlayerStateChanged(false, track)
        manager.onPlayerStateChanged(true, track)
        advanceUntilIdle()
        assertEquals(1, sent.size)
    }

    @Test
    fun pauseKeepsTheMeasuredDurationAndIgnoresWallClockChanges() = runTest {
        val manager = manager()
        manager.onSongStart(track, 100_000)
        advanceTimeBy(10_000)
        manager.onPlayerStateChanged(false, track)
        wallTime += 3600
        advanceTimeBy(90_000)
        manager.onPlayerStateChanged(false, track)
        manager.onPlayerStateChanged(true, track)
        advanceTimeBy(39_999)
        runCurrent()
        assertTrue(sent.isEmpty())
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(Listen("One", 100, 123)), sent)
    }

    @Test
    fun shortSongsAndStoppedTracksCannotInheritTimers() = runTest {
        val manager = manager()
        manager.onSongStart(track)
        advanceTimeBy(29_000)
        val short = track.copy(videoId = "two", title = "Two", durationText = "0:10")
        manager.onSongStart(short)
        manager.onPlayerStateChanged(false, short)
        manager.onPlayerStateChanged(true, short)
        advanceUntilIdle()
        assertTrue(sent.isEmpty())
        manager.onSongStart(track)
        manager.onPlayerStateChanged(false, null)
        advanceUntilIdle()
        assertTrue(sent.isEmpty())
        manager.onSongStart(track)
        manager.destroy()
        advanceUntilIdle()
        assertTrue(sent.isEmpty())
    }

    @Test
    fun aRepeatHasItsOwnTimestampEvenWhenSubmissionIsQueued() = runTest {
        val manager = manager()
        manager.scrobbleDelaySeconds = 0
        manager.onSongStart(track)
        wallTime = 200L
        manager.onSongStart(track)
        wallTime = 300L
        manager.onSongStop()
        runCurrent()
        assertEquals(listOf(123L, 200L), sent.map { it.start })
    }

    @Test
    fun durationReportedAfterBufferingCanStartTheTimer() = runTest {
        val manager = manager()
        val unknown = track.copy(durationText = null)
        manager.onSongStart(unknown)
        manager.onPlayerStateChanged(true, unknown, 80_000)
        advanceTimeBy(40_000)
        // A pause exactly at the deadline must not lose the listen or send it twice.
        manager.onPlayerStateChanged(false, unknown)
        manager.onPlayerStateChanged(true, unknown)
        advanceUntilIdle()
        assertEquals(listOf(Listen("One", 80, 123)), sent)
    }

    @Test
    fun longMixesUseMetadataUnlessThePlayerHasAMeasurement() = runTest {
        val mix = track.copy(durationText = "1:02:33")
        assertEquals(3_753_000L, mix.scrobbleDurationMs(null))
        assertEquals(3_753, mix.scrobbleSeconds(-1))
        assertEquals(3_600, mix.scrobbleSeconds(3_600_000))
        assertEquals(3_000_000, mix.scrobbleSeconds(3_000_000_000L))
        assertNull(mix.scrobbleSeconds(Long.MAX_VALUE))
        assertNull(track.copy(durationText = "LIVE").scrobbleSeconds(null))
        manager().onSongStart(mix)
        advanceUntilIdle()
        assertEquals(180_000L, testScheduler.currentTime)
        assertEquals(listOf(Listen("One", 3753, 123)), sent)
    }
}
