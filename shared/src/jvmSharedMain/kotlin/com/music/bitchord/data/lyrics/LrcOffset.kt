package com.music.bitchord.data.lyrics

private val offsetTag = Regex("""(?im)^[ \t]*\[offset[ \t]*:[ \t]*([+-]?\d+)[ \t]*][ \t]*$""")

// File offsets advance the lyrics for positive values. Apply them once, before
// inferring gaps. The listener's separate output delay still applies at playback.
internal fun List<LyricLine>.applyLrcOffset(source: String): List<LyricLine> {
    val offset = offsetTag.find(source)?.groupValues?.get(1)?.toIntOrNull() ?: return this
    if (offset == 0) return this
    return map { it.shiftedBy(-offset.toLong()) }
}

internal fun LyricLine.shiftedBy(deltaMs: Long): LyricLine {
    if (deltaMs == 0L) return this
    fun shift(ms: Long) = (ms + deltaMs).coerceAtLeast(0L)
    return copy(
        timeMs = shift(timeMs),
        sungUntilMs = sungUntilMs?.let(::shift),
        words = words.map { word ->
            word.copy(
                startMs = shift(word.startMs),
                endMs = shift(word.endMs),
                syllables = word.syllables.map { part ->
                    part.copy(startMs = shift(part.startMs), endMs = shift(part.endMs))
                },
            )
        },
        background = background?.shiftedBy(deltaMs),
    )
}
