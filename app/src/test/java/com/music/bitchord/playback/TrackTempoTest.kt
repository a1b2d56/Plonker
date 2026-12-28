package com.music.bitchord.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackTempoTest {
    @Test
    fun tapCalibrationAccountsForExistingSpeedAndAnUnevenBeat() {
        val beats = listOf(0L, 500L, 1_200L, 1_700L)
        assertEquals(120.0, TrackTempo.estimate(beats, 1f)!!, 0.001)
        assertEquals(96.0, TrackTempo.estimate(beats, 1.25f)!!, 0.001)
        assertNull(TrackTempo.estimate(beats.take(3), 1f))
        assertNull(TrackTempo.estimate(beats, Float.NaN))
    }

    @Test
    fun accidentalDoubleTapIsIgnoredAndLongGapsRestartCalibration() {
        val taps = listOf(0L, 500L)
        assertEquals(taps, TrackTempo.tapped(taps, 550))
        assertEquals(listOf(3_000L), TrackTempo.tapped(taps, 3_000))
        assertEquals(listOf(500L, 1_000L, 1_500L, 2_000L),
            TrackTempo.tapped(taps + listOf(1_000L, 1_500L), 2_000))
    }

    @Test
    fun oneBeatAdjustmentsPreservePrecisionBetweenSpeedSliderTicks() {
        val faster = TrackTempo.step(120.0, 1f, 1)!!
        assertEquals(121f, faster * 120, 0.001f)
        assertEquals(1f, TrackTempo.step(120.0, faster, -1)!!, 0.0001f)
        assertNull(TrackTempo.step(120.0, 2f, 1))
        assertNull(TrackTempo.step(120.0, 0.5f, -1))
        assertNull(TrackTempo.step(Double.NaN, 1f, 1))
    }
}
