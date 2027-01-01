package com.music.bitchord.recognition

import com.music.bitchord.data.model.MusicSearchIndex
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RecognitionRowsTest {
    private val first = RecognitionHistoryEntry(
        id = 18,
        trackKey = "shazam:18",
        title = "Café Moon",
        artist = "Luna",
        album = "Blue Sky",
        recognizedAt = Instant.parse("2025-03-09T08:15:00Z").toEpochMilli(),
    )
    private val older = first.copy(
        id = 15,
        trackKey = "shazam:15",
        title = "Other",
        album = null,
        recognizedAt = Instant.parse("2025-03-09T07:55:00Z").toEpochMilli(),
    )

    @Test
    fun searchUsesArtistAlbumAndTitleAndReturnsTheOriginalRows() {
        val rows = listOf(first, older)
        val index = MusicSearchIndex(rows, RecognitionHistoryEntry::musicSearchText)
        assertSame(first, index.matching("sky cafe luna").single())
        assertSame(older, index.matching("OTHER").single())
        assertEquals(rows, index.matching("Luna"))
        assertTrue(index.matching("unknown").isEmpty())
        assertSame(rows, index.matching("   "))
    }

    @Test
    fun localMidnightSplitsDaysAndUnknownTimesHaveNoMadeUpDate() {
        val legacy = first.copy(id = 1, recognizedAt = 0)
        val rows = listOf(first, older, legacy)
        val march9 = LocalDate.of(2025, 3, 9)
        val pacific = rows.byRecognitionDay(ZoneId.of("America/Los_Angeles"))
        assertEquals(listOf(march9, march9.minusDays(1), null), pacific.keys.toList())
        assertEquals(listOf(legacy), pacific[null])
        val utc = rows.byRecognitionDay(ZoneId.of("UTC"))
        assertEquals(listOf(first, older), utc[march9])
    }

    @Test
    fun repeatedHourOnClockChangeDoesNotReorderTheRows() {
        val later = first.copy(recognizedAt = Instant.parse("2025-11-02T09:10:00Z").toEpochMilli())
        val earlier = older.copy(recognizedAt = Instant.parse("2025-11-02T08:50:00Z").toEpochMilli())
        val rows = listOf(later, earlier)
        assertEquals(rows, rows.byRecognitionDay(ZoneId.of("America/Los_Angeles")).values.single())
    }
}
