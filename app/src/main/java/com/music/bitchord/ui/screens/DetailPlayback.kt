package com.music.bitchord.ui.screens

import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.withoutExplicitSongs
import com.music.bitchord.data.settings.SongSort
import com.music.bitchord.playback.contextEntryKey

/** Only the original release order can be extended with the catalog's next page. */
enum class DetailPlaybackOrder { PAGE, VISIBLE }

internal fun detailPlaybackOrder(
    type: BrowseType,
    sort: SongSort,
    query: String,
    deviceFolder: Boolean,
): DetailPlaybackOrder =
    if (!deviceFolder && (type == BrowseType.ALBUM || type == BrowseType.PLAYLIST) &&
        sort == SongSort.DEFAULT && query.isBlank()
    ) DetailPlaybackOrder.PAGE else DetailPlaybackOrder.VISIBLE

internal data class DetailPlayback(
    val songs: List<Song>,
    val startIndex: Int,
    val bounded: Boolean = false,
    val continuation: String? = null,
)

/** A page can grow between drawing the list and receiving the tap. Follow the
 * selected playlist slot across a refresh, or keep the visible list if it disappeared.
 */
internal fun detailPlayback(
    songs: List<Song>,
    index: Int,
    order: DetailPlaybackOrder,
    casting: Boolean,
    hideExplicit: Boolean,
    currentPage: () -> DetailPage,
): DetailPlayback? {
    val tapped = songs.getOrNull(index) ?: return null
    if (casting || order == DetailPlaybackOrder.VISIBLE) return DetailPlayback(songs, index)

    val page = currentPage()
    val newest = (page.songs as? UiState.Success)?.data ?: return DetailPlayback(songs, index)
    val rows = if (hideExplicit) newest.withoutExplicitSongs() else newest
    val key = tapped.contextEntryKey()
    val position = if (rows.getOrNull(index)?.contextEntryKey() == key) index
        else rows.indexOfFirst { it.contextEntryKey() == key }
    if (position < 0) return DetailPlayback(songs, index)
    return DetailPlayback(rows, position, bounded = true, continuation = page.continuation)
}
