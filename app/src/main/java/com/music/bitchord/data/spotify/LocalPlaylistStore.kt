package com.music.bitchord.data.spotify

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.DebugLog
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.model.durationSecondsOrNull
import com.music.bitchord.data.parsePlaylistDocument
import com.music.bitchord.data.persistPlaylistChanges
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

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
        return Song(
            videoId = id,
            title = obj.optString("title", ""),
            artist = obj.optString("artist", ""),
            thumbnailUrl = obj.text("thumbnailUrl"),
            durationText = obj.text("durationText"),
            artistId = obj.text("artistId"),
            albumId = obj.text("albumId"),
            albumName = obj.text("albumName"),
            isVideo = obj.optBoolean("isVideo", false),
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
        mutate { current ->
            val playlist = getPlaylist(browseId) ?: return
            if (playlist.songs.any { it.videoId == song.videoId }) return
            val updated = playlist.copy(songs = playlist.songs + song.copy(setVideoId = null))
            current.map { if (it === playlist) updated else it }
        }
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

    /**
     * Exports a local playlist in standard Extended M3U (#EXTM3U) format.
     */
    fun exportM3u(id: String): String? {
        val playlist = getPlaylist(id) ?: return null
        return encodeM3u(playlist)
    }

    internal fun encodeM3u(playlist: LocalPlaylist): String = buildString {
        appendLine("#EXTM3U")
        appendLine("#PLAYLIST:${playlist.title.singleLine()}")
        for (song in playlist.songs) {
            val durationSec = song.durationText?.trim()?.toIntOrNull()?.takeIf { it > 0 }
                ?: durationSecondsOrNull(song.durationMillis()) ?: -1
            val trackInfo = if (song.artist.isNotBlank()) "${song.artist} - ${song.title}" else song.title
            appendLine("#EXTINF:$durationSec,${trackInfo.singleLine()}")
            // Files and URLs imported from M3U already have a usable location.
            val id = song.videoId.singleLine()
            appendLine(if (VIDEO_ID.matches(id)) "https://music.youtube.com/watch?v=$id" else id)
        }
    }

    private val VIDEO_ID = Regex("[A-Za-z0-9_-]+")

    private fun String.singleLine(): String = replace('\r', ' ').replace('\n', ' ')

    internal fun parseM3uSongs(m3uContent: String): List<Song> {
        val songs = mutableListOf<Song>()
        var currentArtist = ""
        var currentTitle = ""
        var currentDurationText: String? = null

        for (rawLine in m3uContent.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#PLAYLIST:") || line.startsWith("#EXT-X-")) continue
            if (line.startsWith("#EXTINF:")) {
                val info = line.removePrefix("#EXTINF:").trim()
                val commaIndex = info.indexOf(',')
                val secStr = if (commaIndex != -1) info.substring(0, commaIndex).trim() else ""
                val meta = if (commaIndex != -1) info.substring(commaIndex + 1).trim() else info
                val sec = secStr.toIntOrNull() ?: -1
                currentDurationText = if (sec > 0) formatDurationSeconds(sec) else null

                if (meta.contains(" - ")) {
                    currentArtist = meta.substringBefore(" - ").trim()
                    currentTitle = meta.substringAfter(" - ").trim()
                } else {
                    currentArtist = ""
                    currentTitle = meta
                }
            } else if (!line.startsWith("#")) {
                val videoId = parseTrackIdentifier(line)
                val title = currentTitle.ifBlank { line.substringAfterLast('/').substringBeforeLast('.') }
                songs.add(
                    Song(
                        videoId = videoId,
                        title = title,
                        artist = currentArtist,
                        thumbnailUrl = null,
                        durationText = currentDurationText,
                    ),
                )
                currentArtist = ""
                currentTitle = ""
                currentDurationText = null
            }
        }
        return songs
    }

    private fun parseTrackIdentifier(uri: String): String {
        val trimmed = uri.trim()
        if (trimmed.startsWith("https://music.youtube.com/watch?v=")) {
            return trimmed.substringAfter("watch?v=").substringBefore('&')
        }
        if (trimmed.startsWith("https://www.youtube.com/watch?v=") || trimmed.startsWith("https://youtube.com/watch?v=")) {
            return trimmed.substringAfter("watch?v=").substringBefore('&')
        }
        if (trimmed.startsWith("https://youtu.be/")) {
            return trimmed.substringAfter("youtu.be/").substringBefore('?')
        }
        return trimmed
    }

    private fun formatDurationSeconds(sec: Int): String {
        val m = sec / 60
        val s = sec % 60
        return "%d:%02d".format(Locale.ROOT, m, s)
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
                sObj.put("albumId", song.albumId)
                sObj.put("albumName", song.albumName)
                sObj.put("isVideo", song.isVideo)
                songsArray.put(sObj)
            }
            pObj.put("songs", songsArray)
            jsonArray.put(pObj)
        }
        return jsonArray.toString()
    }
}
