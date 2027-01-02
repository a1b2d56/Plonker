package com.music.bitchord.data.lyrics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LrcLibMatchTest {
    private fun row(
        title: String = "Demo",
        artist: String = "Sample",
        seconds: String = "120",
        text: String = "[00:01.25]fixture",
    ) = """{"trackName":"$title","artistName":"$artist","duration":$seconds,"syncedLyrics":"$text"}"""

    @Test fun directLookupKeepsTheEditionAndAcceptsEquivalentCredits() = runBlocking {
        val lines = LrcLib.lyrics("Demo [Remix] (Official Video)", "Sámple - Topic", 120_050) { url ->
            assertEquals("/api/get", url.encodedPath)
            assertEquals("Demo [Remix]", url.queryParameter("track_name"))
            assertEquals("Sámple", url.queryParameter("artist_name"))
            row(title = "Demo (Remix)", artist = "Sample feat. Guest")
        }
        assertEquals(1_250L, lines?.first()?.timeMs)
    }

    @Test fun searchSkipsWrongCreditsEditsLengthsAndBrokenTimestamps() = runBlocking {
        val lines = LrcLib.lyrics("Demo", "Sample", 120_500) { url ->
            if (url.encodedPath == "/api/get") row(seconds = "186") else listOf(
                row(artist = "Different"),
                row(title = "Demo [Live]"),
                row(seconds = "120.5", text = "untimed"),
                row(seconds = "null"),
                row(seconds = "119", text = "[00:02]second"),
                row(seconds = "120.7", text = "[00:03]closest"),
            ).joinToString(",", "[", "]")
        }
        assertEquals("closest", lines?.first()?.text)
    }

    @Test fun creditCleanupPreservesEditionsAndDropsOnlyRecognizedUploadLabels() {
        assertEquals("Demo (Live)", "Demo feat. Guest (Live) | Official Video".forLyricsSearch())
        assertEquals("Demo [Mix]", "Demo ft. Guest [Mix] — Official Music Video".forLyricsSearch())
        assertEquals("Demo - Radio Edit", "Demo featuring Guest - Radio Edit".forLyricsSearch())
        assertEquals("Demo | Acoustic", "Demo | Acoustic".forLyricsSearch())
        assertEquals("Demo", "Demo | [Official Video]".forLyricsSearch())
        assertEquals("Demo", "Demo (Lyrical)".forLyricsSearch())
    }

    @Test fun mismatchesInEitherLookupDoNotWinByDefault() = runBlocking {
        for (candidate in listOf(row(artist = "Wrong"), row(title = "Demo (Remix)"),
            row(seconds = "128.01"), row(seconds = "0"), row(seconds = "null"), row(seconds = "\"NaN\""))) {
            val result = LrcLib.lyrics("Demo", "Sample", 120_000) { url ->
                if (url.encodedPath == "/api/get") candidate else "[$candidate]"
            }
            assertNull(result)
        }
        assertTrue(CatalogueLyrics.matches("गीत", "Sample", "गीत", "Sample"))
        assertFalse(CatalogueLyrics.matches("गीत", "Sample", "गत", "Sample"))
    }

    @Test fun unknownLengthDoesNotPreferTheShortestResult() = runBlocking {
        val lines = LrcLib.lyrics("Demo", "Sample", 0) { url ->
            assertEquals("/api/search", url.encodedPath)
            "[${row()},${row(seconds = "60", text = "[00:05]short")}]"
        }
        assertEquals("fixture", lines?.first()?.text)
    }

    @Test fun networkFailuresAndCancellationAreNotCompletedMisses() {
        for (failure in listOf(IOException("offline"), CancellationException("cancelled"))) {
            var calls = 0
            val thrown = assertFailsWith<Exception> {
                runBlocking { LrcLib.lyrics("Demo", "Sample", 120_000) { calls++; throw failure } }
            }
            assertEquals(failure::class, thrown::class)
            assertEquals(1, calls)
        }
    }
}
