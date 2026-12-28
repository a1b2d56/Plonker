package com.music.bitchord

import com.music.bitchord.data.LocalGroup
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.screens.LocalFolderState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LocalFolderStateTest {
    private fun song(id: String) = Song(videoId = id, title = id, artist = "Artist", thumbnailUrl = null)
    private fun album(name: String, vararg ids: String) =
        LocalGroup(name, name, "", null, BrowseType.ALBUM, ids.map(::song))

    @Test fun selectAllAddsMatchesAndKeepsEarlierPicks() {
        val state = LocalFolderState()
        val folder = listOf(song("picked"), song("hidden"), song("match"))
        state.select(folder.first())
        state.selectAll(folder.filter { it.title == "match" })
        state.selectAll(emptyList())
        assertEquals(setOf("picked", "match"), state.selectedIds)
    }

    @Test fun deselectingAnAlbumKeepsTracksInOtherSelectedReleases() {
        val state = LocalFolderState()
        val first = album("first", "a", "b")
        val second = album("second", "b", "c")
        val visible = listOf(first, second)
        state.selectAll(visible.flatMap { it.songs }, visible)
        assertEquals(setOf("a", "b", "c"), state.selectedIds)
        assertEquals(setOf("first", "second"), state.selectedGroups)
        state.toggle(first)
        assertEquals(setOf("b", "c"), state.selectedIds)
        state.toggle(song("c"))
        assertEquals(setOf("b"), state.selectedIds)
        assertEquals(emptySet<String>(), state.selectedGroups)
        state.clear()
        assertFalse(state.selecting)
    }
}
