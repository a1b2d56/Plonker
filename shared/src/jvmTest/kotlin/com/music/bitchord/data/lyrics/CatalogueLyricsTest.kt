package com.music.bitchord.data.lyrics

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CatalogueLyricsTest {
    @Test
    fun zarzUsesTheClosestRecordingAndKeepsSyllables() = runBlocking {
        val lines = CatalogueLyrics.zarz("Sample", "Example", 120_000) { url ->
            when (url.host) {
                "itunes.apple.com" -> """
                    {"results":[
                      {"trackId":1,"trackName":"Sample","artistName":"Other","trackTimeMillis":120000},
                      {"trackId":2,"trackName":"Sample","artistName":"Example","trackTimeMillis":127000},
                      {"trackId":3,"trackName":"Sample","artistName":"Example","trackTimeMillis":120500}
                    ]}
                """
                "api.zarz.moe" -> {
                    assertEquals("3", url.queryParameter("id"))
                    """{"type":"Syllable","content":[{"timestamp":300,"text":[
                      {"timestamp":300,"text":"Sam","part":true},
                      {"timestamp":500,"text":"ple","endtime":900}]}]}"""
                }
                else -> error("Unexpected catalogue")
            }
        }
        val word = lines!!.first().words.single()
        assertEquals("Sample", word.text)
        assertEquals(900L, word.endMs)
        assertEquals(2, word.syllables.size)
        assertNull(CatalogueLyrics.parsePayload("""{"error":"missing","plain":"Invalid"}"""))
    }
}
