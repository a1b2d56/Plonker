package com.music.bitchord.data.lyrics

import com.music.bitchord.data.metadata.Id3Frames
import com.music.bitchord.data.metadata.bytes
import java.io.DataInputStream
import java.nio.charset.Charset

/** Both ordinary lyrics frames containing LRC and the binary SYLT clock are common in MP3s. */
internal object Id3Lyrics {
    private val ids = setOf("USLT", "ULT", "SYLT", "SLT", "TXXX", "TXX")

    fun read(input: DataInputStream, limit: Int): String? {
        val choices = TimedLyricsFields()
        Id3Frames.visit(input.bytes(10), input, limit, ids, EmbeddedLyrics.MAX_LRC_BYTES) { id, body ->
            val fields = TextFields(body)
            when (id) {
                "USLT", "ULT" -> {
                    fields.position = 4 // encoding and three-byte language
                    if (fields.next() != null) choices.offer("LYRICS", fields.rest())
                }
                "TXXX", "TXX" -> {
                    val name = fields.next()
                    if (name != null && choices.accepts(name)) choices.offer(name, fields.rest())
                }
                "SYLT", "SLT" -> choices.offer("SYLT", synchronised(body, fields))
            }
            choices.complete
        }
        return choices.text
    }

    /** A UTF-16 terminator must start on a code-unit boundary, including after each timestamp. */
    private class TextFields(private val body: ByteArray) {
        var position = 1
        private var charset: Charset? = when (body.firstOrNull()?.toInt()) {
            0 -> Charsets.ISO_8859_1
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> null
        }
        private val width = if (body.firstOrNull()?.toInt() in 1..2) 2 else 1

        fun next(): String? {
            var end = position
            while (end <= body.size - width) {
                if (body[end].toInt() == 0 && (width == 1 || body[end + 1].toInt() == 0)) {
                    val text = decode(end)
                    position = end + width
                    return text
                }
                end += width
            }
            return null
        }

        fun rest(): String? = decode(body.size)?.trimEnd('\u0000')

        private fun decode(end: Int): String? {
            if (position > end || (end - position) % width != 0) return null
            if (body[0].toInt() == 1 && end - position >= 2) {
                // A single BOM on the descriptor can set the byte order for all later fields.
                when ((body[position].toInt() and 255) * 256 + (body[position + 1].toInt() and 255)) {
                    0xfeff -> charset = Charsets.UTF_16BE
                    0xfffe -> charset = Charsets.UTF_16LE
                }
            }
            return String(body, position, end - position, charset ?: return null).removePrefix("\uFEFF")
        }
    }

    private data class Cue(val ms: Long, val text: String)

    private fun synchronised(body: ByteArray, fields: TextFields): String? {
        // Timestamp format 1 counts MPEG frames. It cannot be interpreted as milliseconds.
        if (body.size < 7 || body[4].toInt() != 2 || body[5].toInt() !in 0..1) return null
        fields.position = 6
        fields.next() ?: return null
        val cues = mutableListOf<Cue>()
        while (fields.position < body.size) {
            val text = fields.next() ?: return null
            if (fields.position > body.size - 4 || cues.size >= 16_384) return null
            var ms = 0L
            repeat(4) { ms = (ms shl 8) or (body[fields.position++].toLong() and 255) }
            if (ms >= 60_000_000 || ms < (cues.lastOrNull()?.ms ?: 0L)) return null
            cues.add(Cue(ms, text.replace("\r\n", "\n").replace('\r', '\n')))
        }
        // With explicit line breaks, entries can be individual syllables.
        // A tag without line breaks generally supplies one complete line per cue.
        val hasBreaks = cues.any { '\n' in it.text }
        return buildString {
            var newLine = true
            for ((ms, text) in cues) {
                val time = (ms / 60000).toString().padStart(2, '0') + ":" +
                    (ms / 1000 % 60).toString().padStart(2, '0') + "." +
                    (ms % 1000).toString().padStart(3, '0')
                for ((index, part) in text.split('\n').withIndex()) {
                    if (index > 0 || !hasBreaks) newLine = true
                    if (part.isEmpty()) continue
                    if (newLine) {
                        if (isNotEmpty()) append('\n')
                        append("[$time]")
                        newLine = false
                    }
                    if (hasBreaks) {
                        if (part.first().isWhitespace()) append(' ')
                        append("<$time>")
                    }
                    append(part.trimStart().replace("&", "&amp;").replace("<", "&lt;"))
                }
            }
        }
    }
}

/** Prefer word timing. A blank or untimed field must not hide a usable fallback. */
internal class TimedLyricsFields {
    var text: String? = null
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
        if (LrcLib.parseLrc(value).none { it.text.isNotBlank() }) return
        rank = level
        text = value
    }
}
