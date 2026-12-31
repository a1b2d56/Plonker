@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.music.bitchord.ui.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.AiChannelFilter
import com.music.bitchord.data.OfflinePlaylist
import com.music.bitchord.data.RecommendationFilter
import com.music.bitchord.data.model.AiChannelList
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.ShelfLayout
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.isByChannelOn
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.download.Downloads
import com.music.bitchord.download.SavedCollection
import com.music.bitchord.playback.PlayerState
import com.music.bitchord.playback.QueueSource
import com.music.bitchord.ui.LocalPullToRefreshEnabled
import com.music.bitchord.ui.screens.HomeScreen
import com.music.bitchord.ui.screens.LibraryLinkList
import com.music.bitchord.ui.screens.ReplayYearBadge
import com.music.bitchord.ui.screens.deviceFolderLinks
import com.music.bitchord.ui.screens.libraryDeviceItems

internal fun offlinePickFilter(
    hideExplicit: Boolean,
    hideVideos: Boolean,
    ai: AiChannelList?,
    rules: RecommendationFilter.Rules?,
): ((Song) -> Boolean)? {
    if (!hideExplicit && !hideVideos && ai == null && rules == null) return null
    return { song ->
        !(hideExplicit && song.isExplicit == true) && !(hideVideos && song.isVideoOrigin) &&
            (ai == null || !song.isByChannelOn(ai)) && rules?.blocks(song) != true
    }
}

@Composable
private fun offlinePicks(): List<Song> {
    val context = LocalContext.current.applicationContext
    val hideExplicit by AppSettings.hideExplicit.collectAsStateWithLifecycle()
    val hideVideos by AppSettings.hideHomeVideos.collectAsStateWithLifecycle()
    val ai by AiChannelFilter.active.collectAsStateWithLifecycle()
    val version by RecommendationFilter.version.collectAsStateWithLifecycle()
    // Discard the previous result immediately if the user hides a song or artist.
    return key(hideExplicit, hideVideos, ai, version) {
        val stream = remember(context) {
            Downloads.recentSongs(context, offlinePickFilter(hideExplicit, hideVideos, ai, RecommendationFilter.rules()))
        }
        stream.collectAsStateWithLifecycle(initialValue = emptyList()).value
    }
}

internal fun offlineShelves(
    picks: List<Song>,
    playlists: List<OfflinePlaylist>,
    releases: List<ShelfItem>,
    picksTitle: String,
    playlistsTitle: String,
    downloadsTitle: String,
): List<HomeShelf> = buildList {
    if (picks.isNotEmpty()) {
        val cards = picks.map { song ->
            ShelfItem(
                song.title, song.artist, song.thumbnailUrl, song.videoId, browseId = null,
                isExplicit = song.isExplicit == true, channels = song.artists,
            )
        }
        add(HomeShelf(picksTitle, cards, layout = ShelfLayout.LIST))
    }
    val local = playlists.filter { it.songs.isNotEmpty() }.map { playlist ->
        val cover = playlist.songs.firstNotNullOfOrNull { it.thumbnailUrl?.takeIf(String::isNotBlank) }
        ShelfItem(playlist.title, "", cover, videoId = null, browseId = playlist.browseId)
    }
    if (local.isNotEmpty()) add(HomeShelf(playlistsTitle, local))
    if (releases.isNotEmpty()) add(HomeShelf(downloadsTitle, releases))
}

@Composable
internal fun OfflineHome(
    actions: TabActions,
    listState: LazyListState,
    pullState: PullToRefreshState,
    player: PlayerState,
    listPadding: PaddingValues,
    downloadedReleases: List<SavedCollection>,
    playlists: List<OfflinePlaylist>,
    replayYear: ReplayYearBadge?,
) {
    val picks = offlinePicks()
    val releases = libraryDeviceItems(downloadedReleases)
    val picksTitle = stringResource(R.string.shelf_quick_picks)
    val playlistsTitle = stringResource(R.string.your_playlists)
    val downloadsTitle = stringResource(R.string.on_device)
    val state = remember(picks, playlists, releases, picksTitle, playlistsTitle, downloadsTitle) {
        UiState.Success(offlineShelves(picks, playlists, releases, picksTitle, playlistsTitle, downloadsTitle))
    }

    // Device changes arrive through the index. An online refresh cannot update these shelves.
    CompositionLocalProvider(LocalPullToRefreshEnabled provides false) {
        HomeScreen(
            state = state,
            listState = listState,
            title = stringResource(R.string.listen_now),
            currentSong = player.song,
            isPlaying = player.isPlaying,
            replayYear = replayYear,
            deviceFolders = { LibraryLinkList(deviceFolderLinks(), actions.onLibraryItemClick) },
            onItemClick = { item, shelf ->
                if (item.browseId != null) {
                    actions.onLibraryItemClick(item)
                } else {
                    // Keep the exact local URI and the same queue order as the visible shelf.
                    val index = picks.indexOfFirst { it.videoId == item.videoId }
                    if (index >= 0) actions.playFrom(picks, index, QueueSource(shelf, PlaybackSourceType.HOME))
                }
            },
            onItemLongPress = { item ->
                if (item.browseId != null) actions.onBrowseLongPress(item)
                else picks.firstOrNull { it.videoId == item.videoId }?.let(actions.openSongMenu)
            },
            onRetry = {},
            refreshing = false,
            onRefresh = {},
            pullState = pullState,
            contentPadding = listPadding,
        )
    }
}
