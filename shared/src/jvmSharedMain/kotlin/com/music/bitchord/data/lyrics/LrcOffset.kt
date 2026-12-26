package com.music.bitchord.data.lyrics

private val offsetTag = Regex("""(?im)^[ \t]*\[offset[ \t]*:[ \t]*([+-]?\d+)[ \t]*][ \t]*$""")

// File offsets advance the lyrics for positive values. Apply them once, before
// inferring gaps. The listener's separate output delay still applies at playback.
internal fun List<LyricLine>.applyLrcOffset(source: String): List<LyricLine> {
    val offset = offsetTag.find(source)?.groupValues?.get(1)?.toIntOrNull() ?: return this
    if (offset == 0) return this
    fun shift(ms: Long) = (ms - offset).coerceAtLeast(0L)
    fun adjust(line: LyricLine): LyricLine = line.copy(
        timeMs = shift(line.timeMs),
        sungUntilMs = line.sungUntilMs?.let(::shift),
        words = line.words.map { word ->
            word.copy(
                startMs = shift(word.startMs),
                endMs = shift(word.endMs),
                syllables = word.syllables.map { part ->
                    part.copy(startMs = shift(part.startMs), endMs = shift(part.endMs))
                },
            )
        },
        background = line.background?.let(::adjust),
    )
    return map(::adjust)
}
