package com.music.bitchord.widget

import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsWidgetTest {
    @Test
    fun karaokeHonorsHoldsAndRewindsOnSeek() {
        val line = LyricLine(500, "ab cd", listOf(LyricWord(500, 1000, "ab"), LyricWord(2500, 3500, "cd")))
        assertEquals(0, karaokeProgress(line, 250, 4000))
        assertEquals(2, karaokeProgress(line, 1800, 4000))
        assertEquals(4, karaokeProgress(line, 3000, 4000))
        assertEquals(1, karaokeProgress(line, 750, 4000))
    }

    @Test
    fun lineTimingUsesNextStampOrExplicitEnd() {
        val line = LyricLine(1000, "abcd")
        assertEquals(2, karaokeProgress(line, 2000, 3000))
        assertEquals(4, karaokeProgress(line.copy(sungUntilMs = 2000), 2000, 3000))
        assertEquals(4, karaokeProgress(line, 2500, -1))
    }

    @Test
    fun pagingUsesOffsetsInTheOriginalTextAndNeverSplitsASurrogatePair() {
        val text = "abc  🎵x xyz"
        val starts = intArrayOf(0, 5, 9)
        assertEquals(KaraokePage("abc", 3, "🎵x"), karaokePage(text, 4, starts))
        assertEquals(KaraokePage("🎵x", 0, "xyz"), karaokePage(text, 6, starts))
        assertEquals(KaraokePage("🎵x", 2, "xyz"), karaokePage(text, 7, starts))
        assertEquals(KaraokePage("xyz", 3, null), karaokePage(text, 12, starts))
        assertEquals(KaraokePage("abc", 0, "🎵x"), karaokePage(text, 0, starts))
    }

    @Test
    fun followsSeeksAndKeepsGaps() {
        val rows = listOf(LyricLine(500, "First"), LyricLine(2000, ""), LyricLine(5000, "Second"))
        fun at(position: Long) = widgetLyricFrame("Title", "Artist", rows, position, true, false)
        assertEquals("First", at(0).next)
        assertEquals("First", at(500).current)
        assertEquals("Second", at(500).next)
        assertEquals("♪", at(4000).current)
        assertNull(at(5000).next)
        assertEquals("First", at(1500).current)
    }

    @Test
    fun hidesUntimedAndDisabledLyrics() {
        val rows = listOf(LyricLine(0, "Plain"))
        assertEquals(R.string.widget_lyrics_none, widgetLyricFrame("", "", rows, 0, true, false).status)
        assertNull(widgetLyricFrame("", "", rows, 0, false, false).current)
    }
}
