package com.music.bitchord.data.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class KaraokeFileTest {
    @Test
    fun textQrcKeepsParenthesesAndEscapedRowBreaks() {
        val raw = """<LyricInfo LyricContent="[1000,700]first (1000,300)(reply)(1300,400)&#13;&#10;[2000,500]second(2000,500)"/>"""
        val lines = KaraokeLrc.parse(raw)
        assertEquals(listOf("first (reply)", "second"), lines.map { it.text })
        assertEquals(listOf("first", "(reply)"), lines.first().words.map { it.text })
        assertEquals(1700L, lines.first().words.last().endMs)
    }

    @Test
    fun prefixedYrcClocksAllowNegativeFlagsAndKeepPunctuation() {
        val raw = "[1000,900](1000,400,-1)one (1400,500,0)(two)"
        val line = KaraokeLrc.parse(raw).single()
        assertEquals(listOf("one", "(two)"), line.words.map { it.text })
        assertEquals(listOf(1000L, 1400L), line.words.map { it.startMs })
    }

    @Test
    fun aLongUntimedRowIsNotKaraoke() {
        assertFalse(KaraokeLrc.looksLike("[1000,900]" + "x".repeat(100_000)))
    }
}
