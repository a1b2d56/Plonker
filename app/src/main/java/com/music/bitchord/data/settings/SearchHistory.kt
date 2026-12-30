package com.music.bitchord.data.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.withCorrectedType

/**
 * What's been searched for lately, kept on this device only.
 *
 * YouTube Music has an account-level search history, but reading it back needs
 * a separate signed-in call on every keystroke's worth of empty query — and it
 * would be wrong for a signed-out user. A local list is instant, works either
 * way, and is what Spotify and Apple Music show in the same spot.
 *
 * Stored as JSON rather than a delimited string: a query can contain any
 * character, separators included.
 */
object SearchHistory {

    private lateinit var prefs: SharedPreferences
    private val json = Json
    private val serializer = ListSerializer(SearchHistoryEntity.serializer())
    private val addonSerializer = ListSerializer(String.serializer())

    private val _recent = MutableStateFlow<List<SearchHistoryEntity>>(emptyList())

    /** Most recent first. */
    val recent: StateFlow<List<SearchHistoryEntity>> = _recent.asStateFlow()

    private val _addonRecent = MutableStateFlow<List<String>>(emptyList())

    /**
     * What was typed into the Addons search, most recent first. Text only: an
     * addon search has no entity worth remembering, and re-running the words
     * is what a tap on it should do.
     */
    val addonRecent: StateFlow<List<String>> = _addonRecent.asStateFlow()

    fun recordAddonQuery(query: String) {
        if (AppSettings.pauseSearchHistory.value) return
        val text = query.trim()
        if (text.isEmpty()) return
        saveAddon(recentQueries((listOf(text) + _addonRecent.value).asSequence()))
    }

    fun removeAddonQuery(query: String) = saveAddon(_addonRecent.value.filterNot { it == query })

    fun clearAddonQueries() = saveAddon(emptyList())

    private fun saveAddon(value: List<String>) {
        _addonRecent.value = value
        prefs.edit().putString(KEY_ADDON_HISTORY, json.encodeToString(addonSerializer, value)).apply()
    }

    fun init(context: Context) {
        prefs = context.getSharedPreferences("bitchord_settings", Context.MODE_PRIVATE)
        reload()
    }

    /**
     * Re-reads the list off disk.
     *
     * This shares its preference file with [AppSettings], so an import replaces
     * what is stored here without ever calling [record] — and the flow above
     * would otherwise go on serving the list the old device had.
     */
    fun reload() {
        if (!this::prefs.isInitialized) return
        _recent.value = decodeRecentEntities(prefs.getString(KEY_HISTORY, null))
        _addonRecent.value = decodeRecentQueries(prefs.getString(KEY_ADDON_HISTORY, null))
    }

    /**
     * Records [entity], or moves it back to the top if it's already there.
     * Matching is by id so re-tapping an existing entity updates its timestamp.
     */
    fun record(entity: SearchHistoryEntity) {
        // Paused: the search still runs, it just isn't remembered.
        if (AppSettings.pauseSearchHistory.value) return
        if (entity.id.isBlank()) return
        save(recentEntities((listOf(entity) + _recent.value).asSequence()))
    }

    fun remove(id: String) {
        save(_recent.value.filterNot { it.id == id })
    }

    fun clear() = save(emptyList())

    private fun save(value: List<SearchHistoryEntity>) {
        _recent.value = value
        prefs.edit().putString(KEY_HISTORY, json.encodeToString(serializer, value)).apply()
    }

    private const val KEY_HISTORY = "search_history"
    private const val KEY_ADDON_HISTORY = "addon_search_history"
}

private const val MAX_ENTRIES = 20

internal val SearchHistoryEntity.savedQuery: String?
    get() = if (entityType == EntityType.TRACK && id.startsWith("q:")) {
        id.removePrefix("q:").trim().ifEmpty { title.trim() }
    } else null

/** Only free text is case insensitive. Two video ids can differ by one capital letter. */
private fun recentEntities(rows: Sequence<SearchHistoryEntity>): List<SearchHistoryEntity> =
    rows.filter { it.id.isNotBlank() }
        .mapNotNull { row ->
            if (!row.id.startsWith("q:")) return@mapNotNull row.withCorrectedType()
            // Some backups have only the prefix in the id. The title distinguishes those rows.
            val query = row.savedQuery?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            row.copy(id = "q:$query", title = row.title.ifBlank { query })
        }
        .distinctBy { row -> row.savedQuery?.let { "q:${it.lowercase()}" } ?: row.id }
        .take(MAX_ENTRIES)
        .toList()

private fun recentQueries(rows: Sequence<String>): List<String> =
    rows.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(MAX_ENTRIES).toList()

private fun historyRows(raw: String?) =
    raw?.let { runCatching { Json.parseToJsonElement(it) as? JsonArray }.getOrNull() }.orEmpty().asSequence()

/** Restored data can contain obsolete row types and repeated Compose list keys. */
internal fun decodeRecentEntities(raw: String?): List<SearchHistoryEntity> =
    recentEntities(historyRows(raw).mapNotNull { row ->
        runCatching { Json.decodeFromJsonElement(SearchHistoryEntity.serializer(), row) }.getOrNull()
    })

internal fun decodeRecentQueries(raw: String?): List<String> =
    recentQueries(historyRows(raw).mapNotNull { (it as? JsonPrimitive)?.takeIf { value -> value.isString }?.content })
