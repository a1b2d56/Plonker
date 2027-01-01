package com.music.bitchord.data.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LrcPrecisionTest {
    @Test
    fun acceptsWholeSecondsTenthsAndLongRecordings() {
        val lines = LrcLib.parseLrc("[00:01][1:02.3]first\n[100:45.009]last").filterNot { it.isGap }
        assertEquals(listOf(1000L, 62300L, 6045009L), lines.map { it.timeMs })
        assertEquals(listOf("first", "first", "last"), lines.map { it.text })
    }

    @Test
    fun wordAndLineFractionsHaveTheSameScale() {
        val line = LrcLib.parseLrc("[00:01.5]<00:01.5>one <00:02.25>two<00:02.999>").single()
        assertEquals(1500L, line.timeMs)
        assertEquals(listOf(1500L, 2250L), line.words.map { it.startMs })
        assertEquals(2999L, line.words.last().endMs)
    }

    @Test
    fun repeatedChorusMovesTheWordTimingsWithTheLine() {
        val lines = LrcLib.parseLrc("[00:01][00:21]<00:01.1>one <00:01.4>two<00:01.9>\n[offset:50]")
            .filterNot { it.isGap }
        assertEquals(listOf(950L, 20950L), lines.map { it.timeMs })
        assertEquals(listOf(21050L, 21350L), lines.last().words.map { it.startMs })
        assertEquals(21850L, lines.last().words.last().endMs)
    }

    @Test
    fun rejectsInvalidClockAndMetadataRows() {
        assertTrue(LrcLib.parseLrc("[ar:name]\n[00:78]invalid\n[00:01.]invalid").isEmpty())
    }
}
