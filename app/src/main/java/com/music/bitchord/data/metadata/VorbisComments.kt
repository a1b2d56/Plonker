package com.music.bitchord.data.metadata

import java.io.ByteArrayOutputStream
import java.io.DataInputStream

/** A FLAC metadata block or the tag packet of an Ogg Vorbis / Opus stream. */
internal class VorbisComments(private val input: DataInputStream, private val length: Int) {
    /** Read just the requested fields. Skipping a large cover should not decode it as text. */
    fun visit(maxValue: Int, accepts: (String) -> Boolean, consume: (String, String) -> Boolean) {
        var left = length
        fun number(): Int {
            if (left < 4) return -1
            left -= 4
            return Integer.reverseBytes(input.readInt())
        }
        val vendor = number()
        if (vendor !in 0..left) return
        input.skipFully(vendor)
        left -= vendor
        val count = number()
        if (count !in 0..10_000) return
        repeat(count) {
            val size = number()
            if (size !in 0..left) return
            left -= size
            val prefix = input.bytes(minOf(size, 64))
            val separator = prefix.indexOf('='.code.toByte())
            val rest = size - prefix.size
            val key = if (separator > 0) prefix.decodeToString(0, separator) else ""
            val valueSize = size - separator - 1
            if (separator <= 0 || valueSize !in 1..maxValue || !accepts(key)) {
                input.skipFully(rest)
                return@repeat
            }
            val value = if (rest == 0) {
                prefix.decodeToString(separator + 1)
            } else {
                val bytes = ByteArray(valueSize)
                prefix.copyInto(bytes, startIndex = separator + 1)
                input.readFully(bytes, valueSize - rest, rest)
                bytes.decodeToString()
            }
            if (consume(key, value)) return
        }
    }

    companion object {
        /** Only the first four packets and at most 64 pages (under 4 MiB) are considered. */
        fun ogg(read: (Int) -> ByteArray): VorbisComments? {
            val pending = ByteArrayOutputStream()
            var packets = 0
            var serial: Int? = null
            repeat(64) {
                val head = read(27)
                if (head.size != 27 || head.decodeToString(0, 4) != "OggS" || head[4].toInt() != 0) return null
                val streamId = java.nio.ByteBuffer.wrap(head, 14, 4).int
                if (serial != null && streamId != serial) return null
                serial = streamId
                val continued = head[5].toInt() and 1 != 0
                if (continued != (pending.size() != 0)) return null
                val count = head[26].toInt() and 255
                val segments = read(count)
                if (segments.size != count) return null
                val size = segments.sumOf { it.toInt() and 255 }
                val body = read(size)
                if (body.size != size) return null
                var offset = 0
                for (segment in segments) {
                    val n = segment.toInt() and 255
                    pending.write(body, offset, n)
                    offset += n
                    if (n == 255) continue
                    val packet = pending.toByteArray()
                    pending.reset()
                    val start = when {
                        packet.size >= 7 && packet.decodeToString(0, 7) == "\u0003vorbis" -> 7
                        packet.size >= 8 && packet.decodeToString(0, 8) == "OpusTags" -> 8
                        else -> null
                    }
                    if (start != null) {
                        val length = packet.size - start
                        return VorbisComments(DataInputStream(packet.inputStream(start, length)), length)
                    }
                    if (++packets >= 4) return null
                }
            }
            return null
        }
    }
}
