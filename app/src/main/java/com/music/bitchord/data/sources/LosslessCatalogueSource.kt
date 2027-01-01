package com.music.bitchord.data.sources

import com.music.bitchord.data.Http
import com.music.bitchord.data.model.Song
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response

/**
 * Native catalogue adapters for the Qobuz and NetEase APIs used by UMtify's
 * Qobuz and Lossless FLAC extensions. No extension runtime or account cookies.
 * https://github.com/UjjalMallik/UMtify/tree/a03c071/app/src/main/assets/extensions
 */
internal class LosslessCatalogueSource(
    override val config: SourceConfig,
    private val read: suspend (url: HttpUrl, headerOnly: Boolean) -> ByteArray? = CatalogueHttp::read,
) : MusicSource, SourceRegistry.ConfigBacked {
    override val configId get() = config.id
    override val kind get() = config.kind
    override val displayName get() = config.displayName

    init {
        require(kind == SourceKind.QOBUZ || kind == SourceKind.NETEASE)
    }

    private val qobuz = kind == SourceKind.QOBUZ

    private fun searchUrl(query: String, limit: Int): HttpUrl = if (qobuz) {
        "https://qbz-api.fly.dev/qobuz/search/tracks".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", limit.toString())
            .build()
    } else {
        "https://music.163.com/api/cloudsearch/pc".toHttpUrl().newBuilder()
            .addQueryParameter("s", query)
            .addQueryParameter("type", "1")
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("offset", "0")
            .build()
    }

    private suspend fun json(url: HttpUrl): JsonObject? {
        val bytes = read(url, false) ?: return null
        return try {
            Json.parseToJsonElement(bytes.decodeToString()) as? JsonObject
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    override suspend fun health(): SourceHealth =
        if (json(searchUrl("a", 1))?.items() != null) SourceHealth.Ok()
        else SourceHealth.Unreachable("No catalogue response")

    private fun JsonObject.items(): JsonArray? = if (qobuz) {
        (get("tracks") as? JsonObject)?.get("items") as? JsonArray
            ?: get("tracks") as? JsonArray ?: get("items") as? JsonArray
    } else {
        (get("result") as? JsonObject)?.get("songs") as? JsonArray
    }

    override suspend fun search(
        query: String,
        limit: Int,
        waitForAll: Boolean,
        request: StreamRequest?,
    ): List<Song> {
        if (request != null && request != StreamRequest.Lossless) return emptyList()
        if (query.isBlank() || limit <= 0) return emptyList()
        val count = limit.coerceAtMost(25)
        // Stop this provider's query variants when the catalogue itself is unavailable.
        val result = json(searchUrl(query.trim(), count)) ?: throw IOException("Catalogue unavailable")
        val items = result.items() ?: return emptyList()
        return items.asSequence().mapNotNull { (it as? JsonObject)?.song() }
            .distinctBy { it.videoId }.take(count).toList()
    }

    private fun JsonObject.song(): Song? {
        val id = text("id")?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        val title = text("title") ?: text("name") ?: return null
        val version = text("version")?.takeUnless { title.contains(it, ignoreCase = true) }
        val album = get("album") ?: get("al")
        val release = album as? JsonObject
        val artist = get("performer").credit() ?: get("ar").credit() ?: get("artists").credit()
            ?: get("artist").credit() ?: get("artistNames").credit()
            ?: release?.get("performer").credit() ?: release?.get("artist").credit() ?: return null
        val ms = (text("dt") ?: text("duration_ms") ?: text("durationMs"))?.toLongOrNull()
        val duration = (text("duration") ?: text("durationSeconds"))?.toLongOrNull()
        val seconds = when {
            ms != null -> (ms + 500) / 1000
            duration == null -> return null
            !qobuz -> (duration + 500) / 1000
            else -> duration
        }
        if (seconds !in 1..86_400L) return null
        // Keep the expected length in the stable key. Signed file URLs expire and must never be persisted here.
        return Song(
            videoId = SourceRegistry.trackKey(configId, "$id:$seconds"),
            title = if (version == null) title else "$title ($version)",
            artist = artist,
            thumbnailUrl = release?.coverArt(),
            albumName = album.credit(),
            durationText = "%d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60),
            isExplicit = when (text("parental_warning") ?: text("explicit")) {
                "1", "true" -> true
                "0", "false" -> false
                else -> null
            },
            sourceQuality = "LOSSLESS",
        )
    }

    private fun JsonObject.text(key: String) =
        (get(key) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    private fun JsonObject.coverArt(): String? {
        val image = get("image") as? JsonObject
        val candidates = if (qobuz) {
            listOf(image?.text("large"), image?.text("medium"), image?.text("small"), image?.text("thumbnail"))
        } else {
            listOf(text("picUrl"), text("blurPicUrl"))
        }
        for (candidate in candidates) {
            val url = mediaUrl(candidate ?: continue) ?: continue
            val extension = url.encodedPath.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (extension !in setOf("jpg", "jpeg", "webp", "png")) continue
            // Only persist static cover paths. Transient URL parameters stay out of saved queues.
            return url.newBuilder().query(null).build().toString()
        }
        return null
    }

    private fun JsonElement?.credit(): String? = when (this) {
        is JsonObject -> text("name") ?: text("title")
        is JsonArray -> mapNotNull { (it as? JsonObject)?.text("name") ?: (it as? JsonPrimitive)?.contentOrNull }
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(", ").ifBlank { null }
        is JsonPrimitive -> contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        else -> null
    }

    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? {
        if (request != StreamRequest.Lossless) return null
        val id = trackId.substringBefore(':').toLongOrNull()?.takeIf { it > 0 } ?: return null
        val seconds = trackId.substringAfter(':', "").toIntOrNull()?.takeIf { it in 1..86_400 } ?: return null
        // Qobuz format 27 requests the highest available resolution, 6 is the CD fallback.
        val routes = if (qobuz) {
            listOf(27, 6).map { "https://qbz-api.fly.dev/qobuz/tracks/$id/file-url?format_id=$it" }
        } else {
            listOf("https://music-api.gdstudio.xyz/api.php?types=url&source=netease&id=$id&br=999")
        }
        for (route in routes) {
            val file = json(route.toHttpUrl()) ?: continue
            val returnedId = file.text("track_id")
            if (returnedId != null && returnedId.toLongOrNull() != id) continue
            if (file.text("sample") == "true" || file.text("preview") == "true") continue
            val url = file.text("url")?.let(::mediaUrl) ?: continue
            val header = read(url, true) ?: continue
            val format = measuredFormat(header, seconds) ?: continue
            return SourceStream(
                url = url.toString(),
                format = format,
                durationSec = seconds,
                sourceConfigId = configId,
                backend = kind.label,
            )
        }
        return null
    }

    private fun mediaUrl(raw: String): HttpUrl? {
        val url = raw.toHttpUrlOrNull() ?: return null
        if (url.username.isNotEmpty() || url.password.isNotEmpty() || url.fragment != null) return null
        val domains = if (qobuz) listOf("qobuz.com", "qobuz.net") else listOf("music.126.net", "music.163.com")
        if (domains.none { url.host == it || url.host.endsWith(".$it") }) return null
        // Some NetEase responses still spell a CDN link with http. Only ever open it over TLS.
        if (url.scheme == "http" && url.port == 80 && !qobuz) {
            return url.newBuilder().scheme("https").port(443).build()
        }
        return url.takeIf { it.isHttps && it.port == 443 }
    }

    private fun measuredFormat(bytes: ByteArray, seconds: Int): StreamFormat? {
        if (bytes.size < 42 || bytes[5].toInt() != 0 || bytes[6].toInt() != 0 || bytes[7].toInt() != 34) return null
        val info = HiResMonochromeBackend.parseFlacStreamInfo(bytes) ?: return null
        if (info.bitDepth < 16 || info.sampleRateHz < 44_100) return null
        // STREAMINFO's 36-bit total sample count distinguishes a full recording from a preview.
        var samples = bytes[21].toLong() and 0x0f
        for (i in 22..25) samples = (samples shl 8) or (bytes[i].toLong() and 0xff)
        if (samples == 0L || abs(samples.toDouble() / info.sampleRateHz - seconds) > 2.0) return null
        return StreamFormat(codec = "flac", sampleRateHz = info.sampleRateHz, bitDepth = info.bitDepth)
    }
}

private object CatalogueHttp {
    private val client by lazy {
        Http.baseClient.newBuilder()
            .followRedirects(false)
            .callTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    // Bound both the data read and the time a cancelled source can hold up a faster result.
    suspend fun read(url: HttpUrl, headerOnly: Boolean): ByteArray? = suspendCancellableCoroutine { pending ->
        val request = Request.Builder().url(url).apply {
            if (headerOnly) header("Range", "bytes=0-41") else header("Accept", "application/json")
        }.build()
        val call = client.newCall(request)
        pending.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = pending.resume(null)

            override fun onResponse(call: Call, response: Response) {
                try {
                    val result = response.use {
                        if (!it.isSuccessful) return@use null
                        val source = it.body.source()
                        when {
                            headerOnly -> if (source.request(42)) source.readByteArray(42) else null
                            source.request(1_048_577) -> null
                            else -> source.readByteArray()
                        }
                    }
                    pending.resume(result)
                } catch (_: IOException) {
                    pending.resume(null)
                }
            }
        })
    }
}
