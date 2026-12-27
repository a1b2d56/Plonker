package com.music.bitchord.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackBookmarksTest {
    @Test
    fun storedPositionsAreUniqueOrderedAndIgnoreInvalidEntries() {
        assertEquals(listOf(0L, 8000L, 126000L), TrackBookmarks.decode("8000,bad,0,-1000,1,126000,8000"))
        assertEquals(emptyList<Long>(), TrackBookmarks.decode(null))
    }

    @Test
    fun timestampsMatchTheDisplayedSecondAndKeepAwayFromTheEnd() {
        assertEquals(0L, bookmarkPosition(0, 30_000))
        assertEquals(13_000L, bookmarkPosition(13_999, 30_000))
        assertEquals(29_000L, bookmarkPosition(30_249, 30_250))
        assertEquals(7_200_000L, bookmarkPosition(7_200_987, 9_000_000))
    }

    @Test
    fun invalidOrStalePositionsCannotSkipToTheNextTrack() {
        assertNull(bookmarkPosition(1_000, -1))
        assertNull(bookmarkPosition(-1, 30_000))
        assertNull(bookmarkPosition(0, 999))
        assertNull(bookmarkPosition(30_000, 30_000))
        assertNull(bookmarkPosition(80_000, 30_000))
    }
}
