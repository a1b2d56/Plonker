package com.music.bitchord.data.spotify

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.DebugLog
import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.model.durationSecondsOrNull
import com.music.bitchord.data.model.isUnresolvedMatch
import com.music.bitchord.data.parsePlaylistDocument
import com.music.bitchord.data.persistPlaylistChanges
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

private const val PLAYLIST_PREFIX = "local:playlist:"

data class LocalPlaylist(
    val id: String,
    val title: String,
    val songs: List<Song>,
) {
    val browseId: String get() = PLAYLIST_PREFIX + id

    // A sorted or filtered page holds the original row objects. A suggestion
    // or a menu left over from a previous import must never target an equal row.
    fun containsRow(row: Song): Boolean = songs.any { it === row }
}

object LocalPlaylistStore {
    private const val PREF_NAME = "bitchord_local_playlists"
    private const val KEY_PLAYLISTS = "playlists_json"
    private const val KEY_UNREADABLE = "playlists_json_unreadable"
    private val lock = Any()
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var prefs: SharedPreferences

    private val _playlists = MutableStateFlow<List<LocalPlaylist>>(emptyList())
    val playlists = _playlists.asStateFlow()

    fun init(context: Context) {
        synchronized(lock) {
            if (this::prefs.isInitialized) return
            prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            load()
            io.persistPlaylistChanges(playlists, ::persist)
        }
    }

    private fun load() {
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return
        val parsed = parse(raw)
        if (parsed == null) {
            // The next save writes over this document, so what could not be
            // read is set aside first rather than lost to it.
            prefs.edit().putString(KEY_UNREADABLE, raw).apply()
            return
        }
        _playlists.value = parsed
    }

    internal fun parse(raw: String, restoring: Boolean = false): List<LocalPlaylist>? =
        parsePlaylistDocument(raw, restoring, ::songFrom, ::LocalPlaylist)

    private fun songFrom(obj: JSONObject): Song? {
        val id = (obj.opt("videoId") as? String)?.takeIf { it.isNotBlank() } ?: return null
        val video = obj.optBoolean("isVideo", false)
        val credits = obj.optJSONArray("artists")
        return Song(
            videoId = id,
            title = obj.optString("title", ""),
            artist = obj.optString("artist", ""),
            thumbnailUrl = obj.text("thumbnailUrl"),
            durationText = obj.text("durationText"),
            artistId = obj.text("artistId"),
            artists = if (credits == null) emptyList() else buildList {
                for (i in 0 until credits.length()) {
                    val artist = credits.optJSONObject(i) ?: continue
                    add(ArtistRef(artist.text("name") ?: continue, artist.text("browseId")))
                }
            },
            albumId = obj.text("albumId"),
            albumName = obj.text("albumName"),
            isVideo = video,
            isVideoOrigin = obj.optBoolean("isVideoOrigin", video),
            isPodcast = obj.optBoolean("isPodcast", false),
            isExplicit = obj.opt("isExplicit") as? Boolean,
        )
    }

    /** An optional field: absent, JSON null and the text "null" an old build wrote are all absent. */
    private fun JSONObject.text(name: String): String? =
        if (isNull(name)) null else optString(name, "").takeIf { it.isNotBlank() && it != "null" }

    /** Publish each edit under the lock. Encoding a large library happens off the UI thread. */
    private inline fun mutate(change: (List<LocalPlaylist>) -> List<LocalPlaylist>) {
        synchronized(lock) {
            _playlists.value = change(_playlists.value)
        }
    }

    /** Every playlist as one document, for a backup. */
    fun exportJson(): String = encode(_playlists.value)

    /** Replaces every playlist with [playlists], for a restore. */
    fun replaceAll(playlists: List<LocalPlaylist>) = mutate { playlists }

    fun savePlaylist(title: String, songs: List<Song>): LocalPlaylist {
        // Give repeated occurrences their own row, as parsing a saved file does.
        val rows = songs.map { it.copy(setVideoId = null) }
        lateinit var playlist: LocalPlaylist
        mutate { current ->
            // The id is the clock; two saves in one millisecond must not share it.
            var stamp = System.currentTimeMillis()
            while (current.any { it.id == "sp_local_$stamp" }) stamp++
            playlist = LocalPlaylist(id = "sp_local_$stamp", title = title, songs = rows)
            listOf(playlist) + current
        }
        return playlist
    }

    fun deletePlaylist(id: String) {
        mutate { current ->
            val playlist = getPlaylist(id) ?: return
            current.filterNot { it === playlist }
        }
    }

    fun renamePlaylist(id: String, newTitle: String) {
        val title = newTitle.trim()
        if (title.isEmpty()) return
        mutate { current ->
            val playlist = getPlaylist(id) ?: return
            if (playlist.title == title) return
            current.map { if (it === playlist) it.copy(title = title) else it }
        }
    }

    /** Puts [song] at the end of the playlist at [browseId], unless it is there already. */
    fun addSong(browseId: String, song: Song) {
        val playlist = getPlaylist(browseId) ?: return
        addSongs(setOf(playlist.id), listOf(song))
    }

    /** Return only the new rows per existing destination, keeping repeats already in the playlist. */
    internal fun addSongs(ids: Set<String>, songs: List<Song>): Map<String, List<Song>> {
        val incoming = songs.filter { it.videoId.isNotBlank() && !it.isUnresolvedMatch }.distinctBy { it.videoId }
        val additions = mutableMapOf<String, List<Song>>()
        mutate { current ->
            current.map { playlist ->
                if (playlist.id !in ids) return@map playlist
                val known = playlist.songs.mapTo(HashSet()) { it.videoId }
                val fresh = incoming.filterNot { it.videoId in known }.map { it.copy(setVideoId = null) }
                additions[playlist.id] = fresh
                if (fresh.isEmpty()) playlist else playlist.copy(songs = playlist.songs + fresh)
            }
        }
        return additions
    }

