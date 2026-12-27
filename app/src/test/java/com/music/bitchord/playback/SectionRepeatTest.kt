package com.music.bitchord.playback

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SectionRepeatTest {
    @After
    fun reset() {
        SectionRepeat.clear()
        SleepTimer.cancel()
    }

    @Test
    fun minuteTimersCanRunDuringALoopButCountingSongsMustAllowThemToFinish() {
        SectionRepeat.mark("track", 5_000, 20_000)
        SectionRepeat.mark("track", 10_000, 20_000)
        SleepTimer.start(15)
        assertTrue(SectionRepeat.activeFor("track"))
        assertEquals(0.25f, SectionRepeat.state.value?.window?.start)
        assertEquals(0.5f, SectionRepeat.state.value?.window?.end)
        SleepTimer.startAfterSongs(2)
        assertNull(SectionRepeat.state.value)
        assertFalse(SectionRepeat.canMark("track", 0, 20_000))
        SleepTimer.cancel()
        assertTrue(SectionRepeat.canMark("track", 0, 20_000))
    }

    @Test
    fun startAloneAllowsSeekingAndDoesNotBlockCrossfades() {
        SectionRepeat.mark("track", 10_000, 90_000)
        SectionRepeat.onSeek(60_000)
        assertEquals(10_000L, SectionRepeat.state.value?.startMs)
        assertFalse(SectionRepeat.activeFor("track"))
        assertNull(SectionRepeat.state.value?.endMs)
    }

    @Test
    fun endMustBelongToTheSameTrackAndBeAtLeastASecondLater() {
        SectionRepeat.mark("track", 10_000, 90_000)
        SectionRepeat.mark("next", 12_000, 90_000)
        SectionRepeat.mark("track", 9_000, 90_000)
        SectionRepeat.mark("track", 10_999, 90_000)
        assertNull(SectionRepeat.state.value?.endMs)
        SectionRepeat.mark("track", 11_000, 90_000)
        assertTrue(SectionRepeat.activeFor("track"))
        assertFalse(SectionRepeat.activeFor("next"))
        assertEquals(11_000L, SectionRepeat.state.value?.endMs)
    }

    @Test
    fun ignoresUnreadyTracksAndReservesASecondAtTheEnd() {
        assertFalse(SectionRepeat.canMark("", 0, 90_000))
        assertFalse(SectionRepeat.canMark("track", 0, Long.MIN_VALUE))
        assertFalse(SectionRepeat.canMark("track", -1, 90_000))
        assertFalse(SectionRepeat.canMark("track", 88_001, 90_000))
        SectionRepeat.mark("track", 88_000, 90_000)
        assertFalse(SectionRepeat.canMark("track", 89_001, 90_000))
        assertTrue(SectionRepeat.canMark("track", 89_000, 90_000))
    }

    @Test
    fun seekingInsidePreservesTheLoopAndSeekingOutsideReleasesIt() {
        for (outside in listOf(4_999L, 15_000L, 90_000L)) {
            SectionRepeat.mark("track", 5_000, 90_000)
            SectionRepeat.mark("track", 15_000, 90_000)
            SectionRepeat.onSeek(5_000)
            SectionRepeat.onSeek(14_999)
            assertTrue(SectionRepeat.activeFor("track"))
            SectionRepeat.onSeek(outside)
            assertNull(SectionRepeat.state.value)
        }
    }

    @Test
    fun clearDropsBothPendingAndCompleteSelections() {
        SectionRepeat.mark("track", 0, 30_000)
        SectionRepeat.clear()
        SectionRepeat.mark("next", 3_000, 30_000)
        SectionRepeat.mark("next", 8_000, 30_000)
        assertTrue(SectionRepeat.activeFor("next"))
        SectionRepeat.clear()
        assertNull(SectionRepeat.state.value)
    }
}
