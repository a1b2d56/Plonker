package com.music.bitchord.ui.screens

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImportedPlaylistCardsTest {
    @Test
    fun sameTitlesKeepIndependentDestinationsAndTheFirstUsableCover() {
        val first = Song("one", "One", "Artist", " ")
        val second = first.copy(videoId = "two", thumbnailUrl = "cover-2")
        val items = listOf(
            LocalPlaylist("a", "Trip", listOf(first, second, second.copy(thumbnailUrl = "cover-3"))),
            LocalPlaylist("b", "Trip", emptyList()),
        )
        val cards = importedPlaylistCards(items) { "count=$it" }
        assertEquals(items.map { it.browseId }, cards.map { it.browseId })
        assertEquals(listOf("count=3", "count=0"), cards.map { it.subtitle })
        assertEquals("cover-2", cards.first().thumbnailUrl)
        assertNull(cards.last().thumbnailUrl)
    }

    @Test
    fun aRenamedPlaylistAndNewLanguageReplaceTheOldLabels() {
        val list = LocalPlaylist("a", "Old", emptyList())
        val before = importedPlaylistCards(listOf(list)) { "English" }.single()
        val after = importedPlaylistCards(listOf(list.copy(title = "New"))) { "Deutsch" }.single()
        assertEquals(before.browseId, after.browseId)
        assertEquals("New", after.title)
        assertEquals("Deutsch", after.subtitle)
    }
}
