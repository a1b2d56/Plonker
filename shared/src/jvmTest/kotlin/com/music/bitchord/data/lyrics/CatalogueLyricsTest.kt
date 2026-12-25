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

    @Test
    fun deezerUsesSecondsAndRejectsOtherEdits() = runBlocking {
        val result = CatalogueLyrics.deezer("Sample", "Example", 180_000L) { url ->
            when (url.host) {
                "api.deezer.com" -> """
                    {"data":[
                      {"id":4,"title":"Sample (Live)","artist":{"name":"Example"},"duration":180},
                      {"id":5,"title":"Sample","artist":{"name":"Example"},"duration":181}
                    ]}
                """
                "lyrics.paxsenix.org" -> {
                    assertEquals("5", url.queryParameter("id"))
                    """{"lyrics_text":"[00:01.20]Sample"}"""
                }
                else -> error("Unexpected lookup")
            }
        }
        assertEquals(1200L, result!!.first().timeMs)
        val mismatch = CatalogueLyrics.deezer("Sample", "Example", 180_000L) { url ->
            assertEquals("api.deezer.com", url.host)
            """{"data":[{"id":2,"title":"Sample","artist":{"name":"Example"},"duration":75}]}"""
        }
        assertNull(mismatch)
    }

    @Test
    fun qqMusicChecksSuggestedVersionsAndDecodesTimedText() = runBlocking {
        val result = CatalogueLyrics.qqMusic("Sample", "Example", 210_000L) { url ->
            assertEquals("c.y.qq.com", url.host)
            when (url.pathSegments.last()) {
                "smartbox_new.fcg" -> """
                    {"code":0,"data":{"song":{"itemlist":[
                      {"mid":"a","id":1,"name":"Sample","singer":"Example"},
                      {"mid":"b","id":2,"name":"Sample","singer":"Example/Guest"}
                    ]}}}
                """
                "fcg_play_single_song.fcg" -> if (url.queryParameter("songmid") == "a") {
                    """{"code":0,"data":[{"interval":150}]}"""
                } else {
                    """{"code":0,"data":[{"interval":210}]}"""
                }
                "fcg_query_lyric_new.fcg" -> {
                    assertEquals("b", url.queryParameter("songmid"))
                    val encoded = java.util.Base64.getEncoder().encodeToString("[00:02.00]Sample".toByteArray())
                    """{"code":0,"retcode":0,"lyric":"$encoded"}"""
                }
                else -> error("Unexpected lookup")
            }
        }
        assertEquals("Sample", result!!.first().text)
        assertEquals(2000L, result.first().timeMs)
    }
}
