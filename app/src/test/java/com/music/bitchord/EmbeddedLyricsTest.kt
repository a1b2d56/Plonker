package com.music.bitchord

import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.lyrics.LrcLib
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricWord
import com.music.bitchord.data.lyrics.toEnhancedLrc
import com.music.bitchord.data.lyrics.toLrc
import com.music.bitchord.download.FlacTagger
import com.music.bitchord.download.Mp4Tagger
import com.music.bitchord.download.WebmTagger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

/**
 * The reader and the three taggers have to agree, and nothing else checks that
 * they do: a download writes the file on a device and the player reads it back
 * on another run, so a disagreement between the two shows up as a downloaded
 * song that silently has no lyrics — which is exactly the bug this pair was
 * written for.
 *
 * Each test writes with the real tagger and reads with the real reader, so a
 * change to either side that breaks the pairing fails here rather than on a
 * phone. Placeholder text throughout; no real lyric appears in this file.
 */
class EmbeddedLyricsTest {

    private val lrc = "[00:01.00]first line\n[00:05.00]second line"

    @Test
    fun matchingLrcTakesPriorityWithoutOpeningAudioOrBorrowingAnotherTracksFile() {
        val dir = packageDir("lyrics.lrc" to "[00:01]package", "01.Title.lrc" to "\uFEFF$lrc")
        val audio = File(dir, "01.Title.flac")
        val lines = EmbeddedLyrics.readLines(audio.path) { error("audio should stay closed") }
        assertEquals(listOf("first line", "second line"), lines?.map { it.text })
        assertNull(EmbeddedLyrics.sidecar(File(dir, "02.Title.flac").path))
        assertNull(EmbeddedLyrics.sidecar(File(dir, "01.Title.txt").path))
        assertNull(EmbeddedLyrics.sidecar("01.Title.flac"))
    }

    @Test
    fun readsUppercaseUtf16SidecarsAndRejectsOversizedOnes() {
        val dir = packageDir()
        val audio = File(dir, "Track.MP3")
        val file = File(dir, "Track.LRC")
        file.writeBytes(lrc.toByteArray(Charsets.UTF_16))
        assertEquals(lrc, EmbeddedLyrics.sidecar(audio.path))
        file.writeBytes(ByteArray(512 * 1024 + 1) { 'x'.code.toByte() })
        assertNull(EmbeddedLyrics.sidecar(audio.path))
    }

    @Test
    fun unavailableOrMalformedCompanionFallsBackToEmbeddedLyrics() {
        val tagged = FlacTagger.tag(
            bytes = minimalFlac(), title = "T", artist = "A", album = null,
            lyrics = lrc, cover = null, coverMime = "image/jpeg",
        )
        val audio = File(packageDir("song.lrc" to "[ar:metadata only]"), "song.flac")
        val expected = listOf("first line", "second line")
        val malformed = EmbeddedLyrics.readLines(audio.path) { tagged.inputStream() }
        assertEquals(expected, malformed?.map { it.text })
        val unavailable = EmbeddedLyrics.readLines(audio.path, { throw SecurityException() }) { tagged.inputStream() }
        assertEquals(expected, unavailable?.map { it.text })
    }

    @Test
    fun readsMatchingTimedCaptionsAndKaraokeFilesWithoutOpeningTheSong() {
        val cases = mapOf(
            "TTML" to """<tt><body><p begin="1.005s" dur=".5s">first</p></body></tt>""",
            "SRT" to "1\n00:00:01,005 --> 00:00:01,505\nfirst",
            "vtt" to "WEBVTT\n\n00:01.005 --> 00:01.505\nfirst",
            "yrc" to "[1005,500](1005,500,0)first",
            "qrc" to """<LyricInfo LyricContent="[1005,500]first(1005,500)"/>""",
        )
        for ((extension, content) in cases) {
            val dir = packageDir("01.Test.$extension" to content)
            val file = File(dir, "01.Test.FLAC")
            var audioOpened = false
            val line = EmbeddedLyrics.readLines(file.path) {
                audioOpened = true
                null
            }?.single()
            assertEquals(extension, "first", line?.text)
            assertEquals(extension, 1005L, line?.timeMs)
            assertEquals(extension, 1505L, line?.endMs)
            assertEquals(extension, false, audioOpened)
        }
    }

    @Test
    fun firstUsableFileWinsWithoutBorrowingAnUnrelatedCaption() {
        val dir = packageDir(
            "song.lrc" to "[ar:metadata]",
            "song.ttml" to "<tt><body><p>no timing</p></body></tt>",
            "song.vtt" to "WEBVTT\n\n00:01.000 --> 00:02.000\ncaption",
            "song.srt" to "1\n00:00:01,000 --> 00:00:02,000\nsubtitle",
            "lyrics.lrc" to "[00:01]package",
        )
        val audio = File(dir, "song.mp3")
        assertEquals("caption", EmbeddedLyrics.readLines(audio.path) { null }?.single()?.text)
        File(dir, "song.lrc").writeText("[00:01]preferred")
        assertEquals("preferred", EmbeddedLyrics.readLines(audio.path) { null }?.single()?.text)
        assertNull(EmbeddedLyrics.readLines(File(dir, "song-extra.mp3").path) { null })
        assertEquals("package", EmbeddedLyrics.readLines(File(dir, "song.m3u8").path) { null }?.single()?.text)
    }

