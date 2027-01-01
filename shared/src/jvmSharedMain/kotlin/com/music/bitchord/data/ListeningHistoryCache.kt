package com.music.bitchord.data

import com.music.bitchord.data.model.Song
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** History, Recents and Top Picks share a fetch only for the same listener. */
internal class ListeningHistoryCache(
    private val listener: () -> String?,
    private val nowMillis: () -> Long = { System.nanoTime() / 1_000_000L },
    private val fetch: suspend () -> List<Song>,
) {
    private class Entry(val owner: String?, val at: Long = 0, val songs: List<Song> = emptyList())

    private val memo = AtomicReference(Entry(null))
    private val loading = Mutex()

    fun invalidate() {
        // A fresh object also invalidates a request made while the cache was empty.
        memo.set(Entry(null))
    }

    /** A browse surface can show the last snapshot while refreshing it in the background. */
    fun peek(maxAgeMillis: Long = Long.MAX_VALUE): List<Song>? {
        val owner = listener() ?: return null
        return memo.get().takeIf { it.fresh(owner, maxAgeMillis) }?.songs
    }

    private fun Entry.fresh(listenerId: String, maxAgeMillis: Long): Boolean =
        owner == listenerId && nowMillis() - at in 0L until maxAgeMillis

    suspend fun read(maxAgeMillis: Long): List<Song> {
        val owner = listener() ?: return emptyList()
        memo.get().takeIf { it.fresh(owner, maxAgeMillis) }?.let { return it.songs }
        return loading.withLock {
            while (owner == listener()) {
                currentCoroutineContext().ensureActive()
                val before = memo.get()
                if (before.fresh(owner, maxAgeMillis)) return@withLock before.songs
                val songs = fetch()
                currentCoroutineContext().ensureActive()
                if (owner != listener()) break
                // A removal during the request invalidated its result. Fetch
                // again before returning rows that may include the removed song.
                if (memo.compareAndSet(before, Entry(owner, nowMillis(), songs))) return@withLock songs
            }
            emptyList()
        }
    }
}
