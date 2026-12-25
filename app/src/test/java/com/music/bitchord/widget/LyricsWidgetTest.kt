package com.music.bitchord.widget

import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsWidgetTest {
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
