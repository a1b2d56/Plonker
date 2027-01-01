package com.music.bitchord.data.lyrics

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Turns the wire formats used by the smaller providers into BitChord lyrics. */
object ProviderLyrics {

    fun parse(raw: String): List<LyricLine>? {
        val content = unescapeTtml(unwrap(raw) ?: return null)
        val lines = when {
            content.contains(Regex("""<tt(?:\s|>)""", RegexOption.IGNORE_CASE)) ||
                content.contains("http://www.w3.org/ns/ttml", ignoreCase = true) -> TtmlLyrics.parse(content)
            SubtitleLyrics.looksLike(content) -> SubtitleLyrics.parse(content)
            KaraokeLrc.looksLike(content) -> KaraokeLrc.parse(content)
            content.trimStart().startsWith("<") -> emptyList()
            else -> EnhancedLrc.parse(content).ifEmpty { LrcLib.parseLrc(content) }
                .ifEmpty { plain(content) }
        }
        return lines.takeIf { found -> found.any { it.text.isNotBlank() } }
    }

    private fun plain(content: String): List<LyricLine> {
        if (content.contains(Regex("""(?i)\b(?:lyrics? (?:not found|unavailable)|error)\b"""))) return emptyList()
        return content.lineSequence().map(String::trim).filter(String::isNotEmpty)
            .filterNot { it.matches(Regex("""\[[A-Za-z]+:.*]""")) }
            .map { LyricLine(0L, it) }.toList()
    }

    /** Providers sometimes wrap the same lyric string in one or two JSON envelopes. */
    internal fun unwrap(raw: String): String? {
        var value = raw.replace("\uFEFF", "").trim()
        if (value.startsWith("```")) {
            value = value.lineSequence().drop(1).toList()
                .let { if (it.lastOrNull()?.trim() == "```") it.dropLast(1) else it }
                .joinToString("\n").trim()
        }
        if (value.isBlank()) return null
        val json = runCatching { lyricsJson.parseToJsonElement(value) }.getOrNull() ?: return value
        return extract(json)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun extract(element: JsonElement): String? = when (element) {
        JsonNull -> null
        is JsonPrimitive -> if (element.isString) {
            val text = element.content.trim()
            val nested = runCatching { lyricsJson.parseToJsonElement(text) }.getOrNull()
            if (nested != null && nested !is JsonPrimitive) extract(nested) else text
        } else null
        is JsonArray -> element.mapNotNull(::extract).joinToString("\n").takeIf { it.isNotBlank() }
        is JsonObject -> {
            if (element["isError"]?.toString() == "true" || element["ok"]?.toString() == "false" ||
                element["error"]?.let { it !is JsonNull && it.toString() !in setOf("false", "\"\"") } == true
            ) return null
            CONTENT_KEYS.asSequence().mapNotNull { element[it]?.let(::extract) }.firstOrNull()
                ?: (element["metadata"] as? JsonObject)?.let(::extract)
                ?: element["words"]?.let(::extract)
        }
    }

    private fun unescapeTtml(value: String): String = if (value.contains("&lt;tt", ignoreCase = true)) {
        value.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
            .replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&")
    } else value

    private val CONTENT_KEYS = listOf(
        "ttml", "ttmlContent", "lyrics", "lrc", "content", "text",
        "plainLyrics", "syncedLyrics", "line", "lines", "lyric",
        "data", "result", "response",
    )
}

/** QQ/QRC and NetEase YRC: millisecond line and word ranges. */
object KaraokeLrc {
    private val LINE = Regex("""^\[(\d{1,8}),(\d{1,8})](.*)$""")
    private val WORD_TIME = Regex("""\((\d{1,8}),(\d{1,8})(?:,-?\d{1,8})?\)""")
    private val XML_BREAK = Regex("""&#(?:0*1[03]|[xX]0*[aAdD]);""")
    private val CONTENT = Regex("""LyricContent\s*=\s*\"([^\"]*)\"""", RegexOption.IGNORE_CASE)
    private val SPACES = Regex(""" {2,}""")

    fun looksLike(raw: String): Boolean = lyricContent(raw).lineSequence().any { line ->
        LINE.matchEntire(line.trim())?.groupValues?.get(3)?.let {
            WORD_TIME.containsMatchIn(it)
        } == true
    }

    fun parse(raw: String): List<LyricLine> {
        val content = lyricContent(raw)
        val rows = content.lineSequence().mapNotNull { source ->
            val match = LINE.matchEntire(source.trim()) ?: return@mapNotNull null
            val lineStart = match.groupValues[1].toLong()
            val lineDuration = match.groupValues[2].toLong()
            val body = match.groupValues[3]
            // Scan the timestamps once. YRC puts the clock before each run, QRC
            // after it. Anything between clocks, including parentheses, is text.
            val marks = WORD_TIME.findAll(body).toList()
            if (marks.isEmpty()) return@mapNotNull null
            val prefix = body.substring(0, marks.first().range.first)
            val suffix = body.substring(marks.last().range.last + 1)
            val beforeText = prefix.isBlank() || suffix.trim().length > prefix.trim().length
            val words = wordsFromRuns(marks.mapIndexed { index, mark ->
                val start = if (beforeText) mark.range.last + 1 else marks.getOrNull(index - 1)?.range?.last?.plus(1) ?: 0
                val end = if (beforeText) marks.getOrNull(index + 1)?.range?.first ?: body.length else mark.range.first
                timedRun(body.substring(start, end), mark.groupValues[1], mark.groupValues[2])
            })
            if (words.isEmpty()) return@mapNotNull null
            LyricLine(
                timeMs = minOf(lineStart, words.first().startMs),
                // A stamp on a lone space (YRC times the pause between two
                // words that way) would otherwise leave two spaces in a row.
                text = EnhancedLrc.decodeEntities(body.replace(WORD_TIME, "")).replace(SPACES, " ").trim(),
                words = words,
                sungUntilMs = (lineStart + lineDuration).takeIf { lineDuration > 0 },
            )
        }.filter { it.text.isNotEmpty() }.sortedBy { it.timeMs }.toList()
        return rows.applyLrcOffset(content).withInstrumentalGaps()
    }

    private fun timedRun(text: String, start: String, duration: String): TimedRun {
        val startMs = start.toLong()
        return TimedRun(startMs, startMs + duration.toLong(), EnhancedLrc.decodeEntities(text))
    }

    private fun lyricContent(raw: String): String = CONTENT.find(raw)?.groupValues?.get(1)
        ?.replace(XML_BREAK, "\n")
        ?.replace("&quot;", "\"")?.replace("&apos;", "'")?.replace("&lt;", "<")
        ?.replace("&gt;", ">")?.replace("&amp;", "&") ?: raw
}
