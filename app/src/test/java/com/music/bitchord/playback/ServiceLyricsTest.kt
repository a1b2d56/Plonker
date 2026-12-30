package com.music.bitchord.playback

import com.music.bitchord.data.lyrics.LyricLine
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** What the notification's subtitle shows as a song plays. */
class ServiceLyricsTest {

    private val lines = listOf(
        LyricLine(timeMs = 5_000L, text = "First line"),
        LyricLine(timeMs = 9_000L, text = ""),
        LyricLine(timeMs = 12_000L, text = "Second line"),
        LyricLine(timeMs = 15_000L, text = "   "),
    )

    @Test
    fun `the line being sung, with a note`() {
        assertEquals("♪ First line", lyricSubtitle(lines, 5_000L, "Artist"))
        assertEquals("♪ First line", lyricSubtitle(lines, 8_999L, "Artist"))
        assertEquals("♪ Second line", lyricSubtitle(lines, 12_500L, "Artist"))
    }

    @Test
    fun `the artist before the first line and in a gap`() {
        assertEquals("Artist", lyricSubtitle(lines, 0L, "Artist"))
        assertEquals("Artist", lyricSubtitle(lines, 10_000L, "Artist"))
        assertEquals("Artist", lyricSubtitle(lines, 16_000L, "Artist"))
    }

    @Test
    fun `the artist with no synced lyrics`() {
        assertEquals("Artist", lyricSubtitle(null, 6_000L, "Artist"))
        assertEquals("Artist", lyricSubtitle(emptyList(), 6_000L, "Artist"))
        val plain = listOf(LyricLine(0, "First"), LyricLine(0, "Last"))
        assertEquals("Artist", lyricSubtitle(plain, 6_000L, "Artist"))
    }

    @Test
    fun theCurrentPlayersProviderWinsOverTheBackgroundLookup() {
        val picked = OriginOsMusicCard.PlayerLyrics("one", lines)
        val fallback = OriginOsMusicCard.PlayerLyrics("one", lines.drop(1))
        assertSame(picked, currentTrackLyrics("one", picked, fallback))
        assertSame(fallback, currentTrackLyrics("one", picked.copy(trackKey = "old"), fallback))
        assertNull(currentTrackLyrics("two", picked, fallback))
        assertNull(currentTrackLyrics(null, picked, fallback))
    }

    @Test
    fun delayedLockScreenUpdateCannotAttachOldLinesToANewTrack() = runTest {
        var active: String? = "one"
        val picked = OriginOsMusicCard.PlayerLyrics("one", lines)
        val pending = async(start = CoroutineStart.UNDISPATCHED) {
            picked.originTextWhenCurrent(settle = true) { active }
        }
        active = "two"
        assertNull(pending.await())
        active = null
        assertNull(picked.originTextWhenCurrent(settle = true) { active })
        assertEquals(OriginOsMusicCard.lrcOf(lines), picked.originTextWhenCurrent(settle = true) { "one" })
    }

    @Test
    fun notificationRespectsTimingAdjustmentsIncludingASyncedFirstLineAtZero() {
        val fromStart = listOf(LyricLine(0, "Start")) + lines
        assertEquals("Artist", lyricSubtitle(fromStart, 200, "Artist", offsetMs = 500))
        assertEquals("♪ Start", lyricSubtitle(fromStart, 500, "Artist", offsetMs = 500))
        assertEquals("♪ First line", lyricSubtitle(lines, 4_500, "Artist", offsetMs = -500))
        assertEquals("Artist", lyricSubtitle(lines, 9_500, "Artist", offsetMs = 500))
    }
}
