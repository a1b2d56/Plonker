package com.music.bitchord.ui

import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.model.isUnresolvedMatch
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.data.spotify.playlistIdPattern
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class PlaylistStore { ACCOUNT, IMPORTED, FILES }

private val Song.isDeviceId: Boolean
    get() = videoId.startsWith("content://") || videoId.startsWith("file://")

internal val Song.canPickPlaylist: Boolean
    get() = !isUnresolvedMatch && (playlistIdPattern.matches(videoId) || (isDeviceId && !localUri.isNullOrBlank()))

internal data class PlaylistDestination(
    val store: PlaylistStore,
    val playlist: UserPlaylist,
    val present: Int = 0,
) {
    // A restored local playlist can have the very same id as an account playlist.
    val key = "${store.name}:${playlist.playlistId}"
    val device: Boolean get() = store == PlaylistStore.FILES
}

internal class PlaylistSelection private constructor(
    val library: List<Song>,
    val files: List<Song>,
    val title: String?,
    val artwork: String?,
    val startOnDevice: Boolean,
) {
    val mixed = library.isNotEmpty() && files.isNotEmpty()
    val creating = library.isEmpty() && files.isEmpty()
    private val libraryIds = library.mapTo(HashSet()) { it.videoId }
    private val fileUris = files.mapTo(HashSet()) { it.localUri }

    fun tracks(device: Boolean) = if (device) files else library

    fun presentIn(rows: List<Song>, device: Boolean): Int {
        val wanted = if (device) fileUris else libraryIds
        val found = HashSet<String>()
        for (song in rows) {
            val id = if (device) song.localUri ?: continue else song.videoId
            if (id in wanted) found.add(id)
            if (found.size == wanted.size) break
        }
        return found.size
    }

    fun canAddTo(choice: PlaylistDestination): Boolean = choice.present < tracks(choice.device).size

    companion object {
        fun create(device: Boolean) = PlaylistSelection(emptyList(), emptyList(), null, null, device)

        fun from(
            songs: List<Song>,
            title: String? = null,
            artwork: String? = null,
            offline: Boolean = false,
        ): PlaylistSelection? {
            val library = LinkedHashMap<String, Song>()
            val files = LinkedHashMap<String, Song>()
            for (song in songs) {
                if (!song.canPickPlaylist) continue
                val id = song.videoId
                val uri = song.localUri
                // A downloaded catalogue track retains its video id. Only the file itself is
                // identified by its URI. Never pass a local path or private server URL to YouTube.
                if (song.isDeviceId || (offline && !uri.isNullOrBlank())) {
                    if (!uri.isNullOrBlank()) files.putIfAbsent(uri, song)
                } else {
                    library.putIfAbsent(id, song)
                }
            }
            if (library.isEmpty() && files.isEmpty()) return null
            return PlaylistSelection(library.values.toList(), files.values.toList(), title, artwork, library.isEmpty())
        }
    }
}

/** Commit local choices together per store. Only account choices can call the network writer. */
internal suspend fun PlaylistSelection.addTo(
    picked: List<PlaylistDestination>,
    addToAccount: suspend (UserPlaylist, List<Song>) -> PlaylistAdditions,
): PlaylistAddSummary {
    val result = PlaylistAddSummary()
    val destinations = picked.distinctBy { it.key }.filter(::canAddTo).groupBy { it.store }
    fun save(store: PlaylistStore, songs: List<Song>, append: (Set<String>, List<Song>) -> Map<String, List<Song>>) {
        val ids = destinations[store]?.mapTo(HashSet()) { it.playlist.playlistId } ?: return
        val updates = append(ids, songs)
        for (id in ids) {
            result.record(PlaylistAdditions(updates[id].orEmpty(), failed = id !in updates), store == PlaylistStore.FILES)
        }
    }
    if (destinations.keys.any { it != PlaylistStore.ACCOUNT }) {
        withContext(Dispatchers.Default) {
            save(PlaylistStore.FILES, files, OfflinePlaylists::addSongs)
            save(PlaylistStore.IMPORTED, library, LocalPlaylistStore::addSongs)
        }
    }
    for (choice in destinations[PlaylistStore.ACCOUNT].orEmpty()) {
        result.record(addToAccount(choice.playlist, library))
    }
    return result
}
