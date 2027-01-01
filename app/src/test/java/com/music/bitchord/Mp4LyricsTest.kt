package com.music.bitchord

import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.lyrics.WORD_LYRICS_FIELD
import java.io.ByteArrayInputStream
import java.io.FilterInputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Mp4LyricsTest {
    @get:Rule val folder = TemporaryFolder()

    private fun number(n: Int) = ByteBuffer.allocate(4).putInt(n).array()
    private fun box(name: String, body: ByteArray) =
        number(8 + body.size) + name.toByteArray(Charsets.ISO_8859_1) + body

    private val header = box("ftyp", "isom".toByteArray())
    private fun metadata(items: ByteArray) = box("udta", box("meta", number(0) + box("ilst", items)))
    private fun data(text: String, kind: Int = 1) = box("data", number(kind) + number(0) + text.toByteArray())
    private fun item(text: String) = box("©lyr", data(text))
    private fun freeform(key: String, value: String) =
        box("----", box("name", number(0) + key.toByteArray()) + data(value))

    @Test
    fun skipsLargeMediaAndCoverBeforeTrailingLyrics() {
        val media = 10 shl 20
        val start = header + number(1) + "mdat".toByteArray() + ByteBuffer.allocate(8).putLong(media + 16L).array()
        val end = box("moov", metadata(box("covr", ByteArray(128 * 1024)) + item("[00:02]tail")))
        val track = ByteArray(start.size + media + end.size)
        start.copyInto(track)
        end.copyInto(track, start.size + media)
        val input = object : ByteArrayInputStream(track) {
            var fetched = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int =
                super.read(b, off, len).also { if (it > 0) fetched += it }
        }
        assertEquals("tail", EmbeddedLyrics.readLines(null) { input }?.single()?.text)
        assertTrue("read " + input.fetched, input.fetched <= 3 * 8192)
    }

    @Test
    fun aRegularFileCanSeekPastAudioButAnUnknownLengthStreamStaysBounded() {
        val file = folder.newFile("example.m4a")
        val length = 9 shl 20
        RandomAccessFile(file, "rw").use {
            it.write(header + number(length) + "mdat".toByteArray())
            it.seek(header.size + length.toLong())
            it.write(box("moov", metadata(item("[00:03]end"))))
        }
        assertEquals("end", EmbeddedLyrics.readLines(null) { file.inputStream() }?.single()?.text)
        val stream = object : FilterInputStream(file.inputStream()) {
            var skipped = 0L
            override fun skip(n: Long): Long = super.skip(n).also { skipped += it }
        }
        assertNull(EmbeddedLyrics.readLines(null) { stream })
        assertEquals(0L, stream.skipped)
    }

    @Test
    fun ignoresLookalikesAndNeverBorrowsTheNextItemsValue() {
        val orphan = box("©lyr", ByteArray(0))
        val title = box("©nam", data("[00:02]title"))
        val orphanName = box("----", box("name", number(0) + WORD_LYRICS_FIELD.toByteArray()))
        for (items in listOf(orphan + title, orphanName + title, box("covr", item("[00:01]inside")))) {
            assertNull(EmbeddedLyrics.fromBytes(header + box("moov", metadata(items))))
        }
    }

    @Test
    fun laterUserDataCanSupplyTimingAndUntimedFieldsDoNotMaskIt() {
        val first = metadata(item("[00:01]plain") + freeform(WORD_LYRICS_FIELD, "untimed"))
        val second = metadata(freeform("unrelated", "[00:02]other") + freeform(WORD_LYRICS_FIELD, "[00:01]words"))
        assertEquals("[00:01]plain", EmbeddedLyrics.fromBytes(header + box("moov", first)))
        assertEquals("[00:01]words", EmbeddedLyrics.fromBytes(header + box("moov", first + second)))
    }

    @Test
    fun rejectsOutOfBoundsDataLengthsAndNonTextPayloads() {
        val valid = data("[00:01]value")
        for (size in listOf(7, -1, Int.MAX_VALUE, valid.size + 1)) {
            val wrong = number(size) + valid.copyOfRange(4, valid.size)
            assertNull(EmbeddedLyrics.fromBytes(header + box("moov", metadata(box("©lyr", wrong) + number(0)))))
        }
        val cover = box("©lyr", data("[00:01]image", 14))
        assertNull(EmbeddedLyrics.fromBytes(header + box("moov", metadata(cover))))
    }
}
