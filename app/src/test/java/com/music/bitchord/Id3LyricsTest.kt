package com.music.bitchord

import com.music.bitchord.data.lyrics.EmbeddedLyrics
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Id3LyricsTest {
    private fun number(value: Int) = ByteBuffer.allocate(4).putInt(value).array()
    private fun safe(n: Int) = ByteArray(4) { ((n ushr ((3 - it) * 7)) and 127).toByte() }
    private fun tag(v: Int, body: ByteArray, flags: Int = 0) =
        "ID3".toByteArray() + byteArrayOf(v.toByte(), 0, flags.toByte()) + safe(body.size) + body

    private fun frame(v: Int, id: String, body: ByteArray, flags: Int = 0): ByteArray {
        val size = when (v) {
            2 -> number(body.size).copyOfRange(1, 4)
            3 -> number(body.size)
            else -> safe(body.size)
        }
        return id.toByteArray() + size + (if (v == 2) byteArrayOf() else byteArrayOf(0, flags.toByte())) + body
    }

    private fun read(file: ByteArray) = EmbeddedLyrics.readLines(null) { file.inputStream() }?.filterNot { it.isGap }

    @Test
    fun allTagVersionsSupportLrcInTextFrames() {
        for (v in 2..4) {
            val lyrics = frame(v, if (v == 2) "ULT" else "USLT", "\u0000engnote\u0000[00:01]test".toByteArray())
            assertEquals("test", read(tag(v, lyrics))?.single()?.text)
            val custom = frame(v, if (v == 2) "TXX" else "TXXX", "\u0003Lyrics\u0000[00:02.4]字".toByteArray())
            assertEquals(2400L, read(tag(v, custom))?.single()?.timeMs)
        }
    }

    @Test
    fun utf16DescriptionAndBomSetTheByteOrderForTheFollowingText() {
        val fields = "\u0001eng".toByteArray() + "\uFEFFAĀ\u0000[00:02.123]字\u0000".toByteArray(Charsets.UTF_16LE)
        val lyrics = read(tag(3, frame(3, "USLT", fields)))!!.single()
        assertEquals("字", lyrics.text)
        assertEquals(2123L, lyrics.timeMs)
    }

    @Test
    fun binaryTimingWinsAndPreservesWordBoundariesAndMilliseconds() {
        fun cue(text: String, ms: Int) = text.toByteArray() + byteArrayOf(0) + number(ms)
        val plain = frame(4, "USLT", "\u0003eng\u0000[00:00]other".toByteArray())
        val synced = frame(4, "SYLT", "\u0003eng\u0002\u0001\u0000".toByteArray() +
            cue("first", 1102) + cue(" word", 1578) + cue("\nnext", 2300))
        val lines = read(tag(4, plain + synced))!!
        assertEquals(listOf("first word", "next"), lines.map { it.text })
        assertEquals(listOf(1102L, 1578L), lines.first().words.map { it.startMs })
        assertEquals(2300L, lines.last().timeMs)
    }

    @Test
    fun noLineBreaksKeepSeparateCuesAndUnsupportedClocksAreIgnored() {
        val payload = "\u0000eng\u0002\u0001\u0000a\u0000".toByteArray() + number(500) +
            "b\u0000".toByteArray() + number(2000)
        assertEquals(listOf(500L, 2000L), read(tag(2, frame(2, "SLT", payload)))?.map { it.timeMs })
        payload[4] = 1
        assertNull(read(tag(2, frame(2, "SLT", payload))))
        payload[4] = 2
        assertNull(read(tag(4, frame(4, "SYLT", payload.copyOf(payload.size - 1)))))
    }

    @Test
    fun skipCoverArtAndStopAtTheEndOfTheTag() {
        val cover = frame(3, "APIC", ByteArray(700_000))
        val lyrics = frame(3, "USLT", "\u0000eng\u0000[00:01]a".toByteArray())
        val file = tag(3, cover + lyrics) + ByteArray(2_000_000)
        val stream = file.inputStream()
        assertEquals("a", EmbeddedLyrics.readLines(null) { stream }?.single()?.text)
        assertTrue(stream.available() > 1_980_000)
        assertNull(read(tag(3, cover) + lyrics))
    }

    @Test
    fun malformedFramesOversizedTagsAndUnrelatedTextLeaveFallbackAvailable() {
        val plain = "\u0003eng\u0000plain only".toByteArray()
        assertNull(read(tag(3, frame(3, "USLT", plain))))
        assertNull(read(tag(4, frame(4, "TXXX", "\u0003COMMENT\u0000[00:01]x".toByteArray()))))
        assertNull(read(tag(4, frame(4, "USLT", plain).copyOf(11))))
        assertNull(read(tag(4, byteArrayOf()).also { it[6] = 0x7f }))
        val valid = "\u0003eng\u0000[00:03]third".toByteArray()
        assertNull(read(tag(4, frame(4, "USLT", valid, flags = 4))))
        assertEquals("third", read(tag(4, frame(4, "USLT", plain) + frame(4, "USLT", valid)))?.single()?.text)
    }

    @Test
    fun extendedHeadersAndDataLengthIndicatorsDoNotShiftTheNextFrame() {
        val body = "\u0003eng\u0000[00:01]ok".toByteArray()
        val v23 = number(6) + ByteArray(6) + frame(3, "USLT", body)
        val v24 = safe(6) + byteArrayOf(1, 0) + frame(4, "USLT", safe(body.size) + body, flags = 1)
        assertEquals("ok", read(tag(3, v23, flags = 64))?.single()?.text)
        assertEquals("ok", read(tag(4, v24, flags = 64))?.single()?.text)
    }
}
