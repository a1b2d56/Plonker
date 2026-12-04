package com.music.bitchord

// Ported from BitChord (github.com/kushagrasinghx/BitChord, GPL-3.0).

import com.music.bitchord.ui.player.lyrics.LyricsShareLine
import com.music.bitchord.ui.player.shareTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The lyrics share video's clock: which stretches of the song play, and when each line lights. */
class LyricsShareTimelineTest {
    private fun line(text: String, start: Long?, end: Long?) =
        LyricsShareLine(text = text, subText = null, startMs = start, endMs = end)

    private val gap = LyricsShareLine(text = "", subText = null, isGap = true)

    @Test
    fun unsyncedLyricsMakeNoTimeline() =
        assertNull(shareTimeline(listOf(line("a", null, null), line("b", null, null))))

    @Test
    fun linesThatRunOnPlayAsOneTakeAndASkipCutsStraightAcross() {
        val timeline = shareTimeline(
            listOf(line("a", 1_000, 3_000), line("b", 3_000, 5_000), gap, line("c", 10_000, 12_000)),
        )!!
        assertEquals(listOf(1_000L to 5_000L, 10_000L to 12_000L), timeline.segments)
        assertEquals(6_000L, timeline.durationMs)
        assertEquals(listOf(0, 1, 3), timeline.windows.map { it.line })
        assertEquals(listOf(0L, 2_000_000L, 4_000_000L), timeline.windows.map { it.fromUs })
        assertEquals(1_000L, timeline.trackMsAt(0))
        assertEquals(3_500L, timeline.trackMsAt(2_500_000))
        assertEquals(10_500L, timeline.trackMsAt(4_500_000))
        assertEquals(12_000L, timeline.trackMsAt(7_000_000))
    }

    @Test
    fun theVideoStopsAtAMinute() {
        val timeline = shareTimeline(listOf(line("a", 0, 50_000), line("b", 60_000, 80_000)))!!
        assertEquals(60_000L, timeline.durationMs)
        assertEquals(60_000L to 70_000L, timeline.segments.last())
    }

    @Test
    fun aBlinkOfALineIsAStampGlitchAndIsLeftOut() {
        val timeline = shareTimeline(listOf(line("a", 1_000, 1_200), line("b", 2_000, 4_000)))!!
        assertEquals(listOf(1), timeline.windows.map { it.line })
        assertEquals(2_000L, timeline.durationMs)
    }
}
