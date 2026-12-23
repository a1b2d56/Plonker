package com.music.bitchord.data.canvas

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CanvasMatchingTest {

    @Test
    fun normalizeForMatchPreservesNonLatinScripts() {
        assertEquals("夜に駆ける", "夜に駆ける！".normalizeForMatch())
        assertEquals("사랑해", "사랑해 (Love)".normalizeForMatch().substringBefore(" "))
        assertEquals("तुम ही हो", "तुम ही हो".normalizeForMatch())
        assertEquals("привет мир", "Привет, мир!".normalizeForMatch())
        assertTrue(CanvasArtwork(url = "https://x/c.mp4", title = "夜に駆ける", artist = "YOASOBI").matches("夜に駆ける", "YOASOBI", null))
        assertFalse(CanvasArtwork(url = "https://x/c.mp4", title = "群青", artist = "YOASOBI").matches("夜に駆ける", "YOASOBI", null))
    }

    @Test
    fun stripsVideoNoiseFilmCreditsAndLeadingArtist() {
        val artwork = CanvasArtwork(url = "https://x/c.mp4", title = "Blinding Lights", artist = "The Weeknd")
        assertTrue(artwork.matches("The Weeknd - Blinding Lights (Official Music Video) [4K]", "The Weeknd", null))
        assertTrue(artwork.matches("Blinding Lights (Lyrics) | Official Video", "The Weeknd", null))
        assertTrue(artwork.matches("Blinding Lights (Visualizer)", "The Weeknd", null))
        assertTrue(sameRecordingTitle("Kesariya (From \"Brahmastra\")", "Kesariya"))
        assertTrue(sameRecordingTitle("Kesariya - From Brahmastra", "Kesariya"))
    }

    @Test
    fun acceptsFeatureAndReleaseSuffixesButRejectsRemixesAndLiveCuts() {
        assertTrue(sameRecordingTitle("Song (feat. A, B, C, D)", "Song"))
        assertTrue(sameRecordingTitle("Song (2024 Remaster)", "Song"))
        assertFalse(sameRecordingTitle("Song (Remix)", "Song"))
        assertFalse(sameRecordingTitle("Song (Live)", "Song"))
        assertFalse(sameRecordingTitle("Song (Acoustic)", "Song"))
    }
}
