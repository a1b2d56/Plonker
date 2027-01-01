package com.music.bitchord.ui.navigation

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.ui.MainViewModel
import com.music.bitchord.ui.PlaylistAddSummary
import com.music.bitchord.ui.PlaylistDestination
import com.music.bitchord.ui.PlaylistSelection
import com.music.bitchord.ui.PlaylistStore
import com.music.bitchord.ui.components.PlaylistPickerSheet

@Composable
internal fun PlaylistPickerHost(
    selection: PlaylistSelection,
    accountEnabled: Boolean,
    viewModel: MainViewModel,
    onNotice: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val online by viewModel.playlists.collectAsStateWithLifecycle()
    val loading by viewModel.playlistsLoading.collectAsStateWithLifecycle()
    val pages by viewModel.detailStack.collectAsStateWithLifecycle()
    val imported by LocalPlaylistStore.playlists.collectAsStateWithLifecycle()
    val device by OfflinePlaylists.playlists.collectAsStateWithLifecycle()

    LaunchedEffect(selection, accountEnabled) {
        if (accountEnabled && selection.library.isNotEmpty()) viewModel.loadPlaylists()
    }
    val destinations = remember(selection, online, pages, imported, device, accountEnabled, context) {
        buildList {
            if (selection.files.isNotEmpty()) {
                for (list in device) {
                    val count = list.songs.size
                    val row = UserPlaylist(
                        list.id, list.title,
                        context.resources.getQuantityString(R.plurals.song_count_plural, count, count),
                        if (list.isLiked) null else list.songs.firstNotNullOfOrNull { it.thumbnailUrl },
                    )
                    add(PlaylistDestination(PlaylistStore.FILES, row, selection.presentIn(list.songs, device = true)))
                }
            }
            if (selection.library.isNotEmpty()) {
                for (list in imported) {
                    val row = UserPlaylist(
                        list.id, list.title, context.getString(R.string.local_playlist_subtitle, list.songs.size),
                        list.songs.firstNotNullOfOrNull { it.thumbnailUrl },
                    )
                    add(PlaylistDestination(PlaylistStore.IMPORTED, row, selection.presentIn(list.songs, device = false)))
                }
                if (accountEnabled) {
                    // Only annotate membership we can establish from an open page. Never fetch every playlist.
                    val open = pages.associateBy { it.browseId }
                    for (list in online.distinctBy { it.playlistId }) {
                        val rows = (open[list.browseId]?.songs as? UiState.Success)?.data
                        val existing = rows?.let { selection.presentIn(it, device = false) } ?: 0
                        add(PlaylistDestination(PlaylistStore.ACCOUNT, list, existing))
                    }
                }
            }
        }
    }

    PlaylistPickerSheet(
        selection = selection,
        destinations = destinations,
        loading = accountEnabled && loading,
        accountEnabled = accountEnabled,
        onDismiss = onDismiss,
        onAdd = { picked ->
            viewModel.addSongsToPlaylists(picked, selection) { result ->
                onNotice(context.addedNotice(result))
            }
        },
        onCreate = { title, privacy, store ->
            when (store) {
                PlaylistStore.FILES -> {
                    OfflinePlaylists.create(title, selection.files)
                    onNotice(context.getString(R.string.playlist_saved_locally))
                }
                PlaylistStore.IMPORTED -> {
                    LocalPlaylistStore.savePlaylist(title, selection.library)
                    onNotice(context.getString(R.string.playlist_saved_locally))
                }
                PlaylistStore.ACCOUNT -> when (selection.library.size) {
                    0 -> viewModel.createPlaylist(title, privacy)
                    1 -> viewModel.createPlaylist(title, privacy, selection.library.first())
                    else -> viewModel.createPlaylistFromSongs(title, privacy, selection.library)
                }
            }
        },
    )
}

private fun Context.addedNotice(result: PlaylistAddSummary): String {
    val added = result.playlists
    val tracks = result.tracks
    return when {
        result.failed > 0 && added == 0 -> getString(R.string.failed)
        result.failed > 0 && tracks == 1 -> resources.getQuantityString(R.plurals.playlist_targets_partial, added, added)
        result.failed > 0 -> resources.getQuantityString(R.plurals.playlist_add_partial, tracks, tracks)
        tracks > 1 -> resources.getQuantityString(R.plurals.added_tracks_to_playlists_notice, added, tracks, added)
        added > 1 -> resources.getQuantityString(R.plurals.added_to_playlists_notice, added, added)
        added == 1 -> getString(R.string.song_added_to_playlist)
        else -> getString(R.string.song_already_in_playlist)
    }
}
