package com.music.bitchord.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryWidgetTest {
    @Test
    fun pinOrderSurvivesMissingAndDuplicateLists() {
        val shortcuts = libraryShortcuts(
            pins = listOf("saved", "missing", "remote"),
            titles = mapOf("remote" to "Pinned", "saved" to "Old name"),
            device = listOf(PlaylistShortcut("other", "Other"), PlaylistShortcut("saved", "Renamed")),
        )
        assertEquals(listOf("Renamed", "Pinned", "Other"), shortcuts.map { it.title })
    }

    @Test
    fun gridKeepsAllFivePinsBeforeFillingLastSlot() {
        val pins = (1..5).map { "pin$it" }
        val device = (1..5).map { PlaylistShortcut("device$it", "Example $it") }
        assertEquals(pins + "device1", libraryShortcuts(pins, pins.associateWith { it }, device).map { it.id })
    }
}
