package com.music.bitchord.data.lyrics

/** SRT and WebVTT cues use an explicit interval, unlike an ordinary LRC line. */
object SubtitleLyrics {
    private const val CLOCK = """(?:\d{1,3}:)?[0-5]?\d:[0-5]\d[.,]\d{1,3}"""
    private val interval = Regex("""^($CLOCK)[ \t]+-->[ \t]+($CLOCK)(?:[ \t]+.*)?$""")
    private val stamp = Regex("""<($CLOCK)>""")
    private val tag = Regex("""</?(?:b|i|u|c|v|lang|ruby|rt|font)(?:[. \t][^<>]{0,256})?>""", RegexOption.IGNORE_CASE)
    private val breakTag = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val spaces = Regex("""[ \t]+""")

    internal fun looksLike(raw: String): Boolean =
        raw.startsWith("WEBVTT") || ("-->" in raw && raw.lineSequence().take(4).any { interval.matches(it.trim()) })

    fun parse(raw: String): List<LyricLine> {
        val lines = ArrayList<LyricLine>()
        var blockLine = 0
        var skip = false
        var start = 0L
        var end = 0L
        val body = StringBuilder()
        fun finish() {
            if (!skip && end > start && body.isNotEmpty()) {
                cue(start, end, body.toString())?.let(lines::add)
            }
            blockLine = 0
            skip = false
            start = 0L
            end = 0L
            body.clear()
        }

        for (source in raw.removePrefix("\uFEFF").lineSequence()) {
            val line = source.trim()
            if (line.isEmpty()) {
                finish()
                continue
            }
            if (skip) continue
            blockLine++
            if (end > start) {
                if (body.isNotEmpty()) body.append(' ')
                body.append(line)
                if (body.length > 16_384) skip = true
                continue
            }
            if (blockLine == 1 && (line == "NOTE" || line.startsWith("NOTE ") || line.startsWith("NOTE\t") ||
                    line == "STYLE" || line == "REGION" || line.startsWith("WEBVTT"))) {
                skip = true
                continue
            }
            val range = interval.matchEntire(line)
            if (range == null) {
                // A single optional cue identifier may precede the timing line.
                skip = blockLine > 1 || "-->" in line
                continue
            }
            start = clock(range.groupValues[1])
            end = clock(range.groupValues[2])
            if (start < 0 || end <= start) skip = true
        }
        finish()
        return lines.sortedBy { it.timeMs }.withInstrumentalGaps()
    }

    private fun clock(raw: String) = TtmlLyrics.time(raw.replace(',', '.')) ?: -1L

    private fun cue(start: Long, end: Long, body: String): LyricLine? {
        val clean = breakTag.replace(tag.replace(body, ""), " ")
        val text = EnhancedLrc.decodeEntities(stamp.replace(clean, "")).replace(spaces, " ").trim()
        if (text.isBlank()) return null
        return LyricLine(start, text, timedWords(start, end, clean), sungUntilMs = end)
    }

    /** An invalid inline timestamp loses the word sweep, never the readable cue. */
    private fun timedWords(start: Long, end: Long, clean: String): List<LyricWord> {
        val runs = ArrayList<TimedRun>()
        var from = 0
        var time = start
        for (match in stamp.findAll(clean)) {
            val next = clock(match.groupValues[1])
            if (next !in time..end) return emptyList()
            val part = clean.substring(from, match.range.first)
            if (part.isNotEmpty()) runs += TimedRun(time, next, EnhancedLrc.decodeEntities(part))
            from = match.range.last + 1
            time = next
        }
        if (from == 0) return emptyList()
        if (from < clean.length) runs += TimedRun(time, end, EnhancedLrc.decodeEntities(clean.substring(from)))
        return wordsFromRuns(runs)
    }
}
