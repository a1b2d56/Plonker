package com.music.bitchord.ui.screens

import com.music.bitchord.data.model.MusicSearchIndex
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.settings.LibrarySort

internal data class LibraryCard(val key: String, val item: ShelfItem)

/** Assign keys before filtering or sorting, including for repeated cards in a feed. */
internal class LibraryShelfIndex(items: List<ShelfItem>) {
    private val cards: List<LibraryCard>
    init {
        val seen = mutableMapOf<String, Int>()
        cards = items.map { item ->
            val id = item.browseId?.let { "browse:$it" }
                ?: item.videoId?.let { "video:$it" }
                ?: "title:${item.title}"
            val occurrence = seen[id] ?: 0
            seen[id] = occurrence + 1
            LibraryCard("$id:$occurrence", item)
        }
    }

    private val search by lazy { MusicSearchIndex(cards) { "${it.item.title} ${it.item.subtitle}" } }

    fun rows(
        query: String = "",
        pins: List<String> = emptyList(),
        sort: LibrarySort = LibrarySort.DEFAULT,
    ): List<LibraryCard> {
        val matches = if (query.isBlank()) cards else search.matching(query)
        return when (sort) {
            LibrarySort.DEFAULT -> matches.pinsFirst(pins)
            LibrarySort.TITLE_ASC -> matches.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.item.title })
            LibrarySort.TITLE_DESC -> matches.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.item.title })
        }
    }

    private fun List<LibraryCard>.pinsFirst(pins: List<String>): List<LibraryCard> {
        if (pins.isEmpty()) return this
        val ranks = pins.distinct().withIndex().associate { it.value to it.index }
        val (pinned, rest) = partition { it.item.browseId in ranks }
        if (pinned.isEmpty()) return this
        return pinned.sortedBy { ranks[it.item.browseId] } + rest
    }
}
