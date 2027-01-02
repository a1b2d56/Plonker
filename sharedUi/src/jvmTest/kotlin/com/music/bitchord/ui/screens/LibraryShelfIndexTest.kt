package com.music.bitchord.ui.screens

import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.settings.LibrarySort
import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryShelfIndexTest {
    private val album = ShelfItem("Café Lights", "Album • O’Connor", null, null, "same")
    private val playlist = ShelfItem("Road", "Playlist • 夜", null, null, "other")
    private val repeat = album.copy(title = "After Hours")
    private val feed = listOf(album, playlist, repeat, album)
    private val index = LibraryShelfIndex(feed)

    @Test
    fun pinsReorderEveryOccurrenceWithoutAddingOrLosingCards() {
        val rows = index.rows(pins = listOf("missing", "other", "other", "same"))
        assertEquals(listOf(playlist, album, repeat, album), rows.map { it.item })
        assertEquals(feed, index.rows().map { it.item })
    }

    @Test
    fun searchCombinesTitleAndOwnerAndKeepsTheOriginalKeys() {
        val all = index.rows()
        assertEquals(listOf(all[0], all[3]), index.rows("oconnor cafe"))
        assertEquals(listOf(all[1]), index.rows("夜 road"))
        assertEquals(emptyList(), index.rows("oconnor road"))
        assertEquals(all, index.rows("  "))
    }

    @Test
    fun explicitSortOverridesPinsAndPreservesTies() {
        val all = index.rows()
        val sorted = index.rows(pins = listOf("other"), sort = LibrarySort.TITLE_ASC)
        assertEquals(listOf(all[2], all[0], all[3], all[1]), sorted)
        assertEquals(listOf(all[0], all[3], all[2]), index.rows("album", sort = LibrarySort.TITLE_DESC))
    }

    @Test
    fun repeatedAndMissingIdsAndDifferentIdTypesAreDistinct() {
        val cards = feed + album.copy(browseId = null, videoId = album.browseId) +
            List(2) { album.copy(browseId = null) }
        assertEquals(cards.size, LibraryShelfIndex(cards).rows().distinctBy { it.key }.size)
    }
}
