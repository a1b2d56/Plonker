package com.music.bitchord.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetEmptyStateTest {

    @Test
    fun `empty snapshot hides the track and disables transport`() {
        val empty = MediaWidgetSnapshot.EMPTY
        assertFalse(empty.hasTrack)
        assertNull(empty.mediaId)
        assertFalse(empty.isPlaying)
        assertFalse(empty.hasPrevious)
        assertFalse(empty.hasNext)
        assertFalse(empty.isLiked)
        assertFalse(empty.canLike)
        assertNull(empty.nextTitle)
        assertNull(empty.progress)
    }

    @Test
    fun `progress is clamped and omitted for unknown duration`() {
        assertNull(MediaWidgetSnapshot.progressOf(300, -1))
        assertNull(MediaWidgetSnapshot.progressOf(300, 0))
        assertEquals(0, MediaWidgetSnapshot.progressOf(-1, 10_000))
        assertEquals(425, MediaWidgetSnapshot.progressOf(4_250, 10_000))
        assertEquals(1000, MediaWidgetSnapshot.progressOf(11_000, 10_000))
    }
}