    @Test
    fun oversizedInvalidAndInaccessibleFilesLeaveLaterFormatsAvailable() {
        val audio = File(packageDir(), "item.flac")
        val checked = mutableListOf<String>()
        val result = EmbeddedLyrics.readLines(audio.path, { file ->
            checked += file.name
            when (file.name) {
                "item.lrc" -> byteArrayOf(0xff.toByte()).inputStream()
                "item.LRC" -> throw SecurityException()
                "item.ttml" -> ByteArray(512 * 1024 + 1).inputStream()
                "item.yrc" -> "[2000,500](2000,500,0)next".toByteArray(Charsets.UTF_16).inputStream()
                else -> null
            }
        }) { null }
        assertEquals("next", result?.single()?.text)
        assertEquals("item.yrc", checked.last())
    }

    @Test
    fun unsupportedAudioStopsAfterTheFirstBuffer() {
        val bytes = ByteArray(1024 * 1024)
        val stream = bytes.inputStream()
        assertNull(EmbeddedLyrics.readLines(null) { stream })
        assertTrue(bytes.size - stream.available() in 1..8192)
    }

    @Test
    fun `an m4a written by the tagger reads back`() {
        val tagged = Mp4Tagger.tag(
            bytes = minimalMp4(),
            title = "t",
            artist = "a",
            album = null,
            lyrics = lrc,
            cover = null,
            coverIsPng = false,
        )
        assertEquals(lrc, EmbeddedLyrics.fromBytes(tagged))
    }

    @Test
    fun `a flac written by the tagger reads back`() {
        val tagged = FlacTagger.tag(
            bytes = minimalFlac(),
            title = "t",
            artist = "a",
            album = null,
            lyrics = lrc,
            cover = null,
            coverMime = "image/jpeg",
        )
        assertEquals(lrc, EmbeddedLyrics.fromBytes(tagged))
    }

    @Test
    fun `a webm written by the tagger reads back`() {
        val tagged = WebmTagger.tag(
            bytes = minimalWebm(),
            title = "t",
            artist = "a",
            album = null,
            lyrics = lrc,
            cover = null,
            coverMime = "image/jpeg",
        )
        assertEquals(lrc, EmbeddedLyrics.fromBytes(tagged))
    }

    /**
     * A cover is a `data` box too, and it sits in the same `ilst` as the lyrics.
     * Reading the first one that turns up rather than the lyrics' own would
     * hand a JPEG back as a string.
     */
    @Test
    fun `a cover alongside the lyrics is not mistaken for them`() {
        val tagged = Mp4Tagger.tag(
            bytes = minimalMp4(),
            title = "t",
            artist = "a",
            album = null,
            lyrics = lrc,
            cover = ByteArray(64) { 0x7F },
            coverIsPng = false,
        )
        assertEquals(lrc, EmbeddedLyrics.fromBytes(tagged))
    }

    /**
     * The whole point of the second field: a word-synced download has to come
     * back word-synced, or a downloaded song silently drops to whole-line
     * highlighting while a streamed one keeps its syllables.
     */
    @Test
    fun `word timings survive the write and the read, in all three containers`() {
        val words = listOf(
            LyricLine(
                timeMs = 1_000L,
                text = "two words",
                words = listOf(
                    LyricWord(startMs = 1_000L, endMs = 1_400L, text = "two"),
                    LyricWord(startMs = 1_400L, endMs = 2_000L, text = "words"),
                ),
            ),
        )
        val plain = words.toLrc()
        val enhanced = words.toEnhancedLrc()

        val written = listOf(
            Mp4Tagger.tag(minimalMp4(), "t", "a", null, plain, null, false, enhanced),
            FlacTagger.tag(minimalFlac(), "t", "a", null, plain, null, "image/jpeg", enhanced),
            WebmTagger.tag(minimalWebm(), "t", "a", null, plain, null, "image/jpeg", enhanced),
        )
        for (bytes in written) {
            // The word-timed field wins over the plain one sitting beside it.
            val read = LrcLib.parseLrc(requireNotNull(EmbeddedLyrics.fromBytes(bytes)))
            assertEquals(1, read.size)
            assertEquals("two words", read[0].text)
            assertEquals(listOf("two", "words"), read[0].words.map { it.text })
            assertEquals(listOf(1_000L, 1_400L), read[0].words.map { it.startMs })
            assertEquals(2_000L, read[0].endMs)
        }
    }

