package com.music.bitchord.data.lyrics

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.metadata.Mp4Metadata
import com.music.bitchord.data.metadata.VorbisComments
import com.music.bitchord.data.metadata.bytes
import com.music.bitchord.data.metadata.skipFully
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.PushbackInputStream

/**
 * Prefer a matching timed lyrics file, then the word-timed or standard tag in the
 * audio file. HLS and DASH packages keep their own lyrics.lrc beside the
 * playlist. Missing or unreadable lyrics leave online fallback to the caller.
 */
object EmbeddedLyrics {

    private const val TAG = "BitChord"

    /** Bound metadata independently of the file's declared size. */
    private const val MAX_TAG_BYTES = 8 * 1024 * 1024

    internal const val MAX_LRC_BYTES = 512 * 1024
    private val utf16LeBom = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
    private val utf16BeBom = byteArrayOf(0xFE.toByte(), 0xFF.toByte())

    suspend fun forUri(context: Context, uriString: String, localPath: String? = null): List<LyricLine>? =
        withContext(Dispatchers.IO) {
            val uri = Uri.parse(uriString)
            val path = when (uri.scheme) {
                "file" -> uri.path
                "content" -> localPath.takeIf { uri.authority == MediaStore.AUTHORITY }
                else -> return@withContext null
            }
            val documents by lazy(LazyThreadSafetyMode.NONE) {
                attempt { musicFolderFiles(context, path) }.orEmpty()
            }
            readLines(
                path,
                openSidecar = { file ->
                    ensureActive()
                    openFile(file) ?: documents[file.name]?.let { context.contentResolver.openInputStream(it) }
                },
                openAudio = {
                    ensureActive()
                    open(context, uri)
                },
            )
        }

    internal fun readLines(
        path: String?,
        openSidecar: (File) -> InputStream? = ::openFile,
        openAudio: () -> InputStream?,
    ): List<LyricLine>? {
        val local = readSidecar(path, openSidecar)?.lines
        val lines = local ?: attempt { openAudio()?.use { readTags(it).lines } }
        return lines?.withBackgroundVocals()
    }

    private fun readTags(source: InputStream): TimedLyricsFields {
        val stream = source.buffered()
        val choices = TimedLyricsFields()
        // An active BufferedInputStream mark forces a refill on the first large
        // skip. Replay only the signature so skipping artwork can seek directly.
        val head = stream.readAtMost(16)
        val input = DataInputStream(PushbackInputStream(stream, 16).apply { unread(head) })
        when {
            head.startsWith(ID3_MAGIC) -> Id3Lyrics.read(input, MAX_TAG_BYTES, choices)
            head.startsWith(FLAC_MAGIC) -> {
                input.skipFully(FLAC_MAGIC.size)
                flacComments(input)?.readLyrics(choices)
            }
            head.startsWith(OGG_MAGIC) -> VorbisComments.ogg(input::bytes)?.readLyrics(choices)
            head.startsWith(MATROSKA_MAGIC) -> choices.offer("LYRICS", matroska(input.readAtMost(MAX_TAG_BYTES)))
            head.isMp4() -> mp4(input, source, choices)
        }
        return choices
    }

    private inline fun <T> attempt(block: () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.d(TAG, "Local lyrics unavailable (${e.javaClass.simpleName})")
        null
    }

    private fun openFile(file: File): InputStream? = attempt {
        if (!file.isFile || file.canonicalFile.parentFile != file.parentFile?.canonicalFile) null
        else file.inputStream()
    }

