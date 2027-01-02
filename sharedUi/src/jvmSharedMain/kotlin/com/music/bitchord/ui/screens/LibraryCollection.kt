package com.music.bitchord.ui.screens

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.PlaylistTag
import com.music.bitchord.data.model.PlaylistTags
import com.music.bitchord.data.model.ShelfItem

/** The route carries the source and optional tag. Filtering and pinning never change its contents. */
data class LibraryCollection(
    val title: String,
    internal val source: String? = title,
    private val tagId: String? = null,
) {
    val canCreatePlaylist: Boolean get() = source == PLAYLISTS && tagId == null
    val onDevice: Boolean get() = source == null
    internal val artistShelf: Boolean get() = source == "Artists" || source == "Subscriptions"

    internal fun resolve(shelves: List<HomeShelf>, deviceItems: List<ShelfItem>, tags: PlaylistTags): HomeShelf {
        if (source == null) return HomeShelf(title, deviceItems)
        val shelf = shelves.firstOrNull { it.title.equals(source, ignoreCase = true) }
            ?: return HomeShelf(title, emptyList())
        if (tagId == null) return shelf
        val tag = tags.tags.firstOrNull { it.id == tagId } ?: return HomeShelf(title, emptyList())
        val tagged = tags.tagged(shelf, tagId)
        return if (source == PLAYLISTS) tagged.copy(title = tag.name) else tagged
    }
}

internal fun LibrarySegment.collections(
    shelves: List<HomeShelf>,
    deviceTitle: String,
    tag: PlaylistTag?,
    signedIn: Boolean,
): List<LibraryCollection> {
    val sources = when (this) {
        LibrarySegment.Device -> return listOf(LibraryCollection(deviceTitle, source = null))
        LibrarySegment.Playlists -> listOf(PLAYLISTS, "Podcasts")
        LibrarySegment.Artists -> listOf("Artists", "Subscriptions")
        LibrarySegment.Albums -> listOf("Albums")
    }
    val filter = tag.takeIf { this == LibrarySegment.Playlists }
    return sources.mapNotNull { source ->
        val title = shelves.firstOrNull { it.title.equals(source, ignoreCase = true) }?.title
            ?: if (!signedIn && source == PLAYLISTS) source else return@mapNotNull null
        LibraryCollection(if (source == PLAYLISTS && filter != null) filter.name else title, source, filter?.id)
    }
}

private const val PLAYLISTS = YtMusicRepository.PLAYLISTS_SHELF