    fun removeRow(browseId: String, row: Song) {
        mutate { current ->
            val playlist = byBrowseId(browseId) ?: return
            val index = playlist.songs.indexOfFirst { it === row }
            if (index < 0) return
            val updated = playlist.copy(songs = playlist.songs.toMutableList().apply { removeAt(index) })
            current.map { if (it === playlist) updated else it }
        }
    }

    /** Menu targets must be exact local pages. A YouTube VL prefix has no meaning here. */
    fun byBrowseId(browseId: String?): LocalPlaylist? {
        if (browseId == null || !browseId.startsWith(PLAYLIST_PREFIX)) return null
        val id = browseId.removePrefix(PLAYLIST_PREFIX)
        return _playlists.value.firstOrNull { it.id == id }
    }

    fun getPlaylist(id: String): LocalPlaylist? =
        byBrowseId(id) ?: _playlists.value.firstOrNull { it.id == id }

    private fun persist(list: List<LocalPlaylist>) {
        runCatching { prefs.edit().putString(KEY_PLAYLISTS, encode(list)).apply() }
            .onFailure { DebugLog.w("Plonker", "Could not save imported playlists") }
    }

    internal fun encodeM3u(playlist: LocalPlaylist): String = buildString {
        appendLine("#EXTM3U")
        appendLine("#PLAYLIST:${playlist.title.singleLine()}")
        for (song in playlist.songs) {
            val durationSec = song.playlistSeconds() ?: -1
            val trackInfo = if (song.artist.isNotBlank()) "${song.artist} - ${song.title}" else song.title
            appendLine("#EXTINF:$durationSec,${trackInfo.singleLine()}")
            // Files and URLs imported from M3U already have a usable location.
            val id = song.videoId.singleLine()
            appendLine(if (playlistIdPattern.matches(id)) "https://music.youtube.com/watch?v=$id" else id)
        }
    }

    private fun String.singleLine(): String = replace('\r', ' ').replace('\n', ' ')

    internal fun parseM3uSongs(m3uContent: String): List<Song> {
        val songs = mutableListOf<Song>()
        var currentArtist = ""
        var currentTitle = ""
        var currentDurationText: String? = null

        for (rawLine in m3uContent.removePrefix("\uFEFF").lineSequence()) {
            val line = rawLine.trim()
            // HLS manifests contain stream variants or fragments of a single recording.
            if (line.startsWith("#EXT-X-", ignoreCase = true)) return emptyList()
            if (line.isEmpty() || line.startsWith("#PLAYLIST:")) continue
            if (line.startsWith("#EXTINF:")) {
                val info = line.removePrefix("#EXTINF:").trim()
                val commaIndex = info.indexOf(',')
                val secStr = if (commaIndex != -1) info.substring(0, commaIndex).trim() else ""
                val meta = if (commaIndex != -1) info.substring(commaIndex + 1).trim() else info
                val sec = secStr.toIntOrNull() ?: -1
                currentDurationText = if (sec > 0) playlistDuration(sec) else null

                if (meta.contains(" - ")) {
                    currentArtist = meta.substringBefore(" - ").trim()
                    currentTitle = meta.substringAfter(" - ").trim()
                } else {
                    currentArtist = ""
                    currentTitle = meta
                }
            } else if (!line.startsWith("#")) {
                playlistTrackId(line)?.let { videoId ->
                    if (songs.size >= MAX_PLAYLIST_ROWS) return emptyList()
                    songs.add(
                        Song(
                            videoId = videoId,
                            title = currentTitle.ifBlank { videoId.substringAfterLast('/').substringBeforeLast('.') },
                            artist = currentArtist,
                            thumbnailUrl = null,
                            durationText = currentDurationText,
                        ),
                    )
                }
                currentArtist = ""
                currentTitle = ""
                currentDurationText = null
            }
        }
        return songs
    }

    internal fun encode(list: List<LocalPlaylist>): String {
        val jsonArray = JSONArray()
        for (playlist in list) {
            val pObj = JSONObject()
            pObj.put("id", playlist.id)
            pObj.put("title", playlist.title)
            val songsArray = JSONArray()
            for (song in playlist.songs) {
                val sObj = JSONObject()
                sObj.put("videoId", song.videoId)
                sObj.put("title", song.title)
                sObj.put("artist", song.artist)
                sObj.put("thumbnailUrl", song.thumbnailUrl)
                sObj.put("durationText", song.durationText)
                sObj.put("artistId", song.artistId)
                if (song.artists.isNotEmpty()) {
                    val credits = JSONArray()
                    song.artists.forEach { artist ->
                        credits.put(JSONObject().put("name", artist.name).put("browseId", artist.browseId))
                    }
                    sObj.put("artists", credits)
                }
                sObj.put("albumId", song.albumId)
                sObj.put("albumName", song.albumName)
                sObj.put("isVideo", song.isVideo)
                if (song.isVideoOrigin != song.isVideo) sObj.put("isVideoOrigin", song.isVideoOrigin)
                if (song.isPodcast) sObj.put("isPodcast", true)
                song.isExplicit?.let { sObj.put("isExplicit", it) }
                songsArray.put(sObj)
            }
            pObj.put("songs", songsArray)
            jsonArray.put(pObj)
        }
        return jsonArray.toString()
    }
}

internal const val MAX_PLAYLIST_ROWS = 10_000

internal fun Song.playlistSeconds() = durationText?.trim()?.toIntOrNull()?.takeIf { it > 0 }
    ?: durationSecondsOrNull(durationMillis())

internal fun playlistDuration(seconds: Int) = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