    /** Ask the selected folder once instead of opening every possible missing filename. */
    private fun musicFolderFiles(context: Context, path: String?): Map<String, Uri> {
        val folder = AppSettings.localMusicFolderUri.value.takeIf { it.isNotBlank() } ?: return emptyMap()
        val tree = Uri.parse(folder)
        if (tree.authority != "com.android.externalstorage.documents") return emptyMap()
        val root = DocumentsContract.getTreeDocumentId(tree)
        val files = sidecarFiles(path).mapNotNull { file ->
            LocalMediaRepository.childDocumentId(root, file.path)?.let { it to file.name }
        }.toMap()
        val first = files.keys.firstOrNull() ?: return emptyMap()
        fun document(id: String) = DocumentsContract.buildDocumentUriUsingTree(tree, id)
        val parent = first.substringBeforeLast('/', root)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
        val column = DocumentsContract.Document.COLUMN_DOCUMENT_ID
        val found = attempt {
            context.contentResolver.query(children, arrayOf(column), null, null, null)?.use { cursor ->
                buildMap<String, Uri> {
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0) ?: continue
                        val name = files[id] ?: continue
                        put(name, document(id))
                    }
                }
            }
        }
        // Some providers grant direct access to a known file but cannot enumerate the folder.
        return found ?: files.entries.associate { (id, name) -> name to document(id) }
    }

    private fun sidecarFiles(path: String?): List<File> {
        val audio = path?.let(::File)?.takeIf { it.isAbsolute } ?: return emptyList()
        val parent = audio.parentFile ?: return emptyList()
        if (audio.extension.equals("m3u8", ignoreCase = true)) return listOf(File(parent, "lyrics.lrc"))
        val stem = LocalMediaRepository.audioStem(audio.name) ?: return emptyList()
        return buildList {
            for (extension in listOf("lrc", "ttml", "yrc", "qrc", "vtt", "srt")) {
                add(File(parent, "$stem.$extension"))
                add(File(parent, "$stem.${extension.uppercase()}"))
            }
        }
    }

    private class Sidecar(val text: String, val lines: List<LyricLine>)

    internal fun sidecar(path: String?, openLrc: (File) -> InputStream? = ::openFile): String? =
        readSidecar(path, openLrc)?.text

    private fun readSidecar(path: String?, open: (File) -> InputStream?): Sidecar? =
        sidecarFiles(path).firstNotNullOfOrNull { file ->
            attempt {
                val bytes = open(file)?.use { it.readAtMost(MAX_LRC_BYTES + 1) } ?: return@attempt null
                if (bytes.size > MAX_LRC_BYTES) return@attempt null
                val text = if (bytes.startsWith(utf16LeBom) || bytes.startsWith(utf16BeBom)) {
                    bytes.toString(Charsets.UTF_16)
                } else bytes.decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
                if (text.isBlank()) return@attempt null
                val lines = when (file.extension.lowercase()) {
                    "ttml" -> TtmlLyrics.parse(text)
                    "yrc", "qrc" -> KaraokeLrc.parse(text)
                    "srt", "vtt" -> SubtitleLyrics.parse(text)
                    else -> LrcLib.parseLrc(text)
                }
                if (lines.any { !it.isGap }) Sidecar(text, lines) else null
            }
        }

    /**
     * The raw LRC text in [head].
     *
     * Split from [readLines] so the parsing can be tested against bytes a tagger
     * just produced, without a device or a `Context` in the way — the round
     * trip is the only thing that proves a reader and a writer agree.
     */
    internal fun fromBytes(head: ByteArray): String? = attempt { readTags(head.inputStream()).text }

    private fun open(context: Context, uri: Uri): InputStream? =
        if (uri.scheme == "file") {
            uri.path?.let { File(it).takeIf(File::exists)?.inputStream() }
        } else {
            context.contentResolver.openInputStream(uri)
        }

    private fun mp4(input: DataInputStream, source: InputStream, choices: TimedLyricsFields) {
        // A regular file can seek past a large mdat. For a provider of unknown
        // length, retain the old scan limit so a pipe cannot drain the whole song.
        val size = when (source) {
            is FileInputStream -> runCatching { source.channel.size() }.getOrNull()
            is ByteArrayInputStream -> input.available().toLong()
            else -> null
        }?.takeIf { it > 0 } ?: MAX_TAG_BYTES.toLong()
        var offset = 0L
        var budget = MAX_TAG_BYTES
        val tags = Mp4Metadata(size) { at, count ->
            if (at < offset || count > budget) return@Mp4Metadata byteArrayOf()
            while (offset < at) {
                val skipped = input.skip(at - offset)
                if (skipped > 0) {
                    offset += skipped
                } else {
                    if (at - offset > budget) return@Mp4Metadata byteArrayOf()
                    budget -= (at - offset).toInt()
                    input.skipFully((at - offset).toInt())
                    offset = at
                }
            }
            budget -= count
            offset += count
            input.bytes(count)
        }
        tags.visit(MAX_LRC_BYTES, { it == "----" || it == "©lyr" || choices.accepts(it) }) { name, kind, bytes ->
            if (kind == 1) choices.offer(if (name == "©lyr") "LYRICS" else name, bytes.decodeToString())
            choices.complete
        }
    }

    /** Skip picture and padding blocks without allocating a copy of their payload. */
    private fun flacComments(input: DataInputStream): VorbisComments? {
        var left = MAX_TAG_BYTES - FLAC_MAGIC.size
        repeat(1024) {
            if (left < 4) return null
            val header = input.readInt()
            val size = header and 0xffffff
            left -= 4
            if (size > left) return null
            if ((header ushr 24) and 0x7f == FLAC_VORBIS_COMMENT) return VorbisComments(input, size)
            if (header < 0) return null // Last metadata block.
            input.skipFully(size)
            left -= size
        }
        return null
    }

    private fun VorbisComments.readLyrics(choices: TimedLyricsFields) {
        visit(MAX_LRC_BYTES, choices::accepts) { name, value ->
            choices.offer(name, value)
            choices.complete
        }
    }

    // ---- Matroska / WebM ----------------------------------------------------

    /**
     * The `LYRICS` SimpleTag's string.
     *
     * Scanned for rather than walked down to: the tags a download writes are
     * appended after everything else (see `WebmTagger`), so reaching them
     * properly would mean parsing the whole Segment — every cluster of audio —
     * to arrive at the last few hundred bytes. The name is matched inside a
     * `TagName` element and the value read out of the `TagString` that follows,
     * so this is looking at tag structure rather than guessing at loose bytes.
     */
    private fun matroska(bytes: ByteArray): String? {
        var plain: String? = null
        for (name in listOf(WORD_LYRICS_FIELD, "LYRICS")) {
            val needle = name.toByteArray(Charsets.US_ASCII)
            var from = 0
            while (true) {
                val at = bytes.indexOf(needle, from, bytes.size) ?: break
                from = at + needle.size
                // The name element's own header sits immediately in front of it:
                // id(2) + a one-byte length for a name this short.
                if (at < 3 || bytes[at - 3] != ID_TAGNAME[0] || bytes[at - 2] != ID_TAGNAME[1]) continue
                if ((bytes[at - 1].toInt() and 0x7F) != needle.size) continue
                val string = bytes.indexOf(ID_TAGSTRING, from, bytes.size) ?: continue
                val size = readVint(bytes, string + 2) ?: continue
                val valueAt = string + 2 + size.width
                if (size.value <= 0 || valueAt + size.value > bytes.size) continue
                val value = String(bytes, valueAt, size.value.toInt(), Charsets.UTF_8)
                if (value.isBlank()) continue
                if (name == WORD_LYRICS_FIELD) return value
                if (plain == null) plain = value
            }
        }
        return plain
    }

    private class Vint(val value: Long, val width: Int)

    /**
     * An EBML variable-length integer: the highest set bit of the first byte
     * gives the width, and the bits after it are the value.
     */
    private fun readVint(bytes: ByteArray, offset: Int): Vint? {
        if (offset >= bytes.size) return null
        val first = bytes[offset].toInt() and 0xFF
        if (first == 0) return null
        var width = 1
        var mask = 0x80
        while (first and mask == 0) {
            mask = mask shr 1
            width++
        }
        if (offset + width > bytes.size) return null
        var value = (first and mask.inv() and 0xFF).toLong()
        for (i in 1 until width) value = (value shl 8) or (bytes[offset + i].toLong() and 0xFF)
        return Vint(value, width)
    }

    // ---- Bytes --------------------------------------------------------------

    /** Bound the read even when a content provider cannot report the file size. */
    private fun InputStream.readAtMost(max: Int): ByteArray {
        val out = ByteArrayOutputStream(minOf(max, 1 shl 16))
        val buffer = ByteArray(minOf(max, 1 shl 16))
        var total = 0
        while (total < max) {
            val read = read(buffer, 0, minOf(buffer.size, max - total))
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean {
        if (size < prefix.size) return false
        return prefix.indices.all { this[it] == prefix[it] }
    }

    /** `ftyp` at offset 4 is what says "this is an MP4" — there is no leading magic. */
    private fun ByteArray.isMp4(): Boolean =
        size > 12 && this[4] == 'f'.code.toByte() && this[5] == 't'.code.toByte() &&
            this[6] == 'y'.code.toByte() && this[7] == 'p'.code.toByte()

    private fun ByteArray.indexOf(needle: ByteArray, from: Int, until: Int): Int? {
        if (needle.isEmpty()) return null
        val last = minOf(until, size) - needle.size
        var i = from.coerceAtLeast(0)
        outer@ while (i <= last) {
            for (j in needle.indices) {
                if (this[i + j] != needle[j]) {
                    i++
                    continue@outer
                }
            }
            return i
        }
        return null
    }


    private const val FLAC_VORBIS_COMMENT = 4
    private val ID3_MAGIC = "ID3".toByteArray()
    private val OGG_MAGIC = "OggS".toByteArray()
    private val FLAC_MAGIC = "fLaC".toByteArray(Charsets.US_ASCII)
    private val MATROSKA_MAGIC = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte())
    private val ID_TAGNAME = byteArrayOf(0x45, 0xA3.toByte())
    private val ID_TAGSTRING = byteArrayOf(0x44, 0x87.toByte())
}
