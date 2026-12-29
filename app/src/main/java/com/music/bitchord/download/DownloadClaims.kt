package com.music.bitchord.download

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Job

/** A retry gets a new claim even if the song and video id are identical. */
internal class DownloadClaim(val song: Song, val fromSync: Boolean) {
    val id get() = song.videoId
    var job: Job? = null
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
