package com.music.bitchord

import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.lyrics.WORD_LYRICS_FIELD
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VorbisLyricsTest {
    private fun le(n: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array()
    private fun comments(vararg fields: String): ByteArray {
        var bytes = le(0) + le(fields.size)
        for (field in fields) {
            val raw = field.toByteArray()
            bytes += le(raw.size) + raw
        }
        return bytes
    }

    private fun page(body: ByteArray, vararg lengths: Int, continued: Boolean = false, serial: Int = 1): ByteArray {
        val head = ByteArray(27)
        "OggS".toByteArray().copyInto(head)
        if (continued) head[5] = 1
        head[14] = serial.toByte()
        head[26] = lengths.size.toByte()
        return head + ByteArray(lengths.size) { lengths[it].toByte() } + body
    }

    private fun block(type: Int, data: ByteArray) =
        ByteBuffer.allocate(4).putInt((type shl 24) or data.size).array() + data

    private val magic = "fLaC".toByteArray()

    @Test
    fun vorbisAndOpusCanPutMultiplePacketsOnOnePage() {
        for (opus in listOf(true, false)) {
            val ident = (if (opus) "OpusHead" else "\u0001vorbis").toByteArray()
            val tags = (if (opus) "OpusTags" else "\u0003vorbis").toByteArray() +
                comments("lyrics=untimed", "unsyncedlyrics=[00:01.003]local")
            val data = page(ident + tags, ident.size, tags.size)
            val line = EmbeddedLyrics.readLines(null) { data.inputStream() }!!.single()
            assertEquals("local", line.text)
            assertEquals(1003L, line.timeMs)
        }
    }

    @Test
    fun opusTagsSpanPagesButCannotJumpToAnotherStream() {
        val tags = "OpusTags".toByteArray() + comments("INFO=" + "a".repeat(270), "LYRICS=[00:02]tag")
        val first = page(tags.copyOf(255), 255)
        val rest = tags.copyOfRange(255, tags.size)
        assertEquals("[00:02]tag", EmbeddedLyrics.fromBytes(first + page(rest, rest.size, continued = true)))
        assertNull(EmbeddedLyrics.fromBytes(first + page(rest, rest.size)))
        assertNull(EmbeddedLyrics.fromBytes(first + page(rest, rest.size, continued = true, serial = 2)))
        assertNull(EmbeddedLyrics.fromBytes(first))
    }

    @Test
    fun flacSkipsCoverAndLargeUnrelatedFieldsAndStopsAtComments() {
        val cover = block(6, ByteArray(1_000_000))
        val fields = comments("METADATA_BLOCK_PICTURE=" + "x".repeat(650_000), "SYNCEDLYRICS=[00:01]first")
        val music = ByteArray(1_000_000)
        val input = object : ByteArrayInputStream(magic + cover + block(132, fields) + music) {
            var fetched = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int =
                super.read(b, off, len).also { if (it > 0) fetched += it }
        }
        assertEquals("first", EmbeddedLyrics.readLines(null) { input }?.single()?.text)
        assertTrue("read " + input.fetched, input.fetched <= 3 * 8192)
        assertTrue(input.available() >= music.size - 8192)
    }

    @Test
    fun invalidPreferredFieldDoesNotDiscardUsableSyncedText() {
        val valid = "[00:01]ok"
        val fields = comments("LYRICS=$valid", "$WORD_LYRICS_FIELD=unusable")
        assertEquals(valid, EmbeddedLyrics.fromBytes(magic + block(132, fields)))
        val enhanced = "[00:01]<00:01.01>one <00:01.5>two"
        val both = comments("LYRICS=$valid", "$WORD_LYRICS_FIELD=$enhanced")
        assertEquals(enhanced, EmbeddedLyrics.fromBytes(magic + block(132, both)))
    }

    @Test
    fun corruptLengthsAndTruncatedTagsDoNotReadIntoAudio() {
        val outside = comments("lyrics=[00:01]outside")
        for (bad in listOf(le(-1), le(Int.MAX_VALUE), le(0) + le(-1), le(0) + le(1) + le(Int.MAX_VALUE))) {
            assertNull(EmbeddedLyrics.fromBytes(magic + block(132, bad) + outside))
        }
        assertNull(EmbeddedLyrics.fromBytes(magic + block(132, outside).dropLast(1).toByteArray()))
        assertNull(EmbeddedLyrics.fromBytes(magic + block(128, ByteArray(34)) + block(132, outside)))
    }
}
