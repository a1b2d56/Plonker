package com.music.bitchord.data

import com.music.bitchord.data.lyrics.LrcRed
import com.music.bitchord.data.sources.TrackMatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MusicWordsTest {
    @Test
    fun vowelSignsAndConjunctsRemainDistinctInTrackIdentity() {
        for (titles in listOf(listOf("কি", "কা", "কু"), listOf("कि", "का", "कु"), listOf("कष", "क्ष", "क्\u200Cष"))) {
            assertEquals(titles, titles.map { TrackMatcher.parseTitle(it).core })
        }
        assertEquals("नदी", TrackMatcher.parseTitle("नदी (Official Audio)").core)
        assertEquals("", TrackMatcher.parseTitle("🎧️ \u200D \u0301").core)
        assertEquals("café", TrackMatcher.parseTitle("cafe\u0301").core)
    }

    @Test
    fun lyricFallbackKeepsInternalMarksAndDropsUnattachedOnes() {
        assertEquals("নদী फूल", "🎧️ নদী—फूल".replace(MUSIC_WORD_SEPARATORS, " ").trim())
        assertEquals("می\u200Cروم", "می\u200Cروم".replace(MUSIC_WORD_SEPARATORS, " "))
    }

    @Test
    fun lyricLookupRejectsWrongVowelsButStillToleratesLatinAccents() {
        val hit = LrcRed.Hit(isrc = "USABC2600001", title = "কি", artist = "Café", duration = 181.0)
        assertNull(LrcRed.best(listOf(hit), "কা", "Cafe", 181_000))
        assertEquals(hit, LrcRed.best(listOf(hit), "কি", "Cafe", 181_000))
        assertNull(LrcRed.best(listOf(hit.copy(title = "!")), "...", "Café", 181_000))
    }
}
