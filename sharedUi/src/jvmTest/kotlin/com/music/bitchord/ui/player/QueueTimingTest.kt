package com.music.bitchord.ui.player

import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueueTimingTest {
    private fun song(id: String, duration: String?, tier: QueueTier = QueueTier.CONTEXT) =
        Song(id, id, "Artist", null, durationText = duration, queueTier = tier)

    @Test
    fun remainingIncludesCurrentAndAllLoadedSectionsButNeverHistory() {
        val songs = listOf(
            song("history", null), song("playing", null), song("next", "1:01", QueueTier.USER_QUEUE),
            song("album", "1:00:00"), song("more", "0:59", QueueTier.AUTOPLAY),
        )
        val timing = splitQueue(songs, 1, showHistory = true).timing()
        assertEquals(3, timing.count)
        assertEquals(3_720_000L, timing.upcomingMs)
        assertEquals(3_735_000L, timing.remainingMs(45_000L, 60_000L))
        assertEquals(3_720_000L, timing.remainingMs(61_000L, 60_000L))
        assertEquals(3_780_000L, timing.remainingMs(-1L, 60_000L))
    }

    @Test
    fun keepTheCountButHideTheTimeIfAnyDurationIsUnknown() {
        val tracks = splitQueue(listOf(song("now", "2:00"), song("live", "LIVE"), song("last", "4:00")), 0)
        assertEquals(2, tracks.timing().count)
        assertNull(tracks.timing().remainingMs(0, 120_000))
        assertNull(QueueTiming(2, 90_000).remainingMs(0, -1))
    }

    @Test
    fun noUpcomingTracksMeansNoSummary() {
        assertEquals(0, QueueTracks.EMPTY.timing().count)
        assertEquals(0, splitQueue(listOf(song("last", null)), 0).timing().count)
    }
}
