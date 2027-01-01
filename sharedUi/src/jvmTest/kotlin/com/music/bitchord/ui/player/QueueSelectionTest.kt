package com.music.bitchord.ui.player

import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueSelectionTest {
    private fun song(id: String, tier: QueueTier) =
        Song(videoId = id, title = id, artist = "Artist", thumbnailUrl = null, queueTier = tier, queueEntryId = id)

    private val queue = listOf(
        song("old", QueueTier.CONTEXT),
        song("now", QueueTier.CONTEXT),
        song("mine", QueueTier.USER_QUEUE),
        song("next", QueueTier.CONTEXT),
        song("auto", QueueTier.AUTOPLAY),
    )

    @Test
    fun playNextAcceptsUpcomingRowsInQueueOrderAndLeavesHistoryAlone() {
        val tracks = splitQueue(queue, 1, showHistory = true)
        val selection = QueueSelectionState()
        selection.start()
        assertFalse(selection.canPlayNext(tracks))
        selection.toggle(tracks.autoplay.single())
        selection.toggle(tracks.user.single())
        assertTrue(selection.canPlayNext(tracks))
        assertEquals(listOf(2, 4), selection.selected(tracks.selectable).map { it.timelineIndex })
        selection.toggle(tracks.history.single())
        assertFalse(selection.canPlayNext(tracks))
        selection.clear()
        assertFalse(selection.canPlayNext(tracks))
    }

    @Test
    fun onlyLaterCopiesArePickedAcrossSectionsAndPlayedHistoryIsIgnored() {
        val songs = listOf(
            song("history", QueueTier.CONTEXT),
            song("now", QueueTier.CONTEXT),
            song("history", QueueTier.USER_QUEUE),
            song("other", QueueTier.USER_QUEUE),
            song("other", QueueTier.CONTEXT),
            song("now", QueueTier.AUTOPLAY),
            song("other", QueueTier.AUTOPLAY),
        )
        val tracks = splitQueue(songs, 1, showHistory = true)
        assertEquals(listOf(4, 5, 6), tracks.duplicates().map { it.timelineIndex })
        val selection = QueueSelectionState()
        selection.start()
        selection.selectDuplicates(tracks.duplicates())
        assertEquals(tracks.duplicates(), selection.selected(tracks.selectable))
    }

    @Test
    fun duplicateMatchingUsesExactTrackIdentityAndSkipsMissingIds() {
        val track = song("first", QueueTier.CONTEXT)
        val local = track.copy(localUri = "content://music/first")
        val entries = listOf(track, track.copy(videoId = "second"), track.copy(videoId = ""),
            track.copy(videoId = ""), local, local.copy(localUri = "content://music/second"), local)
        assertEquals(listOf(6), splitQueue(entries, 0).duplicates().map { it.timelineIndex })
    }

    @Test
    fun automaticallyPickedCopyIsUnpickedWhenItsOriginalIsRemoved() {
        val first = song("copy", QueueTier.CONTEXT)
        val second = first.copy(queueEntryId = "two")
        val initial = splitQueue(queue + first + second, 1)
        val selection = QueueSelectionState()
        selection.start()
        selection.selectDuplicates(initial.duplicates())
        selection.toggle(initial.user.single())
        assertEquals(2, selection.selectedCount)
        val changed = splitQueue(queue + second, 1)
        selection.retain(changed.selectable, changed.duplicates())
        assertEquals(1, selection.selectedCount)
        assertEquals(changed.user, selection.selected(changed.selectable))
    }

    @Test
    fun availabilityIncludesVisibleHistoryAndExcludesNowPlaying() {
        val last = splitQueue(queue, queue.lastIndex)
        assertFalse(last.hasSelectable)
        val history = splitQueue(queue, queue.lastIndex, showHistory = true)
        assertTrue(history.hasSelectable)
        assertEquals(0, history.upcomingCount)
        assertEquals(history.history, history.selectable)
        assertTrue(splitQueue(queue, 1).hasSelectable)
    }

    @Test
    fun `every row but the playing one can be picked`() {
        val tracks = splitQueue(queue, currentIndex = 1, showHistory = true)
        assertEquals(listOf("old", "mine", "next", "auto"), tracks.selectable.map { it.song.videoId })
    }

    @Test
    fun `starting picks nothing, and rows toggle on and off`() {
        val rows = splitQueue(queue, 1).selectable
        val selection = QueueSelectionState()
        selection.start()
        assertTrue(selection.active)
        assertTrue(selection.selected(rows).isEmpty())
        selection.toggle(rows[0])
        selection.toggle(rows[2])
        assertEquals(2, selection.selectedCount)
        assertEquals(listOf(rows[0], rows[2]), selection.selected(rows))
        selection.toggle(rows[0])
        assertEquals(1, selection.selectedCount)
        assertEquals(listOf(rows[2]), selection.selected(rows))
    }

    @Test
    fun `select all picks every row, in queue order`() {
        val rows = splitQueue(queue, 1).selectable
        val selection = QueueSelectionState()
        selection.start()
        selection.selectAll(rows)
        assertEquals(rows, selection.selected(rows))
    }

    @Test
    fun `a row that left the queue leaves the selection`() {
        val selection = QueueSelectionState()
        selection.start()
        val before = splitQueue(queue, 1).selectable
        selection.selectAll(before)
        // "mine" was played and removed; the rest are still there.
        val after = splitQueue(queue.filterNot { it.videoId == "mine" }, 1).selectable
        selection.retain(after)
        assertEquals(listOf("next", "auto"), selection.selected(after).map { it.song.videoId })
        // Coming back does not bring its tick back.
        assertEquals(listOf("next", "auto"), selection.selected(before).map { it.song.videoId })
    }

    @Test
    fun `clearing ends the selection and forgets it`() {
        val rows = splitQueue(queue, 1).selectable
        val selection = QueueSelectionState()
        selection.start()
        selection.selectAll(rows)
        assertEquals(rows.size, selection.selectedCount)
        selection.clear()
        assertEquals(0, selection.selectedCount)
        assertFalse(selection.active)
        selection.start()
        assertTrue(selection.selected(rows).isEmpty())
    }
}
