package com.music.bitchord.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaWidgetLayoutTest {
    @Test fun pickerSizesKeepTheirOriginalLayout() {
        val square = MediaWidgetLayout(110, 110)
        assertFalse(square.classicWide)
        assertFalse(square.stackedArtist)
        val landscape = MediaWidgetLayout(250, 110)
        assertTrue(landscape.classicWide)
        assertFalse(landscape.stackedArtist)
    }

    @Test fun growingVerticallyAddsArtistAboveTheTransport() {
        assertFalse(MediaWidgetLayout(110, 179).stackedArtist)
        assertTrue(MediaWidgetLayout(110, 180).stackedArtist)
        assertTrue(MediaWidgetLayout(250, 250).stackedArtist)
        val portrait = MediaWidgetLayout(220, 280)
        assertTrue(portrait.stackedArtist)
        assertFalse(portrait.classicWide)
        // Up Next has its own row for controls, so it can still show like and shuffle.
        assertTrue(portrait.wide)
        assertTrue(MediaWidgetLayout(280, 220).classicWide)
    }

    @Test fun narrowLandscapeLayoutsStillProtectTheTitle() {
        assertFalse(MediaWidgetLayout(214, 110).classicWide)
        assertTrue(MediaWidgetLayout(215, 110).classicWide)
    }
}
