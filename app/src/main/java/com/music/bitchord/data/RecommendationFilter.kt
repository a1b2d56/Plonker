package com.music.bitchord.data

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.canvas.normalizeForMatch
import com.music.bitchord.data.canvas.splitArtists
import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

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

    /** Take one consistent set of lookup tables for a whole feed, including guest credits. */
    internal class Rules(private val hidden: Set<String>, artists: List<BlockedArtist>) {
        private val ids = artists.mapNotNull { it.id?.trim()?.takeIf(String::isNotEmpty) }.toSet()
        private val names = artists.mapNotNull { normalizeArtistName(it.name).takeIf(String::isNotEmpty) }.toSet()

        private fun blockedCredit(credit: ArtistRef): Boolean =
            credit.browseId in ids || (names.isNotEmpty() && normalizeArtistName(credit.name) in names)

        fun blocks(song: Song): Boolean =
            song.artists.any(::blockedCredit) ||
                isBlocked(song.videoId, song.artistId, song.artist, hidden, ids, names)

        fun blocksCard(
            videoId: String?,
            browseId: String?,
            title: String,
            subtitle: String,
            credits: List<ArtistRef>,
            artistPage: Boolean = browseId?.startsWith("UC") == true,
        ): Boolean {
            if (videoId in hidden || credits.any(::blockedCredit)) return true
            // Artist cards put the name above a subscriber count. Other rows can
            // begin with a type label ("Song • Artist • Album").
            val byline = when {
                names.isEmpty() -> null
                artistPage -> title
                else -> InnertubeParser.artistFromSubtitle(subtitle.replace(" · ", " • "))
            }
            return isBlocked(null, browseId.takeIf { artistPage }, byline, hidden, ids, names)
        }
    }

    internal fun rules(): Rules? =
        if (isActive()) Rules(_hiddenSongs.value, _blockedArtists.value) else null

    fun filterSongs(songs: List<Song>): List<Song> {
        val rules = rules() ?: return songs
        return songs.filterNot(rules::blocks)
    }

    fun filterShelves(shelves: List<HomeShelf>): List<HomeShelf> {
        val rules = rules() ?: return shelves
        return shelves.mapNotNull { shelf ->
            val kept = shelf.items.filterNot {
                rules.blocksCard(it.videoId, it.browseId, it.title, it.subtitle, it.channels)
            }
            if (kept.isEmpty()) null else if (kept.size == shelf.items.size) shelf else shelf.copy(items = kept)
        }
    }

    fun filterSearchResults(rows: List<SearchResult>): List<SearchResult> {
        val rules = rules() ?: return rows
        return rows.filterNot { row ->
            when (row) {
                is SearchResult.TopTrack -> rules.blocks(row.song)
                is SearchResult.Track -> rules.blocks(row.song)
                is SearchResult.Browse -> with(row.item) {
                    rules.blocksCard(null, browseId, title, subtitle, channels, type == BrowseType.ARTIST || browseId.startsWith("UC"))
                }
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
