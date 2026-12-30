package com.music.bitchord.ui.tv.screens

import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class TvSearchRowsTest {
    private val artist = SearchResult.Browse(BrowseItem("a", "Artist", "", null, BrowseType.ARTIST))
    private val song = SearchResult.Track(Song("s", "Single", "Artist", null))

    /** Capture what the list would display without a device or a running composition. */
    private fun gridKeys(vararg rows: SearchResult): List<Any> {
        val keys = mutableListOf<Any>()
        val scope = object : LazyListScope {
            override fun items(
                count: Int,
                key: ((index: Int) -> Any)?,
                contentType: (index: Int) -> Any?,
                itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
            ) {
                repeat(count) { keys.add(requireNotNull(key)(it)) }
            }
        }
        scope.filteredResults(rows.toList(), onPlaySong = {}, onOpen = {}, onSongMenu = {})
        return keys
    }

    @Test fun singleArtist() = assertEquals(listOf("frow:a"), gridKeys(artist))
    @Test fun singleTrack() = assertEquals(listOf("fsong:s"), gridKeys(song))
    @Test fun promotedSongAndArtist() = assertEquals(
        listOf("fsong:s", "frow:a"),
        gridKeys(SearchResult.TopTrack(song.song), artist),
    )
    @Test fun empty() = assertEquals(emptyList<Any>(), gridKeys())
}
