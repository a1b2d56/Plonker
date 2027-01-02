package com.music.bitchord.playback

import com.music.bitchord.data.OfflinePlaylist
import com.music.bitchord.data.deviceAudioUri
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song

/** Publish the account, timestamp and rows together. A successful empty response is cacheable too. */
internal class CarPlaylistSnapshot(private val account: String, val loadedAt: Long, playlists: List<ShelfItem>) {
    // The cloud Liked playlist already has its own tab. Device likes are a separate collection.
    val cards = playlists.filter {
        it.browseId != "VLLM" && it.browseId != "LM" && (!it.browseId.isNullOrBlank() || !it.videoId.isNullOrBlank())
    }

    fun forAccount(current: String?): CarPlaylistSnapshot? = ofAccount(this, account, current)
}

/** Preserve library order and keep empty or streaming-only lists off the car display. */
internal fun List<OfflinePlaylist>.forCarBrowser(): List<OfflinePlaylist> =
    filter { list -> list.songs.any { it.deviceAudioUri != null } }

/** Some sources put streaming URLs in localUri. Those aren't device files. */
internal fun OfflinePlaylist.deviceTracks(): List<Song> = songs.filter { it.deviceAudioUri != null }

/** Browsing can show partial titles. Voice playback must have a single exact match. */
internal fun List<OfflinePlaylist>.matchingTitles(query: String, exactOnly: Boolean = false): List<OfflinePlaylist> {
    val words = query.carSearchWords()
    if (words.isEmpty()) return emptyList()
    return filter { playlist ->
        val title = playlist.title.carSearchWords()
        if (exactOnly) title == words else words.all { word -> title.any { word in it } }
    }
}

internal fun List<OfflinePlaylist>.voicePlaylist(query: String): OfflinePlaylist? =
    matchingTitles(query, exactOnly = true).singleOrNull()

/** A direct Play request on the whole folder skips playlists whose files have all gone. */
internal suspend fun List<OfflinePlaylist>.firstPlayableTracks(
    available: suspend (OfflinePlaylist) -> List<Song>,
): List<Song> {
    for (playlist in this) {
        val songs = available(playlist)
        if (songs.isNotEmpty()) return songs
    }
    return emptyList()
}
