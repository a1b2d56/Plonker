package com.music.bitchord.data.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SubtitleLyricsTest {
    @Test
    fun srtSortsNumberedCuesAndKeepsBreaksAndEndTimes() {
        val source = """2
            |00:00:08,005 --> 00:00:09,300
            |second
            |
            |1
            |00:00:01,250 --> 00:00:02,250
            |<i>first</i>
            |line &amp; text""".trimMargin().replace("\n", "\r\n")
        val lines = SubtitleLyrics.parse(source)
        assertEquals(listOf(1250L, 2250L, 8005L), lines.map { it.timeMs })
        assertEquals(listOf("first line & text", "", "second"), lines.map { it.text })
        assertEquals(9300L, lines.last().sungUntilMs)
        assertEquals(lines, ProviderLyrics.parse(source))
    }

    @Test
    fun vttReadsWordClocksAndSkipsNotesStylesAndSpeakerLabels() {
        val source = """WEBVTT

            |NOTE ignored
            |00:00.000 --> 00:01.000
            |comment
            |
            |STYLE
            |::cue { color: red }
            |
            |caption
            |00:01.005 --> 00:03.050 align:start position:50%
            |<v Speaker><c.first>one</c> <00:02.015><b>two</b></v>""".trimMargin()
        val line = SubtitleLyrics.parse(source).single()
        assertEquals("one two", line.text)
        assertEquals(listOf(1005L, 2015L), line.words.map { it.startMs })
        assertEquals(listOf(2015L, 3050L), line.words.map { it.endMs })
        assertEquals(line, ProviderLyrics.parse(source)?.single())
    }

    @Test
    fun brokenInlineClocksKeepTheLineButDoNotHighlightOutOfRangeWords() {
        val line = SubtitleLyrics.parse("00:01.000 --> 00:02.000\none <00:04.000>two").single()
        assertEquals("one two", line.text)
        assertTrue(line.words.isEmpty())
        assertEquals(2000L, line.sungUntilMs)
    }

    @Test
    fun invalidAndOversizedCuesDoNotHideTheFollowingCue() {
        val raw = "00:02.500 --> 00:01.001\nreversed\n\n00:60.000 --> 00:62.000\ninvalid\n\n" +
            "00:01.000 --> 00:02.000\n" + "x".repeat(17_000) + "\n\n00:01.000 --> 00:02.000\nvalid"
        assertEquals("valid", SubtitleLyrics.parse(raw).single().text)
        assertTrue(SubtitleLyrics.parse("1\nno timing\ntext").isEmpty())
    }
}
