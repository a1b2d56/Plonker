package com.music.bitchord.data.lyrics

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlin.math.abs

/** Catalogue ids are resolved from public track metadata. No playback account is needed. */
internal object CatalogueLyrics {
    private const val TOLERANCE_MS = 8_000L
    private val artistSeparator = Regex("""(?i)[,;/]|\s+(?:&|feat\.?|ft\.?|featuring)\s+""")

    private fun String.key() = lowercase().filter(Char::isLetterOrDigit)

    private fun JsonObject.field(key: String) =
        (get(key) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    private fun JsonObject.rows(key: String): List<JsonObject> =
        (get(key) as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

    private fun String?.jsonObject(): JsonObject? {
        val raw = this ?: return null
        return runCatching { lyricsJson.parseToJsonElement(raw) as? JsonObject }.getOrNull()
    }

    private fun matches(title: String, artist: String, found: String?, performer: String?): Boolean {
        if (found.isNullOrBlank() || performer.isNullOrBlank()) return false
        val name = title.key()
        if (name.isEmpty() || found.forLyricsSearch().key() != name) return false
        val wanted = artist.split(artistSeparator).map { it.key() }.filter { it.isNotEmpty() }
        return performer.split(artistSeparator).any { it.key() in wanted }
    }

    private fun List<JsonObject>.closest(durationMs: Long, length: (JsonObject) -> Long?): JsonObject? {
        if (durationMs <= 0) return firstOrNull()
        return mapNotNull { track ->
            val ms = length(track)?.takeIf { it > 0 } ?: return@mapNotNull null
            val difference = abs(ms - durationMs)
            if (difference <= TOLERANCE_MS) track to difference else null
        }.minByOrNull { it.second }?.first
    }

    suspend fun zarz(
        title: String,
        artist: String,
        durationMs: Long,
        get: suspend (HttpUrl) -> String? = ::catalogueGet,
    ): List<LyricLine>? {
        if (title.isBlank() || artist.isBlank()) return null
        val search = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", "$title $artist")
            .addQueryParameter("entity", "song")
            .addQueryParameter("limit", "10")
            .build()
        val track = get(search).jsonObject()?.rows("results")
            ?.filter { matches(title, artist, it.field("trackName"), it.field("artistName")) }
            ?.closest(durationMs) { it.field("trackTimeMillis")?.toLongOrNull() } ?: return null
        val id = track.field("trackId")?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        val url = "https://api.zarz.moe/apple-music/lyrics".toHttpUrl().newBuilder()
            .addQueryParameter("id", id.toString())
            .addQueryParameter("v", "1")
            .build()
        return parsePayload(get(url) ?: return null)
    }

    suspend fun deezer(
        title: String,
        artist: String,
        durationMs: Long,
        get: suspend (HttpUrl) -> String? = ::catalogueGet,
    ): List<LyricLine>? {
        if (title.isBlank() || artist.isBlank()) return null
        val search = "https://api.deezer.com/2.0/search/track".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$artist $title")
            .addQueryParameter("limit", "10")
            .build()
        val track = get(search).jsonObject()?.rows("data")
            ?.filter { matches(title, artist, it.field("title"), (it["artist"] as? JsonObject)?.field("name")) }
            ?.closest(durationMs) { it.field("duration")?.toLongOrNull()?.times(1000L) } ?: return null
        val id = track.field("id")?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        val url = "https://lyrics.paxsenix.org/deezer/lyrics".toHttpUrl().newBuilder()
            .addQueryParameter("id", id.toString()).build()
        return parsePayload(get(url) ?: return null)
    }

    /** Both proxies use timestamped syllables, but Deezer can also return a single LRC string. */
    internal fun parsePayload(raw: String): List<LyricLine>? {
        val root = raw.jsonObject() ?: return if (raw.trimStart().startsWith('"')) {
            ProviderLyrics.parse(raw)
        } else {
            LrcLib.parseLrc(raw).takeIf { it.any { line -> line.text.isNotBlank() } }
        }
        if (root["error"] is JsonObject || root.field("error")?.let { it != "false" } == true ||
            root.field("success") == "false" || root.field("ok") == "false"
        ) return null
        if (!root.field("type").equals("unsynced", ignoreCase = true)) {
            val content = root["content"] as? JsonArray ?: root["lyrics"] as? JsonArray
            if (content != null) {
                val timed = JsonObject(mapOf("content" to content))
                PaxSenix.parseTimedApple(timed.toString())?.let { return it }
            }
        }
        return listOf("ttmlContent", "elrc", "lrc", "lyrics", "lyric", "lyrics_text", "plain_lyrics", "plain")
            .firstNotNullOfOrNull { key -> root.field(key)?.let(ProviderLyrics::parse) }
    }
}