    /**
     * The standard field must stay plain whatever else is written beside it —
     * a reader without A2 shows `<00:01.00>` rather than skipping it, which is
     * the reason there are two fields at all.
     */
    @Test
    fun `the portable field never carries word stamps`() {
        val words = listOf(
            LyricLine(
                timeMs = 1_000L,
                text = "two words",
                words = listOf(
                    LyricWord(1_000L, 1_400L, "two"),
                    LyricWord(1_400L, 2_000L, "words"),
                ),
            ),
        )
        assertEquals("[00:01.00]two words", words.toLrc())
    }

    @Test
    fun `a file with no lyrics at all reads back as nothing`() {
        val tagged = Mp4Tagger.tag(
            bytes = minimalMp4(),
            title = "t",
            artist = "a",
            album = null,
            lyrics = null,
            cover = null,
            coverIsPng = false,
        )
        assertNull(EmbeddedLyrics.fromBytes(tagged))
    }

    @Test
    fun `something that is none of the three containers is not guessed at`() {
        assertNull(EmbeddedLyrics.fromBytes(ByteArray(512) { it.toByte() }))
    }

    // ---- Offline packages ---------------------------------------------------

    /**
     * The one download with no container to read: an HLS or DASH package is a
     * playlist over a directory of segments, so its lyrics are written beside
     * it. They were written and never read for as long as offline packages have
     * existed — a downloaded Tidal track showed no lyrics offline and went to
     * the network for them online, which looks like a lyrics bug rather than a
     * download one and so stayed hidden.
     */
    @Test
    fun `a package's lyrics come from the sidecar beside its playlist`() {
        val root = packageDir("lyrics.lrc" to lrc)
        assertEquals(lrc, EmbeddedLyrics.sidecar(File(root, "playlist.m3u8").path))
    }

    /** The A2 form is what the writers save, and it has to survive the trip whole. */
    @Test
    fun `word timings survive a sidecar too`() {
        val words = listOf(
            LyricLine(
                timeMs = 1_000L,
                text = "two words",
                words = listOf(
                    LyricWord(1_000L, 1_400L, "two"),
                    LyricWord(1_400L, 2_000L, "words"),
                ),
            ),
        )
        val root = packageDir("lyrics.lrc" to words.toEnhancedLrc())
        val read = LrcLib.parseLrc(requireNotNull(EmbeddedLyrics.sidecar(File(root, "playlist.m3u8").path)))
        assertEquals(listOf("two", "words"), read.single().words.map { it.text })
        assertEquals(listOf(1_000L, 1_400L), read.single().words.map { it.startMs })
    }

    @Test
    fun `a package with no lyrics, and an ordinary file, are left to the container reader`() {
        // Saved without lyrics — the empty file the writer leaves behind must
        // not read as "there are lyrics, they are blank".
        assertNull(EmbeddedLyrics.sidecar(File(packageDir("lyrics.lrc" to "  \n"), "playlist.m3u8").path))
        assertNull(EmbeddedLyrics.sidecar(File(packageDir(), "playlist.m3u8").path))
        // A package's generic lyrics.lrc must never be used for an ordinary song.
        assertNull(EmbeddedLyrics.sidecar(File(packageDir("lyrics.lrc" to lrc), "song.flac").path))
        assertNull(EmbeddedLyrics.sidecar(null))
    }

    /** A package directory holding a playlist plus whatever [files] the case needs. */
    private fun packageDir(vararg files: Pair<String, String>): File {
        val root = createTempDirectory("offline").toFile().also(File::deleteOnExit)
        File(root, "playlist.m3u8").writeText("#EXTM3U\n#EXT-X-ENDLIST\n")
        files.forEach { (name, text) -> File(root, name).writeText(text) }
        return root
    }

    // ---- Minimal containers, just enough shape for each tagger to accept ----

    /** `ftyp` then an empty `moov`, which is all [Mp4Tagger] looks for. */
    private fun minimalMp4(): ByteArray = box("ftyp", "isom".toByteArray()) + box("moov", ByteArray(0))

    private fun box(type: String, payload: ByteArray): ByteArray {
        val size = 8 + payload.size
        return byteArrayOf(
            (size ushr 24).toByte(), (size ushr 16).toByte(),
            (size ushr 8).toByte(), size.toByte(),
        ) + type.toByteArray(Charsets.ISO_8859_1) + payload
    }

    /** `fLaC`, a last-block STREAMINFO, then a byte standing in for the frames. */
    private fun minimalFlac(): ByteArray {
        val streamInfo = ByteArray(34)
        return "fLaC".toByteArray() +
            byteArrayOf(0x80.toByte(), 0, 0, streamInfo.size.toByte()) + streamInfo +
            byteArrayOf(0xFF.toByte())
    }

    /** An EBML header and a Segment whose declared size covers the rest of the file. */
    private fun minimalWebm(): ByteArray {
        val header = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()) +
            byteArrayOf(0x84.toByte()) + ByteArray(4)
        val body = ByteArray(8)
        val segment = byteArrayOf(0x18, 0x53, 0x80.toByte(), 0x67) +
            // An 8-byte length so there is room to grow it when tags are appended.
            byteArrayOf(0x01, 0, 0, 0, 0, 0, 0, body.size.toByte()) + body
        return header + segment
    }
}
