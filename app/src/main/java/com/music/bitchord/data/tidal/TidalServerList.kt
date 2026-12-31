package com.music.bitchord.data.tidal

import com.music.bitchord.data.Cleartext
import com.music.bitchord.data.Http
import com.music.bitchord.data.sources.SourceConfig
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.data.sources.readBounded
import com.music.bitchord.data.tidal.TidalInstances.Entry
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** Only the app-maintained public list goes through this path. User-entered servers stay separate. */
internal object TidalServerList {
    const val URL = "https://raw.githubusercontent.com/a1b2d56/Plonker/main/tidal-instances.json"
    const val DAY_MS = 24 * 60 * 60 * 1000L
    private const val RETRY_MS = 60 * 60 * 1000L
    private const val MAX_BYTES = 32 * 1024L
    private const val MAX_SERVERS = 16

    @Serializable
    private data class Directory(val instances: List<Entry>)

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(entries: List<Entry>): String = json.encodeToString(Directory.serializer(), Directory(entries))

    /** Reject a broken update as a whole so it cannot displace a working list. */
    fun decode(raw: String): List<Entry>? {
        if (raw.length > MAX_BYTES) return null
        val entries = try {
            json.decodeFromString(Directory.serializer(), raw).instances
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (entries.size !in 1..MAX_SERVERS) return null
        return entries.map { entry ->
            val url = entry.url.toHttpUrlOrNull() ?: return null
            val host = url.host
            if (!url.isHttps || url.port != 443 || url.encodedPath != "/" ||
                url.username.isNotEmpty() || url.password.isNotEmpty() || url.query != null || url.fragment != null ||
                host.length > 253 || host.endsWith('.') || Cleartext.isLocalHost(host) ||
                host.substringAfterLast('.').none { it in 'a'..'z' } || ':' in host
            ) return null
            entry.copy(url = "https://$host")
        }.distinctBy { it.url }
    }

    fun enabled(auto: Boolean, online: Boolean, configs: List<SourceConfig>): Boolean =
        auto && online && configs.any { it.kind == SourceKind.TIDAL && it.enabled }

    fun remaining(lastSuccess: Long, now: Long): Long =
        if (lastSuccess <= 0L || lastSuccess > now) 0L else (DAY_MS - (now - lastSuccess)).coerceAtLeast(0L)

    /** One collector owns the timer and request. Switching off also cancels an in-flight call. */
    suspend fun watch(
        auto: Flow<Boolean>,
        online: Flow<Boolean>,
        sources: Flow<List<SourceConfig>>,
        lastSuccess: () -> Long,
        refresh: suspend () -> Boolean,
    ) {
        combine(auto, online, sources, ::enabled).distinctUntilChanged().collectLatest { active ->
            if (!active) return@collectLatest
            delay(remaining(lastSuccess(), System.currentTimeMillis()))
            while (true) {
                delay(if (refresh()) DAY_MS else RETRY_MS)
            }
        }
    }

    private val client by lazy {
        Http.baseClient.newBuilder()
            .followRedirects(false)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetch(url: String = URL, http: OkHttpClient = client): List<Entry>? {
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        val raw = suspendCancellableCoroutine<String> { result ->
            val call = http.newCall(request)
            result.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = result.resumeWithException(e)

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val body = response.use {
                            if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
                            readBounded(it.body.byteStream(), MAX_BYTES).decodeToString()
                        }
                        result.resume(body)
                    } catch (e: IOException) {
                        result.resumeWithException(e)
                    }
                }
            })
        }
        return decode(raw)
    }
}
