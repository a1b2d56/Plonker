package com.music.bitchord.data.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class RomanizedTimingTest {
    private val source = LyricLine(
        0, "甲 乙",
        words = listOf(LyricWord(0, 1000, "甲"), LyricWord(2000, 3000, "乙")),
    )

    @Test
    fun differentWordLengthsKeepThePauseBetweenTheOriginalWords() {
        val caption = source.withCaption("jia yi", romanized = true)
        assertEquals(listOf(LyricWord(0, 1000, "jia"), LyricWord(2000, 3000, "yi")), caption.words)
        assertEquals(1.5f, caption.revealedChars(500))
        assertEquals(3.5f, caption.revealedChars(1500))
        assertEquals(5f, caption.revealedChars(2500))
        assertEquals(6f, caption.revealedChars(3000))
    }

    @Test
    fun repeatedTokensFollowTheirOwnSyllablesAndPreserveSpaces() {
        val first = LyricWord(
            0, 1000, "あい",
            listOf(LyricSyllable(0, 200, 0, 1), LyricSyllable(700, 1000, 1, 2)),
        )
        val line = source.copy(text = "あい あい", words = listOf(first, LyricWord(2000, 3000, "あい")))
        val caption = line.withCaption("ai\u3000 ai", romanized = true)
        assertEquals(1f, caption.revealedChars(600))
        assertEquals(3f, caption.revealedChars(1500))
        assertEquals(5f, caption.revealedChars(2500))
    }

    @Test
    fun translationsAndMismatchedRomanizationKeepWholeLineTiming() {
        for (caption in listOf(
            source.withCaption("first second", romanized = false),
            source.withCaption("a b c", romanized = true),
            source.withCaption("a ...", romanized = true),
        )) {
            assertEquals(1, caption.words.size)
            assertEquals(caption.text.length / 3f, caption.revealedChars(1000), 0.0001f)
        }
    }

    @Test
    fun captionsDoNotInventTimingForPlainLyricsOrGaps() {
        assertFalse(LyricLine(100, "甲 乙").withCaption("jia yi", romanized = true).isWordSynced)
        assertFalse(source.withCaption("", romanized = true).isWordSynced)
    }
}
