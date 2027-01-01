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
        val timing = splitQueue(songs, 1, showHistory = true).timing()!!
        assertEquals(3_720_000L, timing.knownMs)
        assertEquals(3_735_000L, timing.remaining(45_000L, 60_000L)?.knownMs)
        assertEquals(3_720_000L, timing.remaining(61_000L, 60_000L)?.knownMs)
        assertEquals(3_780_000L, timing.remaining(-1L, 60_000L)?.knownMs)
    }

    @Test
    fun markIncompleteTimesAndRoundLowerBoundsDown() {
        val tracks = splitQueue(listOf(song("now", "2:00"), song("live", "LIVE"), song("last", "4:00")), 0)
        val timing = tracks.timing()!!
        assertEquals("6:00+", timing.remaining(0, 120_000)?.label())
        assertEquals("5:59+", timing.remaining(1, 120_000)?.label())
        assertEquals("4:00+", timing.remaining(0, -1)?.label())
        assertEquals("1:30+", QueueTiming(90_000).remaining(0, 0)?.label())
        assertEquals("1:31", QueueTiming(90_000).remaining(999, 1000)?.label())
        assertNull(timing.remaining(0, Long.MAX_VALUE))
    }

    @Test
    fun unknownDurationsAloneLeaveOnlyTheCount() {
        val tracks = splitQueue(listOf(song("now", "1:00"), song("live", "LIVE"), song("unknown", null)), 0)
        assertEquals(2, tracks.upcomingCount)
        assertNull(tracks.timing())
        assertNull(selectedTiming(tracks.selectable, tracks.selectable.map { it.key }.toSet()))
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
        assertNull(selectedTiming(rows, selection.selectedKeys))
        selection.toggle(rows.first())
        selection.toggle(rows[1])
        val before = selection.selectedKeys
        selection.toggle(rows[2])
        assertEquals(QueueTiming(150_000L), selectedTiming(rows, before))
        assertEquals(QueueTiming(270_000L), selectedTiming(rows, selection.selectedKeys))
        selection.selectAll(rows)
        assertEquals("4:30+", selectedTiming(rows, selection.selectedKeys)?.label())
        selection.toggle(rows.last())
        assertEquals(QueueTiming(270_000L), selectedTiming(rows.reversed(), selection.selectedKeys))
    }

    @Test
    fun editedRowsUseFreshDurationsAndNeverShowStaleOrOverflowingTotals() {
        val tracks = splitQueue(listOf(song("now", null), song("first", "1:00"), song("last", "2:00")), 0)
        val rows = tracks.selectable
        val selection = QueueSelectionState()
        selection.selectAll(rows)
        val updated = rows.first().copy(song = song("first", "3:00"))
        assertEquals(QueueTiming(300_000L), selectedTiming(listOf(updated, rows.last()), selection.selectedKeys))
        assertNull(selectedTiming(listOf(updated), selection.selectedKeys))
        selection.retain(listOf(updated))
        assertEquals(QueueTiming(180_000L), selectedTiming(listOf(updated), selection.selectedKeys))
        val huge = rows.map { it.copy(song = song("long", "100000000000000:00")) }
        selection.selectAll(huge)
        assertNull(selectedTiming(huge, selection.selectedKeys))
    }

    @Test
    fun noUpcomingTracksMeansNoSummary() {
        assertNull(QueueTracks.EMPTY.timing())
        assertNull(splitQueue(listOf(song("last", null)), 0).timing())
    }
}
