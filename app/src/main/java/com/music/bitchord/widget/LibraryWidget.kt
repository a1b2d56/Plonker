package com.music.bitchord.widget

import android.view.View
import android.widget.RemoteViews
import com.music.bitchord.R
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.download.Downloads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

internal data class PlaylistShortcut(val id: String, val title: String)

/** Honour the Library's pin order, then fill unused slots with playlists available on this device. */
internal fun libraryShortcuts(
    pins: List<String>,
    titles: Map<String, String>,
    device: List<PlaylistShortcut>,
): List<PlaylistShortcut> {
    val local = device.associate { it.id to it.title }
    val pinned = pins.mapNotNull { id ->
        (local[id] ?: titles[id])?.let { PlaylistShortcut(id, it) }
    }
    return (pinned + device).filter { it.title.isNotBlank() }.distinctBy { it.id }.take(6)
}

class LibraryWidget : LiveWidget() {
    internal override val updates get() = feed

    companion object {
        internal val onlineTitles = MutableStateFlow<Map<String, String>>(emptyMap())
        private val slots = intArrayOf(
            R.id.library_tile_1, R.id.library_tile_2, R.id.library_tile_3,
            R.id.library_tile_4, R.id.library_tile_5, R.id.library_tile_6,
        )
        private val rows = intArrayOf(R.id.library_row_1, R.id.library_row_2, R.id.library_row_3)

        private fun devicePlaylists(): List<PlaylistShortcut> = buildList {
            OfflinePlaylists.playlists.value.asReversed().filterNot { it.isLiked }.forEach {
                add(PlaylistShortcut(it.browseId, it.title))
            }
            LocalPlaylistStore.playlists.value.forEach { add(PlaylistShortcut(it.browseId, it.title)) }
            Downloads.savedReleases().filter { it.playlist }.forEach {
                add(PlaylistShortcut(Downloads.pageIdFor(it.id), it.title))
            }
        }

        internal fun titleOf(id: String, signedIn: Boolean): String? {
            devicePlaylists().firstOrNull { it.id == id }?.let { return it.title }
            if (!signedIn || id.startsWith("local:") || id !in AppSettings.pinnedPlaylists.value) return null
            // On a cold launch the real title arrives with the page.
            return onlineTitles.value[id].orEmpty()
        }

        private val device = combine(
            OfflinePlaylists.playlists, LocalPlaylistStore.playlists, Downloads.collections, Downloads.saved,
        ) { _, _, _, _ -> devicePlaylists() }

        private val shortcuts = combine(AppSettings.pinnedPlaylists, onlineTitles, device) { pins, titles, lists ->
            libraryShortcuts(pins, titles, lists)
        }.stateIn(
            CoroutineScope(SupervisorJob() + Dispatchers.Default),
            SharingStarted.WhileSubscribed(replayExpirationMillis = 0), emptyList(),
        )

        internal val feed = WidgetFeed(LibraryWidget::class.java, shortcuts) { context, playlists ->
            RemoteViews(context.packageName, R.layout.widget_library).apply {
                setOnClickPendingIntent(R.id.widget_root, WidgetLink.open(context, WidgetPage.LIBRARY))
                setOnClickPendingIntent(R.id.library_liked, WidgetLink.open(context, WidgetPage.LIKED))
                setOnClickPendingIntent(R.id.library_history, WidgetLink.open(context, WidgetPage.HISTORY))
                setOnClickPendingIntent(R.id.library_downloads, WidgetLink.open(context, WidgetPage.DOWNLOADS))
                val entries = playlists.mapIndexed { index, playlist ->
                    playlist.title to WidgetLink.open(context, WidgetPage.PLAYLIST, playlist.id, index)
                } + listOf(
                    context.getString(R.string.downloaded_songs) to WidgetLink.open(context, WidgetPage.SAVED),
                    context.getString(R.string.local_music) to WidgetLink.open(context, WidgetPage.LOCAL),
                )
                rows.forEachIndexed { index, id ->
                    setViewVisibility(id, if (index * 2 < entries.size) View.VISIBLE else View.GONE)
                }
                slots.forEachIndexed { index, id ->
                    val tile = entries.getOrNull(index)
                    setViewVisibility(id, if (tile == null) View.GONE else View.VISIBLE)
                    setTextViewText(id, tile?.first)
                    setOnClickPendingIntent(id, tile?.second)
                }
            }
        }
    }
}
