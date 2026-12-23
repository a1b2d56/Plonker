package com.music.bitchord.data

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.canvas.normalizeForMatch
import com.music.bitchord.data.canvas.splitArtists
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

@Serializable
data class BlockedArtist(
    val id: String? = null,
    val name: String,
)

/**
 * User-curated personal recommendation filters: hidden songs ("Don't
 * recommend") and blocked artists, applied locally alongside [AiChannelFilter].
 */
object RecommendationFilter {

    private const val PREFS_NAME = "bitchord_recommendations"
    private const val KEY_HIDDEN_SONGS = "hidden_songs"
    private const val KEY_BLOCKED_ARTISTS = "blocked_artists"

    private val json = Json { ignoreUnknownKeys = true }
    private var prefs: SharedPreferences? = null

    private val _hiddenSongs = MutableStateFlow<Set<String>>(emptySet())
    val hiddenSongs: StateFlow<Set<String>> = _hiddenSongs.asStateFlow()

    private val _blockedArtists = MutableStateFlow<List<BlockedArtist>>(emptyList())
    val blockedArtists: StateFlow<List<BlockedArtist>> = _blockedArtists.asStateFlow()

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun init(context: Context) {
        val store = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = store
        _hiddenSongs.value = store.getStringSet(KEY_HIDDEN_SONGS, emptySet())?.toSet().orEmpty()
        _blockedArtists.value = store.getString(KEY_BLOCKED_ARTISTS, null)
            ?.let { raw -> runCatching { json.decodeFromString<List<BlockedArtist>>(raw) }.getOrNull() }
            .orEmpty()
        _version.value++
    }

    fun hideSong(videoId: String): Boolean {
        val id = videoId.trim()
        if (id.isEmpty()) return false
        val current = _hiddenSongs.value
        if (id in current) return false
        val updated = current + id
        _hiddenSongs.value = updated
        prefs?.edit()?.putStringSet(KEY_HIDDEN_SONGS, updated)?.apply()
        _version.value++
        return true
    }

    fun unhideSong(videoId: String) {
        val id = videoId.trim()
        val current = _hiddenSongs.value
        if (id !in current) return
        val updated = current - id
        _hiddenSongs.value = updated
        prefs?.edit()?.putStringSet(KEY_HIDDEN_SONGS, updated)?.apply()
        _version.value++
    }

    fun clearHiddenSongs() {
        if (_hiddenSongs.value.isEmpty()) return
        _hiddenSongs.value = emptySet()
        prefs?.edit()?.remove(KEY_HIDDEN_SONGS)?.apply()
        _version.value++
    }

