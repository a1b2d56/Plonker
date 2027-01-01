package com.music.bitchord.data.webdav

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.remote.RemoteArtwork
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * WebDAV library as [Song] rows, shaped like the on-device library so the
 * same Songs / Artists / Albums view can draw it.
 *
 * Stateless apart from [AppSettings]: every load re-lists the server. The
 * album of a track is its parent folder, which groups a "Music/Artist/Album"
 * remote layout back into releases without any tags.
 */
object WebDavRepository {

    fun isConfigured(): Boolean =
        WebDavConfig.isConfigured(AppSettings.webdavUrl.value)

    suspend fun getSongs(): List<Song> = withContext(Dispatchers.IO) {
        val url = AppSettings.webdavUrl.value
        if (!WebDavConfig.isConfigured(url)) return@withContext emptyList()
        val listing = WebDavClient.listLibrary(
            baseUrl = url,
            username = AppSettings.webdavUsername.value,
            password = AppSettings.webdavPassword.value,
        ).getOrNull() ?: return@withContext emptyList()
        val art = RemoteArtwork.byTrack(listing.audio.map { it.url }, listing.images.map { it.url })
        listing.audio.map { it.toSong(art[it.url]) }
    }

    suspend fun testConnection(
        url: String,
        username: String,
        password: String,
    ): Result<Unit> = WebDavClient.testConnection(url, username, password)

    fun WebDavClient.Entry.toSong(artworkUrl: String? = null): Song {
        val album = parentFolderName(url)
        val song = WebDavConfig.songFor(url, albumName = album)
        val (artist, title) = splitTitle(displayName.substringBeforeLast('.'))
        return song.copy(
            // Prefer the server's display name over the URL-decoded guess when
            // it carries one.
            title = title.ifBlank { song.title },
            artist = artist ?: song.artist,
            thumbnailUrl = artworkUrl,
        )
    }

    /**
     * The cover for a track: a picture filed beside it. Embedded pictures
     * inside the audio itself are not read — that would be a ranged fetch per
     * track at list time. See [RemoteArtwork][com.music.bitchord.data.remote.RemoteArtwork].
     */
    fun artworkFor(fileUrl: String, siblings: List<WebDavClient.Entry>): String? =
        RemoteArtwork.byTrack(listOf(fileUrl), siblings.map { it.url })[fileUrl]

    private fun splitTitle(base: String): Pair<String?, String> {
        return if (" - " in base) {
            val parts = base.split(" - ", limit = 2)
            parts[0].trim().takeIf { it.isNotBlank() } to parts[1].trim()
        } else {
            null to base.trim()
        }
    }

    internal fun parentFolderName(fileUrl: String): String? = runCatching {
        val path = java.net.URI(fileUrl).rawPath.orEmpty().trimEnd('/')
        val parent = path.substringBeforeLast('/', "").substringAfterLast('/').trim()
        RemoteArtwork.decodeSegment(parent).trim().takeIf { it.isNotBlank() }
    }.getOrNull()
}
