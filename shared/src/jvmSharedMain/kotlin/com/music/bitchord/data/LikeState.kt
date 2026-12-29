package com.music.bitchord.data

import com.music.bitchord.data.model.LikeStatus
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Ratings changed during this app session, shared by the UI and playback service.
 *
 * The library remains the source for ratings that were already known at load time;
 * these overrides win over it so a notification tap and a player-screen tap paint
 * the same result immediately.
 */
object LikeState {
    private val _overrides = MutableStateFlow<Map<String, LikeStatus>>(emptyMap())
    val overrides: StateFlow<Map<String, LikeStatus>> = _overrides.asStateFlow()

    private val lock = Any()
    private val explicit = HashMap<String, LikeStatus>()
    private val pending = HashMap<String, Edits>()

    private class Edits(val initial: LikeStatus) {
        val writes = Mutex()
        var confirmed = initial
        var latest = 0
        var active = 0
    }

    data class Change(val previous: LikeStatus, val status: LikeStatus, val failure: Throwable?)

    private fun publish(videoId: String, status: LikeStatus) {
        if (_overrides.value[videoId] != status) _overrides.value += (videoId to status)
    }

    fun set(videoId: String, status: LikeStatus) = synchronized(lock) {
        pending.remove(videoId)
        explicit[videoId] = status
        publish(videoId, status)
    }

    /**
     * Show the tap immediately. Only writes for the same track wait on each
     * other, and an intermediate tap still waiting its turn can be skipped.
     * A failure restores the last confirmed rating, even after multiple taps.
     * Only the last caller receives a change to apply to the library.
     */
    suspend fun rate(
        videoId: String,
        status: LikeStatus,
        fallback: LikeStatus,
        send: suspend () -> Result<Unit>,
    ): Change? {
        val (edits, request) = synchronized(lock) {
            val previous = _overrides.value[videoId] ?: fallback
            if (previous == status) return null
            val edits = pending.getOrPut(videoId) { Edits(previous) }
            edits.active++
            val request = ++edits.latest
            publish(videoId, status)
            edits to request
        }
        try {
            return edits.writes.withLock {
                if (synchronized(lock) { pending[videoId] !== edits || edits.latest != request }) return null
                currentCoroutineContext().ensureActive()
                val result = send()
                synchronized(lock) {
                    if (pending[videoId] !== edits) return null
                    if (result.isSuccess) {
                        edits.confirmed = status
                        explicit[videoId] = status
                    }
                    if (edits.latest != request) return null
                    publish(videoId, edits.confirmed)
                    Change(edits.initial, edits.confirmed, result.exceptionOrNull())
                }
            }
        } finally {
            synchronized(lock) {
                if (pending[videoId] === edits && --edits.active == 0) {
                    pending.remove(videoId)
                    publish(videoId, edits.confirmed)
                }
            }
        }
    }

    /**
     * Records a rating read off a track's own menu, but only when the menu
     * actually states one. A missing like button or an absent rating (null)
     * must never overwrite what this session already knows — kept null
     * rather than INDIFFERENT so the two stay distinct — and an explicit
     * override already made this session always wins.
     */
    fun rememberStated(videoId: String, stated: LikeStatus?) = synchronized(lock) {
        if (stated != null && stated != LikeStatus.INDIFFERENT && videoId !in _overrides.value) {
            publish(videoId, stated)
        }
    }

    /** Seeds only ratings not already changed explicitly during this session. */
    fun seedLiked(videoIds: Set<String>) = synchronized(lock) {
        val current = _overrides.value
        if (videoIds.all { it in current }) return@synchronized
        val next = current.toMutableMap()
        videoIds.forEach { next.putIfAbsent(it, LikeStatus.LIKE) }
        _overrides.value = next
    }

    /**
     * Takes back likes seeded from a saved copy of the collection that a full
     * read of it no longer has: tracks unliked somewhere else since the copy
     * was saved. Only ids still holding [LikeStatus.LIKE] are touched, so a
     * rating changed the other way during this session is left as it is.
     */
    fun forgetLiked(videoIds: Set<String>) = synchronized(lock) {
        if (videoIds.isEmpty()) return@synchronized
        val current = _overrides.value
        val next = current.filterNot { (id, status) ->
            id in videoIds && status == LikeStatus.LIKE && id !in explicit && id !in pending
        }
        if (next.size != current.size) _overrides.value = next
    }

    fun clear() = synchronized(lock) {
        pending.clear()
        explicit.clear()
        _overrides.value = emptyMap()
    }
}
