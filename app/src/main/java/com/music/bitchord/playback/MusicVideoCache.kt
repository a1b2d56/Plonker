package com.music.bitchord.playback

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.SimpleCache
import com.music.bitchord.data.innertube.InnerTubeXResolver
import com.music.bitchord.data.settings.AppSettings
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okio.ByteString.Companion.encodeUtf8

/** A refreshed URL can share bytes only when it identifies the same encoded revision. */
internal fun musicVideoCacheKey(stream: InnerTubeXResolver.VideoStream): String {
    val url = stream.url.toHttpUrlOrNull()
    val format = url?.queryParameter("itag")?.toIntOrNull()
    val length = url?.queryParameter("clen")?.toLongOrNull()
    val modified = url?.queryParameter("lmt")?.toLongOrNull()
    val revision = if (format != null && format > 0 && length != null && length > 0 && modified != null && modified > 0) {
        "$format:$length:$modified"
    } else {
        stream.url
    }
    val identity = listOf(stream.videoId, stream.width, stream.height, stream.mimeType, revision).joinToString("\u0000")
    return "mv:" + identity.encodeUtf8().sha256().hex()
}

/** Music video bytes are disposable and share neither the song cache nor the Canvas directory. */
@androidx.annotation.OptIn(UnstableApi::class)
internal object MusicVideoCache {
    private const val MIB = 1024L * 1024
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val usage = MutableStateFlow(0L)
    val usedBytes = usage.asStateFlow()
    @Volatile private var cache: SimpleCache? = null

    fun init(context: Context) {
        val app = context.applicationContext
        scope.launch {
            val lru = DynamicLruCacheEvictor(AppSettings.videoCacheLimitMb.value * MIB, headBytes = 0L)
            val evictor = object : CacheEvictor by lru {
                override fun onSpanAdded(cache: Cache, span: CacheSpan) {
                    lru.onSpanAdded(cache, span)
                    usage.value = cache.cacheSpace
                }

                override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
                    lru.onSpanRemoved(cache, span)
                    usage.value = cache.cacheSpace
                }
            }
            val store = try {
                SimpleCache(File(app.cacheDir, "music-video"), evictor, MediaDatabase.provider(app))
            } catch (_: Exception) {
                return@launch
            }
            try {
                store.checkInitialization()
            } catch (_: Cache.CacheException) {
                store.release()
                return@launch
            }
            usage.value = store.cacheSpace
            cache = store
            AppSettings.videoCacheLimitMb.collect { mb ->
                lru.maxBytes = mb * MIB
                lru.applyNow(store)
            }
        }
    }

    suspend fun clear(): Boolean = withContext(Dispatchers.IO) {
        val store = cache ?: return@withContext false
        store.keys.forEach { store.removeResource(it) }
        store.cacheSpace == 0L
    }

    fun dataSourceFactory(upstream: DataSource.Factory, stream: InnerTubeXResolver.VideoStream): DataSource.Factory {
        val store = cache ?: return upstream
        val key = musicVideoCacheKey(stream)
        val cached = CacheDataSource.Factory()
            .setCache(store)
            .setUpstreamDataSourceFactory(upstream)
            .setCacheKeyFactory { key }
            .setCacheWriteDataSinkFactory(CacheDataSink.Factory().setCache(store).setFragmentSize(2 * MIB))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        // Publish small fragments during long reads so seeking and eviction work before EOF.
        val fragmented = ResolvingDataSource.Factory(cached) { spec ->
            spec.buildUpon().setFlags(spec.flags or DataSpec.FLAG_ALLOW_CACHE_FRAGMENTATION).build()
        }
        return DataSource.Factory {
            if (AppSettings.videoCacheLimitMb.value == 0) upstream.createDataSource()
            else fragmented.createDataSource()
        }
    }
}
