package com.music.bitchord

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UiState
import com.music.bitchord.ui.navigation.filteredHomeFeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** A Home chip's feed goes through the same filters as the whole feed. */
class HomeChipFeedTest {

    private fun item(title: String, isVideo: Boolean = false, isExplicit: Boolean = false) = ShelfItem(
        title = title,
        subtitle = "",
        thumbnailUrl = null,
        videoId = title,
        browseId = null,
        isVideo = isVideo,
        isExplicit = isExplicit,
    )

    private val feed = UiState.Success(
        listOf(
            HomeShelf("Energize", listOf(item("song"), item("video", isVideo = true), item("explicit", isExplicit = true))),
            HomeShelf("Videos", listOf(item("only video", isVideo = true))),
        ),
    )

    @Test
    fun hidingRecentsLeavesTheOtherShelvesAndChipFeedAlone() {
        val recents = HomeShelf("Recents", listOf(item("played")))
        val keep = HomeShelf("More", listOf(item("available"), item("hidden", isExplicit = true)))
        val home = UiState.Success(listOf(recents, keep))
        val shown = filteredHomeFeed(home, hideExplicit = true, hideRecents = true) as UiState.Success
        assertEquals(listOf(keep.copy(items = keep.items.take(1))), shown.data)
        assertSame(home, filteredHomeFeed(home))
    }

    @Test
    fun withNoFilterOnTheFeedIsLeftAsItIs() {
        assertSame(feed, filteredHomeFeed(feed, hideVideos = false, hideExplicit = false))
    }

    @Test
    fun hiddenCardsComeOutAndAShelfLeftEmptyGoes() {
        val shown = filteredHomeFeed(feed, hideVideos = true, hideExplicit = true) as UiState.Success
        assertEquals(listOf("Energize"), shown.data.map { it.title })
        assertEquals(listOf("song"), shown.data.single().items.map { it.title })
    }

    @Test
    fun eachFilterWorksAlone() {
        val noVideos = filteredHomeFeed(feed, hideVideos = true, hideExplicit = false) as UiState.Success
        assertEquals(listOf(listOf("song", "explicit")), noVideos.data.map { shelf -> shelf.items.map { it.title } })
        val noExplicit = filteredHomeFeed(feed, hideVideos = false, hideExplicit = true) as UiState.Success
        assertEquals(
            listOf(listOf("song", "video"), listOf("only video")),
            noExplicit.data.map { shelf -> shelf.items.map { it.title } },
        )
    }

    @Test
    fun aFeedStillLoadingOrFailedIsLeftAsItIs() {
        assertEquals(UiState.Loading, filteredHomeFeed(UiState.Loading, hideVideos = true, hideExplicit = true))
        val failed = UiState.Error("No connection")
        assertSame(failed, filteredHomeFeed(failed, hideVideos = true, hideExplicit = true))
    }
}
