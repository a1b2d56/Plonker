package com.music.bitchord.data.lyrics

/** Prefer word timing. A blank or untimed field must not hide a usable fallback. */
internal class TimedLyricsFields {
    var text: String? = null
        private set
    var lines: List<LyricLine>? = null
        private set
    private var rank = 0
    val complete get() = rank == 4

    private fun priority(name: String) = when (name.trim().uppercase()) {
        WORD_LYRICS_FIELD -> 4
        "SYLT" -> 3
        "SYNCEDLYRICS", "SYNCED LYRICS" -> 2
        "LYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS" -> 1
        else -> 0
    }

    fun accepts(name: String) = priority(name) > rank

    fun offer(name: String, value: String?) {
        val level = priority(name)
        if (level <= rank || value.isNullOrBlank() || value.length > EmbeddedLyrics.MAX_LRC_BYTES) return
        val parsed = LrcLib.parseLrc(value)
        if (parsed.none { it.text.isNotBlank() }) return
        lines = parsed
        rank = level
        text = value
    }
}
