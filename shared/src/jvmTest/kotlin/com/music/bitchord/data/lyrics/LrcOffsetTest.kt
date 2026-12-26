package com.music.bitchord.data.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

class LrcOffsetTest {
    @Test
    fun positiveOffsetAdvancesRepeatedLinesBeforeInferringIntro() {
        val lines = LrcLib.parseLrc("[Offset: +500]\r\n[00:04.20][00:08.20]Echo")
        assertEquals(listOf(3700L, 7700L), lines.map { it.timeMs })
        assertFalse(lines.first().isGap)
    }

    @Test
    fun negativeOffsetDelaysWordsSyllablesAndBackgroundsInBothParsers() {
        val source = """
            [offset:-300]
            [00:01.00]<00:01.00>Al<00:01.20>pha <00:01.70>beta<00:02.00>
            [bg:<00:01.25>Oh<00:01.80>]
        """.trimIndent()
        for (line in listOf(LrcLib.parseLrc(source).single(), EnhancedLrc.parse(source).single())) {
            assertEquals(1300L, line.timeMs)
            val word = line.words.first()
            assertEquals("Alpha", word.text)
            assertEquals(1300L, word.startMs)
            assertEquals(2000L, word.endMs)
            assertEquals(1500L, word.syllables[1].startMs)
            val backing = assertNotNull(line.background)
            assertEquals(1550L, backing.timeMs)
            assertEquals(2100L, backing.words.single().endMs)
        }
    }

    @Test
    fun karaokeOffsetMovesTheStatedEndAndClampsBeforeZero() {
        val line = KaraokeLrc.parse("[offset:500]\n[200,800](200,800,0)Echo").single()
        assertEquals(0L, line.timeMs)
        assertEquals(0L, line.words.single().startMs)
        assertEquals(500L, line.sungUntilMs)
    }

    @Test
    fun malformedMetadataAndOffsetTextInLyricsDoNotMoveTheClock() {
        for (tag in listOf("bad", "9999999999999", "0")) {
            val line = LrcLib.parseLrc("[offset:$tag]\n[00:01.00]Sing [offset:500]").single()
            assertEquals(1000L, line.timeMs)
            assertEquals("Sing [offset:500]", line.text)
        }
    }
}
