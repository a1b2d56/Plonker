package com.music.bitchord.data.lyrics

import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LastWaveLyricsTest {
    @Test
    fun missingWordEndsAndDuetLines() {
        val sample = """
            {"durationMs":4500, "lines":[
              {"start":2900,"text":"Second","vocalist":"v2"},
              {"start":400,"text":"Sample one","words":[
                {"start":400,"text":"Sam"},{"start":650,"text":"ple"},{"start":940,"text":"one"}
              ]},
              {"start":1250,"text":"Backing","isBg":true}
            ]}
        """.trimIndent()
        val lines = LastWaveLyrics.parse(sample, 4_500L)!!
        assertEquals(listOf("Sample", "one"), lines.first().words.map { it.text })
        assertEquals(940L, lines.first().words.first().endMs)
        assertEquals(2_900L, lines.first().words.last().endMs)
        assertEquals("Backing", lines.first().background?.text)
        assertEquals(LyricAlignment.End, lines.last().alignment)
        assertNull(LastWaveLyrics.parse(sample, 120_000L))
        assertNull(LastWaveLyrics.parse("""{"error":"missing"}""", 0))
    }

    @Test
    fun higherPriorityMatchSkipsExtraCatalogues() = runBlocking {
        val extraStarts = AtomicInteger()
        val order = listOf(LyricsSource.LRCLIB, LyricsSource.LASTWAVE)
        val result = LyricsRepository.lyricsWith(
            videoId = "fixture",
            title = "Test",
            artist = "Example",
            durationMs = 10_000,
            sources = order.toSet(),
            order = order,
            rememberMisses = false,
            identifyTrack = { _, _, _, _ -> null },
            fetchSource = { source, _, _, _, _, _, _, _, _ ->
                if (source != LyricsSource.LRCLIB) extraStarts.incrementAndGet()
                listOf(LyricLine(300, "Sample"))
            },
        )
        assertEquals(LyricsSource.LRCLIB, result?.source)
        assertEquals(0, extraStarts.get())
    }
}