    fun blockArtist(id: String?, name: String): Boolean {
        val cleanName = name.trim()
        val cleanId = id?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanName.isEmpty() && cleanId == null) return false
        val normName = normalizeArtistName(cleanName)
        val current = _blockedArtists.value
        if (current.any { (cleanId != null && it.id == cleanId) || (normName.isNotEmpty() && normalizeArtistName(it.name) == normName) }) {
            return false
        }
        val entry = BlockedArtist(id = cleanId, name = cleanName.ifEmpty { cleanId.orEmpty() })
        val updated = current + entry
        _blockedArtists.value = updated
        prefs?.edit()?.putString(KEY_BLOCKED_ARTISTS, json.encodeToString(updated))?.apply()
        _version.value++
        return true
    }

    fun unblockArtist(entry: BlockedArtist) {
        val current = _blockedArtists.value
        val updated = current.filterNot {
            (entry.id != null && it.id == entry.id) ||
                normalizeArtistName(it.name) == normalizeArtistName(entry.name)
        }
        if (updated.size == current.size) return
        _blockedArtists.value = updated
        prefs?.edit()?.putString(KEY_BLOCKED_ARTISTS, json.encodeToString(updated))?.apply()
        _version.value++
    }

    fun clearBlockedArtists() {
        if (_blockedArtists.value.isEmpty()) return
        _blockedArtists.value = emptyList()
        prefs?.edit()?.remove(KEY_BLOCKED_ARTISTS)?.apply()
        _version.value++
    }

    fun isActive(): Boolean = _hiddenSongs.value.isNotEmpty() || _blockedArtists.value.isNotEmpty()

    fun filterSongs(songs: List<Song>): List<Song> {
        val hidden = _hiddenSongs.value
        val artists = _blockedArtists.value
        if (hidden.isEmpty() && artists.isEmpty()) return songs
        val blockedIds = artists.mapNotNull { it.id?.trim()?.takeIf(String::isNotEmpty) }.toSet()
        val blockedNames = artists.mapNotNull { normalizeArtistName(it.name).takeIf(String::isNotEmpty) }.toSet()
        return songs.filterNot { song ->
            isBlocked(
                videoId = song.videoId,
                artistId = song.artistId,
                artistText = song.artist,
                hiddenIds = hidden,
                blockedArtistIds = blockedIds,
                blockedArtistNames = blockedNames,
            )
        }
    }

    fun filterShelves(shelves: List<HomeShelf>): List<HomeShelf> {
        val hidden = _hiddenSongs.value
        val artists = _blockedArtists.value
        if (hidden.isEmpty() && artists.isEmpty()) return shelves
        val blockedIds = artists.mapNotNull { it.id?.trim()?.takeIf(String::isNotEmpty) }.toSet()
        val blockedNames = artists.mapNotNull { normalizeArtistName(it.name).takeIf(String::isNotEmpty) }.toSet()
        return shelves.mapNotNull { shelf ->
            val kept = shelf.items.filterNot { item ->
                val primaryArtist = item.subtitle.substringBefore(" • ").substringBefore(" · ")
                isBlocked(
                    videoId = item.videoId,
                    artistId = item.browseId?.takeIf { it.startsWith("UC") },
                    artistText = primaryArtist.ifBlank { item.title.takeIf { item.browseId?.startsWith("UC") == true } },
                    hiddenIds = hidden,
                    blockedArtistIds = blockedIds,
                    blockedArtistNames = blockedNames,
                )
            }
            if (kept.isEmpty()) null else if (kept.size == shelf.items.size) shelf else shelf.copy(items = kept)
        }
    }

    fun filterSearchResults(rows: List<SearchResult>): List<SearchResult> {
        val hidden = _hiddenSongs.value
        val artists = _blockedArtists.value
        if (hidden.isEmpty() && artists.isEmpty()) return rows
        val blockedIds = artists.mapNotNull { it.id?.trim()?.takeIf(String::isNotEmpty) }.toSet()
        val blockedNames = artists.mapNotNull { normalizeArtistName(it.name).takeIf(String::isNotEmpty) }.toSet()
        return rows.filterNot { row ->
            when (row) {
                is SearchResult.TopTrack -> isBlocked(row.song.videoId, row.song.artistId, row.song.artist, hidden, blockedIds, blockedNames)
                is SearchResult.Track -> isBlocked(row.song.videoId, row.song.artistId, row.song.artist, hidden, blockedIds, blockedNames)
                is SearchResult.Browse -> isBlocked(
                    videoId = null,
                    artistId = row.item.browseId.takeIf { it.startsWith("UC") },
                    artistText = row.item.subtitle.takeIf { it.isNotBlank() } ?: row.item.title,
                    hiddenIds = hidden,
                    blockedArtistIds = blockedIds,
                    blockedArtistNames = blockedNames,
                )
            }
        }
    }

    internal fun normalizeArtistName(name: String): String =
        name.normalizeForMatch()

    internal fun isBlocked(
        videoId: String?,
        artistId: String?,
        artistText: String?,
        hiddenIds: Set<String>,
        blockedArtistIds: Set<String>,
        blockedArtistNames: Set<String>,
    ): Boolean {
        if (!videoId.isNullOrBlank() && videoId in hiddenIds) return true
        if (!artistId.isNullOrBlank() && artistId in blockedArtistIds) return true
        if (!artistText.isNullOrBlank() && blockedArtistNames.isNotEmpty()) {
            val whole = normalizeArtistName(artistText)
            if (whole in blockedArtistNames) return true
            val parts = splitArtists(artistText)
            if (parts.any { it in blockedArtistNames }) return true
        }
        return false
    }
}
