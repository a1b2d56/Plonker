package com.music.bitchord.ui

import com.music.bitchord.data.YtMusicRepository.SongPage
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.playback.BoundedContextRequests
import com.music.bitchord.playback.contextEntryKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal fun List<Song>.withArtwork(fallback: String?): List<Song> {
    if (fallback == null) return this
    return map { if (it.thumbnailUrl == null) it.copy(thumbnailUrl = fallback) else it }
}

/** A duplicate-only page can still point at new rows. Only a real end
 * of the chain is safe to persist as a complete collection. */
internal suspend fun followDetailPages(
    firstToken: String,
    load: suspend (String) -> SongPage?,
    append: (String, SongPage) -> Boolean,
): Boolean {
    val seen = HashSet<String>()
    var token: String? = firstToken
    while (token != null) {
        if (token.isBlank() || !seen.add(token)) return false
        val page = load(token) ?: return false
        currentCoroutineContext().ensureActive()
        if (!append(token, page)) return false
        token = page.continuation
    }
    return true
}

/** Only update a copy of the page that still expects this response. */
internal fun DetailPage.appendDetailPage(token: String, page: SongPage, artwork: String?): DetailPage? {
    if (continuation != token) return null
    val existing = (songs as? UiState.Success)?.data ?: return null
    if (page.songs.isEmpty() && page.suggested.isEmpty()) return copy(continuation = page.continuation)

    val entries = existing.mapTo(HashSet()) { it.contextEntryKey() }
    val added = page.songs.filter { entries.add(it.contextEntryKey()) }.withArtwork(artwork)
    val tracks = if (added.isEmpty()) existing else existing + added
    val suggestions = if (suggestedSongs.isEmpty() && page.suggested.isEmpty()) {
        emptyList()
    } else {
        // A suggestion on an early page may be a real entry later on.
        val known = tracks.mapTo(HashSet()) { it.videoId }
        val kept = suggestedSongs.filter { known.add(it.videoId) }
        kept + page.suggested.filter { known.add(it.videoId) }.withArtwork(artwork)
    }
    return copy(
        songs = if (added.isEmpty()) songs else UiState.Success(tracks),
        suggestedSongs = suggestions,
        continuation = page.continuation,
    )
}

/**
 * Accept only an extension of the same listing. A queue still has its old
 * rows after a playlist edit, and an identical browse id can be opened again.
 * Null means the page should continue using its own loader.
 */
internal fun List<DetailPage>.withPlaybackSnapshot(snapshot: BoundedContextRequests.Snapshot): List<DetailPage>? {
    if (!snapshot.request.followsPage || (!snapshot.serviceOwned && !snapshot.released)) return null
    val id = snapshot.request.source.id ?: return null
    var matched = false
    val updated = map { page ->
        if (page.browseId != id || page.continuation == null) return@map page
        if (page.type != BrowseType.ALBUM && page.type != BrowseType.PLAYLIST) return null
        val current = (page.songs as? UiState.Success)?.data ?: return null
        if (snapshot.pageLengths[page.continuation] != current.size) return null
        val queue = snapshot.songs
        if (current.isEmpty() || current.size > queue.size) return null
        for (i in current.indices) {
            if (current[i].contextEntryKey() != queue[i].contextEntryKey()) return null
        }
        matched = true
        if (current.size == queue.size) {
            if (page.continuation == snapshot.continuationToken) page
            else page.copy(continuation = snapshot.continuationToken)
        } else {
            val added = queue.subList(current.size, queue.size).map { song ->
                if (song.thumbnailUrl == null) song.copy(thumbnailUrl = page.thumbnailUrl) else song
            }
            page.copy(songs = UiState.Success(current + added), continuation = snapshot.continuationToken)
        }
    }
    return updated.takeIf { matched }
}

internal data class PlaylistSave(
    val title: String,
    val onlineId: String?,
    val onlineCount: Int,
    val local: LocalPlaylist?,
) {
    val partial: Boolean get() = onlineId != null && local != null
    val browseId: String get() = local?.browseId ?: "VL${requireNotNull(onlineId)}"
    val count: Int get() = local?.songs?.size ?: onlineCount
}

