package com.music.bitchord.playback

import androidx.media3.common.Player
import com.music.bitchord.ui.components.sleepTimerClock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class SleepTimerTest {
    @After
    fun resetTimer() = SleepTimer.cancel()

    @Test
    fun editsKeepMillisecondsAndDoNotRestartAPausedTimer() {
        SleepTimer.start(15, nowMs = 100)
        SleepTimer.pause(nowMs = 60_223)
        SleepTimer.adjust(5, nowMs = 300_000)
        val paused = SleepTimer.state.value as SleepTimer.Paused
        assertEquals(20, paused.minutes)
        assertEquals(1_139_877L, paused.remainingMs(5_000_000))
        SleepTimer.resume(nowMs = 5_000_000)
        SleepTimer.adjust(-5, nowMs = 5_012_345)
        val running = SleepTimer.state.value as SleepTimer.Running
        assertEquals(15, running.minutes)
        assertEquals(5_839_877L, running.deadlineMs)
    }

    @Test
    fun editsCannotTriggerAnEarlyStopExtendAnExpiredTimerOrExceedTheLimit() {
        SleepTimer.start(15, nowMs = 0)
        val timer = SleepTimer.state.value as SleepTimer.Running
        SleepTimer.adjust(-5, nowMs = 600_000)
        SleepTimer.adjust(5, nowMs = 900_000)
        SleepTimer.pause(nowMs = 900_000)
        assertSame(timer, SleepTimer.state.value)
        SleepTimer.start(SleepTimer.MAX_MINUTES, nowMs = 0)
        val longest = SleepTimer.state.value
        SleepTimer.adjust(5, nowMs = 1)
        assertSame(longest, SleepTimer.state.value)
    }

    @Test
    fun aStaleWatcherCannotConsumeAReplacementWithTheSameDeadline() {
        SleepTimer.start(15, nowMs = 0)
        val old = SleepTimer.state.value as SleepTimer.Running
        SleepTimer.start(15, nowMs = 0)
        val replacement = SleepTimer.state.value as SleepTimer.Running
        assertFalse(SleepTimer.expire(old))
        assertTrue(SleepTimer.expire(replacement))
        assertFalse(SleepTimer.expire(replacement))
    }

    @Test
    fun replacingOrCancellingAPausedTimerDiscardsItsTime() {
        SleepTimer.start(15, nowMs = 0)
        SleepTimer.pause(nowMs = 100)
        SleepTimer.startAfterSongs(2)
        SleepTimer.resume(nowMs = 200)
        SleepTimer.adjust(5, nowMs = 300)
        assertEquals(2, SleepTimer.state.value.songsRemaining)
        SleepTimer.start(30, nowMs = 400)
        SleepTimer.pause(nowMs = 500)
        SleepTimer.cancel()
        SleepTimer.resume(nowMs = 600)
        assertSame(SleepTimer.Off, SleepTimer.state.value)
    }

    @Test
    fun queueExhaustionKeepsAPausedCountdownAndHonorsTheLastSong() {
        SleepTimer.start(15, nowMs = 0)
        SleepTimer.pause(nowMs = 12_345)
        val paused = SleepTimer.state.value
        assertFalse(SleepTimer.onQueueEnded())
        assertSame(paused, SleepTimer.state.value)
        SleepTimer.resume(nowMs = 200_000)
        assertEquals(1_087_655L, (SleepTimer.state.value as SleepTimer.Running).deadlineMs)
        SleepTimer.startAfterTrack()
        assertTrue(SleepTimer.onQueueEnded())
        assertFalse(SleepTimer.onQueueEnded())
        assertSame(SleepTimer.Off, SleepTimer.state.value)
    }

    @Test
    fun clockRoundsUpAndShowsHoursForLongTimers() {
        assertEquals("0:00", sleepTimerClock(0))
        assertEquals("0:01", sleepTimerClock(1))
        assertEquals("5:00", sleepTimerClock(299_999))
        assertEquals("1:00:00", sleepTimerClock(3_600_000))
        assertEquals("12:00:00", sleepTimerClock(43_200_000))
    }

    @Test
    fun customSliderSpansOneStepToTwelveHours() {
        assertEquals(SleepTimer.STEP_MINUTES, SleepTimer.minutesAt(0f))
        assertEquals(SleepTimer.MAX_MINUTES, SleepTimer.minutesAt(1f))
        // Dragged past either end, it stays inside the range.
        assertEquals(SleepTimer.STEP_MINUTES, SleepTimer.minutesAt(-0.5f))
        assertEquals(SleepTimer.MAX_MINUTES, SleepTimer.minutesAt(1.5f))
    }

    @Test
    fun customSliderLandsOnWholeSteps() {
        for (i in 0..100) {
            assertEquals(0, SleepTimer.minutesAt(i / 100f) % SleepTimer.STEP_MINUTES)
        }
    }

    @Test
    fun fractionOfIsTheInverseOfMinutesAt() {
        for (minutes in SleepTimer.STEP_MINUTES..SleepTimer.MAX_MINUTES step SleepTimer.STEP_MINUTES) {
            assertEquals(minutes, SleepTimer.minutesAt(SleepTimer.fractionOf(minutes)))
        }
    }

    // The sleep timer pauses through the session player when there is one.
    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { _, _, _ -> null } as Player

    @Test
    fun `sleep pause uses the session wrapper when one exists`() {
        val session = fakePlayer()
        val local = fakePlayer()
        assertSame(session, sleepPauseTarget(session, local))
    }

    @Test
    fun `sleep pause falls back to the local player without a session`() {
        val local = fakePlayer()
        assertSame(local, sleepPauseTarget(null, local))
    }

    @Test
    fun `sleep pause tolerates a torn-down service`() {
        assertEquals(null, sleepPauseTarget(null, null))
    }
}
