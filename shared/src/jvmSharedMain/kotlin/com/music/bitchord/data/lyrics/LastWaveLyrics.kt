package com.music.bitchord.data.lyrics

import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlin.math.abs

/** LastWave Originals returns absolute millisecond timings, including separate backing lines. */
internal object LastWaveLyrics {
    private val youtubeId = Regex("[A-Za-z0-9_-]{11}")

    suspend fun lyrics(
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
        isrc: String?,
        videoId: String,
    ): List<LyricLine>? {
        // Local file ids and library URIs are private to this installation.
        val id = videoId.takeIf(youtubeId::matches)
        if (id == null && isrc.isNullOrBlank() && (title.isBlank() || artist.isBlank())) return null
        val url = "https://clashgram.org/v1/lyrics".toHttpUrl().newBuilder().apply {
            if (title.isNotBlank()) addQueryParameter("title", title)
            if (artist.isNotBlank()) addQueryParameter("artist", artist)
            if (!album.isNullOrBlank()) addQueryParameter("album", album)
            if (durationMs >= 1000) addQueryParameter("duration", (durationMs / 1000).toString())
            if (!isrc.isNullOrBlank()) addQueryParameter("isrc", isrc)
            if (id != null) addQueryParameter("yt_id", id)
        }.build()
        return parse(catalogueGet(url) ?: return null, durationMs)
    }

    @Serializable
    private data class Document(val durationMs: Long = 0, val lines: List<Row>)

    @Serializable
    private data class Row(
        val text: String,
        val start: Long,
        val end: Long? = null,
        val words: List<Part> = emptyList(),
        val isBg: Boolean = false,
        val vocalist: String? = null,
    )

    @Serializable
    private data class Part(val text: String, val start: Long, val end: Long? = null)

    internal fun parse(raw: String, durationMs: Long): List<LyricLine>? {
        val document = runCatching { lyricsJson.decodeFromString<Document>(raw) }.getOrNull() ?: return null
        if (durationMs > 0 && document.durationMs > 0 && abs(durationMs - document.durationMs) > 8_000) return null
        val rows = document.lines.filter { it.start >= 0 && it.text.isNotBlank() }
            .sortedWith(compareBy<Row> { it.start }.thenBy { it.isBg })
        val lines = mutableListOf<LyricLine>()
        val duration = document.durationMs.takeIf { it > 0 } ?: durationMs
        val leads = rows.filterNot { it.isBg }
        var leadIndex = 0
        for (row in rows) {
            if (!row.isBg) leadIndex++
            val end = row.end?.takeIf { it > row.start }
                ?: leads.getOrNull(leadIndex)?.start?.takeIf { it > row.start }
                ?: duration.takeIf { it > row.start }
            val line = LyricLine(
                timeMs = row.start,
                text = row.text.trim(),
                words = row.timedWords(end),
                sungUntilMs = end,
                alignment = if (row.vocalist == "v2") LyricAlignment.End else LyricAlignment.Start,
            )
            val lead = lines.lastOrNull()
            if (row.isBg && lead != null && lead.background == null && row.start < (lead.sungUntilMs ?: Long.MAX_VALUE)) {
                lines[lines.lastIndex] = lead.copy(background = line)
            } else {
                lines += line
            }
        }
        return lines.takeIf { it.isNotEmpty() }?.withInstrumentalGaps()
    }

    // Use the original spaces to distinguish two words from two syllables.
    // Incomplete spans fall back to the intact line instead of dropping text.
    private fun Row.timedWords(until: Long?): List<LyricWord> {
        val parts = words.filter { it.text.isNotBlank() }
        if (parts.isEmpty()) return emptyList()
        var cursor = 0
        val runs = parts.mapIndexed { index, part ->
            val token = part.text.trim()
            val from = text.indexOf(token, cursor)
            if (from < 0 || part.start < 0 || text.substring(cursor, from).isNotBlank()) return emptyList()
            val space = if (from > cursor) " " else ""
            cursor = from + token.length
            val end = part.end ?: parts.getOrNull(index + 1)?.start ?: until ?: part.start + 800
            if (end < part.start) return emptyList()
            TimedRun(part.start, end, space + token)
        }
        if (text.substring(cursor).isNotBlank()) return emptyList()
        return wordsFromRuns(runs, spacingIsExplicit = true)
    }
}
