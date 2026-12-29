package com.music.bitchord.download

import com.music.bitchord.data.model.Song
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** A retry gets a new claim even if the song and video id are identical. */
internal class DownloadClaim(val song: Song, val fromSync: Boolean) {
    val id get() = song.videoId
    var job: Job? = null

    private var previous = -1f
    private var lastReportNanos = 0L

    /** Transfer callbacks arrive for every buffer. Publish at most ten updates
     * per second per track, always including the start and end. */
    fun shouldReport(fraction: Float, nowNanos: Long): Boolean {
        if (fraction !in 0f..1f || fraction <= previous) return false
        if (previous >= 0f && fraction < 1f && nowNanos - lastReportNanos < 100_000_000L) return false
        previous = fraction
        lastReportNanos = nowNanos
        return true
    }
}

/** Guarded by the same lock as the pending queue in Downloads. */
internal class DownloadClaims {
    private val active = LinkedHashMap<String, DownloadClaim>()

    operator fun contains(id: String) = id in active
    fun owns(claim: DownloadClaim) = active[claim.id] === claim

    fun claim(song: Song, fromSync: Boolean): DownloadClaim {
        check(song.videoId !in active)
        return DownloadClaim(song, fromSync).also { active[it.id] = it }
    }

    fun attach(claim: DownloadClaim, job: Job): Boolean {
        if (!owns(claim) || claim.job != null) return false
        claim.job = job
        return true
    }

    fun cancel(id: String): Job? = active.remove(id)?.job
    fun finish(claim: DownloadClaim): Boolean = active.remove(claim.id, claim)
    fun serviceBusy(): Boolean = active.values.any { !it.fromSync }

    fun releaseService(): List<String> {
        val ids = active.values.filterNot { it.fromSync }.map { it.id }
        ids.forEach { active.remove(it) }
        return ids
    }
}

/** Worker limit per queue, shared by foreground downloads and background playlist sync. */
internal const val DOWNLOAD_WORKERS = 4

/** A fixed pool keeps even a large first sync from suspending a coroutine per queued track. */
internal suspend fun runSyncBatch(
    claims: List<DownloadClaim>,
    canContinue: () -> Boolean,
    transfer: suspend CoroutineScope.(DownloadClaim) -> Unit,
) = coroutineScope {
    val next = AtomicInteger()
    repeat(minOf(DOWNLOAD_WORKERS, claims.size)) {
        launch {
            while (isActive) {
                val claim = claims.getOrNull(next.getAndIncrement()) ?: break
                if (!canContinue()) break
                transfer(claim)
            }
        }
    }
}
