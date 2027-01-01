package com.music.bitchord.data.metadata

import java.nio.ByteBuffer

/**
 * Walk iTunes items by their enclosing box sizes. Reads are in file order so
 * both range-backed artwork and a forward-only local lyrics stream can use it.
 */
internal class Mp4Metadata(private val size: Long, private val read: (Long, Int) -> ByteArray) {
    private class Box(val type: String, val start: Long, val end: Long) {
        val length get() = end - start
    }

    private var headersLeft = 2048

    private fun children(parent: Box, prefix: Int = 0): Sequence<Box> = sequence {
        if (parent.length < prefix) return@sequence
        var at = parent.start + prefix
        while (parent.end - at >= 8 && headersLeft > 0) {
            headersLeft--
            val raw = read(at, 8)
            if (raw.size != 8) return@sequence
            val type = String(raw, 4, 4, Charsets.ISO_8859_1)
            val remaining = parent.end - at
            var header = 8
            val length = when (val declared = ByteBuffer.wrap(raw).int.toLong() and 0xffffffffL) {
                0L -> remaining
                1L -> {
                    if (remaining < 16) return@sequence
                    val extended = read(at + 8, 8)
                    if (extended.size != 8) return@sequence
                    header = 16
                    ByteBuffer.wrap(extended).long
                }
                else -> declared
            }
            if (length < header || length > remaining) return@sequence
            yield(Box(type, at + header, at + length))
            at += length
        }
    }

    private fun items(): Sequence<Box> = sequence {
        val movie = children(Box("", 0, size)).firstOrNull { it.type == "moov" } ?: return@sequence
        // Taggers can append a second udta alongside the original metadata.
        for (box in children(movie)) {
            val metadata = when (box.type) {
                "udta" -> children(box).filter { it.type == "meta" }
                "meta" -> sequenceOf(box)
                else -> continue
            }
            for (meta in metadata) {
                for (list in children(meta, prefix = 4)) {
                    if (list.type == "ilst") yieldAll(children(list))
                }
            }
        }
    }

    /** A freeform item supplies its name inside the item, before the data. */
    fun visit(
        maxValue: Int,
        accepts: (String) -> Boolean,
        consume: (name: String, kind: Int, bytes: ByteArray) -> Boolean,
    ) {
        for (item in items()) {
            if (!accepts(item.type)) continue
            var key = item.type.takeUnless { it == "----" }
            for (field in children(item)) {
                if (field.type == "name" && item.type == "----" && field.length in 5L..132L) {
                    val length = field.length.toInt() - 4
                    val bytes = read(field.start + 4, length)
                    if (bytes.size != length) return
                    key = bytes.decodeToString().takeIf(accepts)
                }
                val name = key ?: continue
                if (field.type != "data" || field.length - 8 !in 1L..maxValue.toLong()) continue
                val type = read(field.start, 4)
                if (type.size != 4) return
                val length = field.length.toInt() - 8
                val bytes = read(field.start + 8, length)
                if (bytes.size != length || consume(name, ByteBuffer.wrap(type).int, bytes)) return
            }
        }
    }
}
