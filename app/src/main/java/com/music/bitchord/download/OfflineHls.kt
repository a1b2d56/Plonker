package com.music.bitchord.download

import android.content.Context
import android.net.Uri
import com.music.bitchord.data.Http
import com.music.bitchord.data.lyrics.WORD_LYRICS_FIELD
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

/**
 * An offline copy of an unencrypted HLS media playlist.  This deliberately
 * keeps fMP4 samples untouched: Media3's HLS reader is the same one that
 * plays the network stream, and therefore supports codecs MediaMuxer cannot
 * put in a fresh MP4 (notably FLAC and Dolby variants).
 */
internal object OfflinePackage {
    /**
     * Where a new package for [id] goes.
     *
     * Named by [offlinePackageDirName] rather than the id's 32-bit hashCode,
     * which two ids can share: the second download would then replace the
     * first one's package under its record. A package saved under the old
     * name keeps working, because every record stores its own path and
     * nothing recomputes it from the id.
     */
    fun directory(context: Context, id: String): File =
        File(File(context.filesDir, "offline-hls"), offlinePackageDirName(id))

    /**
     * Builds a package in a directory beside [root] and puts it in [root]'s
     * place only once [fill] has finished. A download that fails or is called
     * off part-way therefore costs nothing: a copy saved earlier is still
     * there, and still what its record points at.
     */
    inline fun replace(root: File, fill: (staging: File) -> Unit) {
        val staging = File(root.parentFile, root.name + STAGING_SUFFIX)
        staging.deleteRecursively()
        if (!staging.mkdirs()) error("Could not create offline package")
        try {
            fill(staging)
            root.deleteRecursively()
            if (!staging.renameTo(root)) error("Could not finish offline package")
        } catch (e: Throwable) {
            staging.deleteRecursively()
            throw e
        }
    }

    const val STAGING_SUFFIX = ".part"
    internal const val SEGMENT_CONCURRENCY = 4
    internal const val SPACE_CHECK_INTERVAL = 8

    /**
     * Fetches manifest segments concurrently with bounded parallelism and throttled
     * free-space checks, writing directly into [root].
     */
    internal suspend fun fetchSegments(
        segments: List<Pair<String, String>>,
        root: File,
        fetch: suspend (remoteUrl: String, destination: File) -> Unit,
        onProgress: (done: Long, total: Long) -> Unit,
        checkSpace: () -> Unit,
    ) = coroutineScope {
        val total = segments.size
        if (total == 0) return@coroutineScope
        val nextIndex = AtomicInteger(0)
        val completed = AtomicInteger(0)
        val progressLock = Any()
        var maxProgress = 0
        val spaceLock = Any()
        var lastSpaceCheckAt = 0

        val workers = minOf(SEGMENT_CONCURRENCY, total)
        List(workers) {
            async(Dispatchers.IO) {
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val index = nextIndex.getAndIncrement()
                    if (index >= total) break
                    val (remoteUrl, localName) = segments[index]
                    fetch(remoteUrl, File(root, localName))

                    val finished = completed.incrementAndGet()
                    synchronized(progressLock) {
                        if (finished > maxProgress) {
                            maxProgress = finished
                            onProgress(finished.toLong(), total.toLong())
                        }
                    }
                    if (finished == 1 || finished == total || finished - lastSpaceCheckAt >= SPACE_CHECK_INTERVAL) {
                        synchronized(spaceLock) {
                            if (finished == 1 || finished == total || finished - lastSpaceCheckAt >= SPACE_CHECK_INTERVAL) {
                                lastSpaceCheckAt = finished
                                checkSpace()
                            }
                        }
                    }
                }
            }
        }.awaitAll()
    }

    internal suspend fun downloadSegment(
        request: (String) -> Request,
        remoteUrl: String,
        destination: File,
    ) {
        val call = Http.client.newCall(request(remoteUrl))
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) error("Segment failed (HTTP ${response.code})")
                response.body.byteStream().use { input ->
                    destination.outputStream().buffered(DownloadStore.IO_BUFFER_BYTES).use { out ->
                        input.copyTo(out, DownloadStore.IO_BUFFER_BYTES)
                    }
                }
            }
        } finally {
            cancelHandle?.dispose()
        }
    }
}

internal object OfflineHls {
    suspend fun save(
        context: Context,
        id: String,
        url: String,
        headers: Map<String, String>,
        onProgress: (Long, Long) -> Unit,
        lyrics: LyricsTag.Embeddable?,
        artwork: MediaTagger.Artwork?,
    ): Uri = withContext(Dispatchers.IO) {
        val target = OfflinePackage.directory(context, id)
        OfflinePackage.replace(target) { root ->
            fun request(target: String) = Request.Builder().url(target).apply {
                headers.forEach { (name, value) -> header(name, value) }
            }.build()
            val playlist = Http.client.newCall(request(url)).execute().use { response ->
                if (!response.isSuccessful) error("HLS playlist failed (HTTP ${response.code})")
                response.body.string()
            }
            if (!playlist.startsWith("#EXTM3U")) error("Invalid HLS playlist")
            if (playlist.contains("#EXT-X-KEY:") && !playlist.contains("METHOD=NONE")) {
                error("Encrypted HLS cannot be saved")
            }
            val base = url.toHttpUrlOrNull() ?: error("Invalid HLS URL")
            val references = playlist.lineSequence().map(String::trim).filter {
                it.isNotEmpty() && !it.startsWith('#')
            }.toMutableList()
            Regex("""#EXT-X-MAP:.*URI=\"([^\"]+)\"""").find(playlist)?.groupValues?.get(1)?.let {
                references.add(0, it)
            }
            if (references.isEmpty()) error("HLS playlist has no fragments")
            val localNames = linkedMapOf<String, String>()
            val segments = references.distinct().mapIndexed { index, remote ->
                val resolved = base.resolve(remote)?.toString() ?: error("Invalid HLS fragment")
                val local = "segment-${index.toString().padStart(5, '0')}.m4s"
                localNames[remote] = local
                resolved to local
            }
            OfflinePackage.fetchSegments(
                segments = segments,
                root = root,
                fetch = { remoteUrl, dest -> OfflinePackage.downloadSegment(::request, remoteUrl, dest) },
                onProgress = onProgress,
                // Segment lengths are not known ahead of the fetch, so this can
                // only ask for the headroom — but a package that has filled the
                // device should stop here rather than after the last segment.
                checkSpace = { DownloadStore.requireTransferSpace(context, null) },
            )
            val localPlaylist = playlist
                .replace(Regex("""(URI=\")([^\"]+)(\")""")) { match ->
                    match.groupValues[1] + (localNames[match.groupValues[2]] ?: match.groupValues[2]) + match.groupValues[3]
                }
                .lineSequence().joinToString("\n") { line -> localNames[line.trim()] ?: line }
            File(root, "playlist.m3u8").writeText(localPlaylist)
            lyrics?.let { File(root, "lyrics.lrc").writeText(it.enhanced ?: it.plain.orEmpty()) }
            artwork?.let { File(root, "cover.${if (it.mime.contains("png")) "png" else "jpg"}").writeBytes(it.bytes) }
        }
        Uri.fromFile(File(target, "playlist.m3u8"))
    }
}

/** Collision-resistant offline package directory name, unlike a 32-bit hashCode. */
internal fun offlinePackageDirName(id: String): String = MessageDigest.getInstance("SHA-256")
    .digest(id.toByteArray(Charsets.UTF_8))
    .joinToString("") { "%02x".format(it) }
    .take(16)