/** A failed follow-up batch must not silently truncate the only copy of the import. */
internal suspend fun savePlaylistImport(
    title: String,
    songs: List<Song>,
    signedIn: Boolean,
    create: suspend (List<String>) -> Result<String>,
    append: suspend (String, List<String>) -> Result<Map<String, String>>,
): PlaylistSave {
    val batches = if (signedIn) playlistImportBatches(songs.map { it.videoId }) else emptyList()
    val seed = batches.firstOrNull().orEmpty()
    val id = if (signedIn) create(seed).getOrElse {
        if (it is CancellationException) throw it
        null
    } else null
    var confirmed = 0
    var needsCopy = id == null
    if (id != null) {
        confirmed = seed.size
        for (batch in batches.drop(1)) {
            append(id, batch).fold(
                onSuccess = { confirmed += batch.size },
                onFailure = {
                    if (it is CancellationException) throw it
                    needsCopy = true
                },
            )
        }
    }
    val local = if (needsCopy) withContext(Dispatchers.IO) {
        LocalPlaylistStore.savePlaylist(title, songs)
    } else null
    return PlaylistSave(title, id, confirmed, local)
}

internal data class PlaylistAdditions(val songs: List<Song>, val failed: Boolean)

/** Count each track once across destinations, without retaining every destination's rows. */
internal class PlaylistAddSummary {
    private val trackIds = HashSet<String>()
    val tracks: Int get() = trackIds.size
    var playlists = 0
        private set
    var alreadyThere = 0
        private set
    var failed = 0
        private set

    fun record(result: PlaylistAdditions, device: Boolean = false) {
        if (result.failed) failed++
        if (result.songs.isNotEmpty()) {
            playlists++
            result.songs.mapTo(trackIds) { if (device) it.localUri ?: it.videoId else it.videoId }
        } else if (!result.failed) {
            alreadyThere++
        }
    }
}

/** Only the destination's response can identify a new row for later removal. */
internal suspend fun addPlaylistBatches(
    songs: List<Song>,
    existing: Set<String>,
    add: suspend (List<String>) -> Result<Map<String, String>>,
): PlaylistAdditions {
    val known = existing.toMutableSet()
    val fresh = songs.filter { it.videoId.isNotBlank() && known.add(it.videoId) }
    val added = ArrayList<Song>(fresh.size)
    var failed = false
    for (batch in fresh.chunked(50)) {
        add(batch.map { it.videoId }).fold(
            onSuccess = { entries ->
                batch.mapTo(added) { it.copy(setVideoId = entries[it.videoId]) }
            },
            onFailure = {
                if (it is CancellationException) throw it
                failed = true
            },
        )
    }
    return PlaylistAdditions(added, failed)
}

internal fun DetailPage.withAddedPlaylistSongs(added: List<Song>, emptyMessage: String): DetailPage {
    val existing = when (val state = songs) {
        is UiState.Success -> state.data
        is UiState.Error -> if (state.message == emptyMessage) emptyList() else return this
        UiState.Loading -> return this
    }
    val known = existing.mapTo(HashSet()) { it.videoId }
    val fresh = added.filter { known.add(it.videoId) }.map { song ->
        if (song.thumbnailUrl == null) song.copy(thumbnailUrl = thumbnailUrl) else song
    }
    val suggestions = suggestedSongs.filterNot { it.videoId in known }
    if (fresh.isEmpty() && suggestions.size == suggestedSongs.size) return this
    return copy(songs = UiState.Success(existing + fresh), suggestedSongs = suggestions)
}

/** Keep the rows, count and cover on the same revision of a device import. */
internal fun DetailPage.withImportedPlaylist(
    playlist: LocalPlaylist,
    countLabel: String,
    emptyMessage: String,
): DetailPage {
    if (browseId != playlist.browseId) return this
    val rows = playlist.songs
    val suggestions = if (rows.isEmpty() || suggestedSongs.isEmpty()) emptyList() else {
        val ids = rows.mapTo(HashSet()) { it.videoId }
        suggestedSongs.filterNot { it.videoId in ids }
    }
    return copy(
        title = playlist.title,
        subtitle = countLabel,
        thumbnailUrl = rows.firstNotNullOfOrNull { it.thumbnailUrl?.takeIf(String::isNotBlank) },
        songs = if (rows.isEmpty()) UiState.Error(emptyMessage) else UiState.Success(rows),
        suggestedSongs = suggestions,
    )
}
