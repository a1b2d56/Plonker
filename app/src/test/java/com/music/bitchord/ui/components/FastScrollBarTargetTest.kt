package com.music.bitchord.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class FastScrollBarTargetTest {

    @Test
    fun `endpoints map cleanly to first and last items`() {
        assertEquals(119, fastScrollTargetIndex(1f, 120))
        assertEquals(119, fastScrollTargetIndex(1.4f, 120))
        assertEquals(0, fastScrollTargetIndex(0f, 120))
        assertEquals(0, fastScrollTargetIndex(-0.3f, 120))
    }

    @Test
    fun `fractions map across the whole list`() {
        assertEquals(50, fastScrollTargetIndex(0.5f, 101))
        assertEquals(100, fastScrollTargetIndex(0.25f, 400))
        assertEquals(119, fastScrollTargetIndex(0.999f, 120))
        assertEquals(0, fastScrollTargetIndex(1f, 1))
        assertEquals(1, fastScrollTargetIndex(0.5f, 2))
    }

    @Test
    fun `progress tracks first visible row within scroll range`() {
        assertEquals(0f, fastScrollProgress(0, 101, 11), 0.0001f)
        assertEquals(0.5f, fastScrollProgress(45, 101, 11), 0.0001f)
        assertEquals(1f, fastScrollProgress(90, 101, 11), 0.0001f)
        assertEquals(1f, fastScrollProgress(97, 101, 11), 0.0001f)
        assertEquals(0f, fastScrollProgress(3, 5, 5), 0.0001f)
    }
}
