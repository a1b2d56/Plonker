package com.music.bitchord.data.lyrics

/**
 * Enhanced ("A2") LRC — a normal LRC line with a stamp in front of each word:
 *
 * ```
 * [00:27.39]<00:27.39>I <00:27.54>been <00:27.74>tryna <00:28.07>call
 * ```
 *
 * This is what Musixmatch's rich sync becomes, and it is what SimpMusic
 * serves. Only starts are written down, so each word runs until the next one
 * begins, and the last word of a line until the next line does.
 */
object EnhancedLrc {

    /** Empty when [lrc] carries no word stamps so the caller can use line sync. */
    fun parse(lrc: String): List<LyricLine> {
        if ('<' !in lrc) return emptyList()
        val rows = LrcLib.timedRows(lrc)
        if (rows.none { it.isWordSynced }) return emptyList()
        return rows.mapIndexedNotNull { index, row ->
            if (row.isGap) return@mapIndexedNotNull null
            if (!row.isWordSynced) return@mapIndexedNotNull row
            val words = row.words.finishLastWord(rows.getOrNull(index + 1)?.timeMs)
            row.copy(
                timeMs = minOf(row.timeMs, words.first().startMs),
                text = words.joinToString(" ") { it.text },
                words = words,
            )
        }.applyLrcOffset(lrc).withInstrumentalGaps()
    }

    /** A missing closing stamp leaves the final word or syllable with zero duration. */
    private fun List<LyricWord>.finishLastWord(nextLine: Long?): List<LyricWord> {
        val word = last()
        val part = word.syllables.lastOrNull()
        val start = part?.startMs ?: word.startMs
        if (word.endMs > start) return this
        val end = nextLine?.coerceAtLeast(start) ?: (start + TAIL_MS)
        val syllables = if (part == null) emptyList() else word.syllables.dropLast(1) + part.copy(endMs = end)
        return dropLast(1) + word.copy(endMs = end, syllables = syllables)
    }

    /**
     * SimpMusic serves its rich sync HTML-escaped, so an apostrophe arrives as
     * `&#x27;` and would be sung literally. Metrolist shipped that bug; this
     * is the fix.
     */
    fun decodeEntities(text: String): String {
        if ('&' !in text) return text
        return text
            .replace(Regex("&#x([0-9a-fA-F]+);")) { codePoint(it, 16) }
            .replace(Regex("&#(\\d+);")) { codePoint(it, 10) }
            .replace("&apos;", "'")
            .replace("&quot;", "\"")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            // Last, so "&amp;#x27;" doesn't decode twice into an apostrophe.
            .replace("&amp;", "&")
    }

    /**
     * The character a numeric entity names, emoji included (a Char holds only
     * half of one); an entity naming no character is left as written, never
     * thrown on, since every LRC line now comes through here.
     */
    private fun codePoint(match: MatchResult, radix: Int): String {
        val value = match.groupValues[1].toIntOrNull(radix)
        return if (value != null && Character.isValidCodePoint(value)) String(Character.toChars(value)) else match.value
    }

    private const val TAIL_MS = 800L
}
