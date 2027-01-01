package com.music.bitchord.data.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TtmlTimingTest {
    @Test
    fun roundsDecimalSecondsAndRejectsInvalidTimes() {
        assertEquals(1005L, TtmlLyrics.time("1.005s"))
        assertEquals(61005L, TtmlLyrics.time("01:01.005"))
        assertEquals(250L, TtmlLyrics.time(".25s"))
        for (invalid in listOf("NaN", "Infinity", "-42ms", "1:61", "2:90:01", "1e9s", "1:2ms")) {
            assertNull(TtmlLyrics.time(invalid), invalid)
        }
    }

    @Test
    fun lineLyricsRespectBreaksAndExcludeOtherCaptions() {
        val ttml = """<tt xmlns:ttm="urn:test"><body><div>
            <p begin="1.005s" dur="750ms">first<br/>second<span ttm:role="x-translation">other</span></p>
            <p begin="1.005s" ttm:role="x-roman">duplicate</p>
            <p begin="2s" dur=".5s"><![CDATA[third]]></p>
        </div></body></tt>"""
        val lines = TtmlLyrics.parse(ttml)
        assertEquals(listOf("first second", "third"), lines.map { it.text })
        assertEquals(listOf(1755L, 2500L), lines.map { it.sungUntilMs })
    }

    @Test
    fun honorsWordDurationAndExplicitEnd() {
        val ttml = """<tt><body><p begin="1s"><span begin="1s" dur="250ms">one </span><span begin="1.25s" end="1.8s" dur="2s">two</span></p></body></tt>"""
        assertEquals(listOf(1250L, 1800L), TtmlLyrics.parse(ttml).single().words.map { it.endMs })
    }

    @Test
    fun refusesDeclarationsAndExcessiveNesting() {
        val valid = "<tt><body><p begin=\"1s\">one</p></body></tt>"
        assertTrue(TtmlLyrics.parse("<!DOCTYPE tt>$valid").isEmpty())
        assertTrue(TtmlLyrics.parse("<tt><p begin=\"1s\">" + "<span>".repeat(100) +
            "text" + "</span>".repeat(100) + "</p></tt>").isEmpty())
    }
}
