package com.music.bitchord.data.metadata

import java.io.DataInputStream
import java.io.InputStream

/** A bounded ID3v2 walk for both artwork and lyrics. Unrelated frames stay on disk. */
internal object Id3Frames {
    fun size(header: ByteArray): Int {
        if (header.size < 10 || header.decodeToString(0, 3) != "ID3") return -1
        if (header[3].toInt() !in 2..4) return -1
        return synchsafe(header, 6)
    }

    /** [input] starts immediately after the ten-byte header. Returning true ends the walk. */
    fun visit(
        header: ByteArray,
        input: InputStream,
        limit: Int,
        ids: Set<String>,
        maxFrame: Int,
        accept: (String, ByteArray) -> Boolean,
    ) {
        val size = size(header)
        if (size !in 1..limit) return
        val version = header[3].toInt()
        val flags = header[5].toInt()
        val extended = flags and 0x40 != 0
        if (version == 2 && extended) return // Compressed tag.
        val unsync = flags and 0x80 != 0

        fun walk(stream: DataInputStream, length: Int, frameUnsync: Boolean): Boolean {
            var left = length
            if (extended) {
                if (left < 4) return false
                // v2.3 excludes the size word. v2.4 includes it.
                val extra = if (version == 4) synchsafe(stream.bytes(4), 0) - 4 else stream.readInt()
                if (extra !in 0..left - 4) return false
                stream.skipFully(extra)
                left -= 4 + extra
            }
            val head = ByteArray(if (version == 2) 6 else 10)
            val idSize = if (version == 2) 3 else 4
            repeat(4096) {
                if (left < head.size) return true
                stream.readFully(head)
                if (head[0].toInt() == 0) return true
                left -= head.size
                val id = head.decodeToString(0, idSize)
                if (!id.all { it in 'A'..'Z' || it in '0'..'9' }) return false
                val size = when (version) {
                    2 -> bigEndian(head, 3, 3)
                    3 -> bigEndian(head, 4, 4)
                    else -> synchsafe(head, 4)
                }
                if (size !in 1..left) return false
                left -= size
                val format = if (version == 2) 0 else head[9].toInt() and 0xff
                val unsupported = if (version == 4) 0x0c else 0xc0 // Compression or encryption.
                if (id !in ids || size > maxFrame || format and unsupported != 0) {
                    stream.skipFully(size)
                    return@repeat
                }
                val raw = stream.bytes(size)
                val body = if (frameUnsync || (version == 4 && format and 2 != 0)) unstuff(raw) else raw
                val group = if (version == 4) 0x40 else 0x20
                var prefix = if (format and group != 0) 1 else 0
                if (version == 4 && format and 1 != 0) prefix += 4 // Data length indicator.
                if (prefix < body.size && accept(id, if (prefix == 0) body else body.copyOfRange(prefix, body.size))) {
                    return true
                }
            }
            return true
        }

        if (unsync && version < 4) {
            // Earlier versions escape the entire tag. Some writers instead report
            // stored frame lengths. Retry at those boundaries if the first walk fails.
            val stored = DataInputStream(input).bytes(size)
            val clean = unstuff(stored)
            if (!walk(DataInputStream(clean.inputStream()), clean.size, false) && clean.size != size) {
                walk(DataInputStream(stored.inputStream()), size, true)
            }
        } else {
            walk(DataInputStream(input), size, unsync)
        }
    }

    private fun synchsafe(bytes: ByteArray, at: Int): Int {
        var size = 0
        for (i in at until at + 4) {
            val b = bytes[i].toInt()
            if (b < 0) return -1
            size = (size shl 7) or b
        }
        return size
    }

    private fun bigEndian(bytes: ByteArray, at: Int, width: Int): Int {
        var value = 0
        for (i in at until at + width) value = (value shl 8) or (bytes[i].toInt() and 0xff)
        return value
    }

    private fun unstuff(bytes: ByteArray): ByteArray {
        if (bytes.none { it == (-1).toByte() }) return bytes
        val out = ByteArray(bytes.size)
        var read = 0
        var written = 0
        while (read < bytes.size) {
            val b = bytes[read++]
            out[written++] = b
            if (b.toInt() == -1 && read < bytes.size && bytes[read].toInt() == 0) read++
        }
        return out.copyOf(written)
    }
}

internal fun DataInputStream.bytes(size: Int): ByteArray = ByteArray(size).also { readFully(it) }

internal fun DataInputStream.skipFully(size: Int) {
    var left = size
    while (left > 0) {
        val skipped = skipBytes(left)
        if (skipped > 0) left -= skipped else {
            readByte() // A document provider may not support skip even before EOF.
            left--
        }
    }
}
