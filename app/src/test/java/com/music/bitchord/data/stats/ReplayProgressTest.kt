package com.music.bitchord.data.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayProgressTest {
    private val progress = ReplayProgress()

    @Test
    fun pauseRetainsProgressAndResumeCannotCreditTheSamePlayTwice() {
        progress.start("song", 0)
        repeat(4) { assertFalse(progress.sample("song", 60_000, (it + 1) * 5_000L)!!.countsAsPlay) }
        progress.pause()
        progress.pause()
        val resume = 3_600_000L
        progress.start("song", resume)
        progress.start("song", resume + 1_000)
        assertEquals(ReplayProgress.Sample(5_000, false), progress.sample("song", 60_000, resume + 5_000))
        assertTrue(progress.sample("song", 60_000, resume + 10_000)!!.countsAsPlay)
        progress.pause()
        assertNull(progress.sample("song", 60_000, resume * 2))
        repeat(8) {
            assertFalse(progress.sample("song", 60_000, resume * 2 + (it + 1) * 5_000L)!!.countsAsPlay)
        }
    }

    @Test
    fun repeatAndTrackChangesStartFreshListens() {
        repeat(2) {
            progress.reset()
            progress.start("same", 0)
            val ticks = (1..6).map { progress.sample("same", 0, it * 5_000L)!! }
            assertEquals(1, ticks.count { it.countsAsPlay })
        }
        assertNull(progress.sample("next", 60_000, 35_000))
        assertEquals(ReplayProgress.Sample(5_000, false), progress.sample("next", 60_000, 40_000))
    }

    @Test
    fun lateSamplesAreBoundedAndLongTracksQualifyAfterFourMinutes() {
        progress.start("mix", 0)
        assertEquals(ReplayProgress.Sample(8_000, false), progress.sample("mix", 3_600_000, 90_000))
        val ticks = (1..29).map { progress.sample("mix", 3_600_000, 90_000 + it * 8_000L)!! }
        assertEquals(1, ticks.count { it.countsAsPlay })
        assertTrue(ticks.last().countsAsPlay)
    }
}
