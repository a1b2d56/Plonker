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
    fun selectedTimeCountsPickedEntriesIncludingHistoryAndDuplicateCopies() {
        val songs = listOf(
            song("played", "0:30"), song("now", "10:00"), song("repeat", "2:00", QueueTier.USER_QUEUE),
            song("repeat", "2:00"), song("live", "LIVE", QueueTier.AUTOPLAY),
        )
        val rows = splitQueue(songs, 1, showHistory = true).selectable
        val selection = QueueSelectionState()
        selection.start()
        assertNull(selectedDurationMs(rows, selection.selectedKeys))
        selection.toggle(rows.first())
        selection.toggle(rows[1])
        val before = selection.selectedKeys
        selection.toggle(rows[2])
        assertEquals(150_000L, selectedDurationMs(rows, before))
        assertEquals(270_000L, selectedDurationMs(rows, selection.selectedKeys))
        selection.selectAll(rows)
        assertNull(selectedDurationMs(rows, selection.selectedKeys))
        selection.toggle(rows.last())
        assertEquals(270_000L, selectedDurationMs(rows.reversed(), selection.selectedKeys))
    }

    @Test
    fun editedRowsUseFreshDurationsAndNeverShowStaleOrOverflowingTotals() {
        val tracks = splitQueue(listOf(song("now", null), song("first", "1:00"), song("last", "2:00")), 0)
        val rows = tracks.selectable
        val selection = QueueSelectionState()
        selection.selectAll(rows)
        val updated = rows.first().copy(song = song("first", "3:00"))
        assertEquals(300_000L, selectedDurationMs(listOf(updated, rows.last()), selection.selectedKeys))
        assertNull(selectedDurationMs(listOf(updated), selection.selectedKeys))
        selection.retain(listOf(updated))
        assertEquals(180_000L, selectedDurationMs(listOf(updated), selection.selectedKeys))
        val huge = rows.map { it.copy(song = song("long", "100000000000000:00")) }
        selection.selectAll(huge)
        assertNull(selectedDurationMs(huge, selection.selectedKeys))
    }

    @Test
    fun noUpcomingTracksMeansNoSummary() {
        assertEquals(0, QueueTracks.EMPTY.timing().count)
        assertEquals(0, splitQueue(listOf(song("last", null)), 0).timing().count)
    }
}
