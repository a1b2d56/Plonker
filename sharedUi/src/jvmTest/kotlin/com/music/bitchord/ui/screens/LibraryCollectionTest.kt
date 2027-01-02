package com.music.bitchord.ui.screens

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.PlaylistTags
import com.music.bitchord.data.model.ShelfItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LibraryCollectionTest {
    private val drive = ShelfItem("Drive", "Sam", null, null, "VL1")
    private val night = drive.copy(title = "Night", browseId = "VL2")
    private val playlists = HomeShelf("Playlists", listOf(drive, night))
    private val tags = PlaylistTags().added("Playlists", drive.browseId, id = "tag")

    @Test
    fun openingAfterASearchCanRecoverAllRowsAndLiveChanges() {
        val source = LibrarySegment.Playlists.collections(listOf(playlists), "Device", null, true).single()
        val index = LibraryShelfIndex(source.resolve(listOf(playlists), emptyList(), tags).items)
        assertEquals(listOf(drive), index.rows("drive").map { it.item })
        assertEquals(playlists.items, index.rows("").map { it.item })
        val changed = playlists.copy(items = listOf(night))
        assertEquals(changed, source.resolve(listOf(changed), emptyList(), tags))
        assertTrue(source.resolve(emptyList(), emptyList(), tags).items.isEmpty())
    }

    @Test
    fun aTagNamedPlaylistsCannotCreateAnUntaggedPlaylistOrExposeOtherRows() {
        val shelves = listOf(playlists, HomeShelf("Podcasts", listOf(night)))
        val (subset, podcasts) = LibrarySegment.Playlists.collections(shelves, "Device", tags.tags.single(), true)
        assertFalse(subset.canCreatePlaylist)
        assertEquals(listOf(drive), subset.resolve(shelves, emptyList(), tags).items)
        assertTrue(podcasts.resolve(shelves, emptyList(), tags).items.isEmpty())
        assertTrue(subset.resolve(shelves, emptyList(), PlaylistTags()).items.isEmpty())
    }

    @Test
    fun onlyArtistCollectionsSuppressTheBrowseMenu() {
        val shelves = listOf(HomeShelf("Artists", listOf(drive)), HomeShelf("Subscriptions", listOf(night)))
        val artists = LibrarySegment.Artists.collections(shelves, "Device", null, true)
        assertEquals(2, artists.size)
        assertTrue(artists.all { it.artistShelf })
        assertFalse(LibraryCollection("Artists", source = null).artistShelf)
        assertFalse(LibraryCollection("Artists", source = "Playlists", tagId = "tag").artistShelf)
    }

    @Test
    fun deviceContentAndOtherSegmentsIgnoreTheSelectedPlaylistTag() {
        val album = HomeShelf("Albums", listOf(night))
        val device = LibrarySegment.Device.collections(listOf(album), "Albums", tags.tags.single(), false).single()
        assertEquals(listOf(drive), device.resolve(listOf(album), listOf(drive), tags).items)
        val albums = LibrarySegment.Albums.collections(listOf(album), "Device", tags.tags.single(), true).single()
        assertEquals(album, albums.resolve(listOf(album), listOf(drive), tags))
        assertFalse(device.canCreatePlaylist)
        assertTrue(LibrarySegment.Playlists.collections(emptyList(), "Device", null, false).single().canCreatePlaylist)
    }
}
