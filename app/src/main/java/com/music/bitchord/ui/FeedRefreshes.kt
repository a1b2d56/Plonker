package com.music.bitchord.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Pull-to-refresh jobs live on the main dispatcher and belong to the feed that started them. */
internal class FeedRefreshes<K>(private val scope: CoroutineScope) {
    private val jobs = mutableMapOf<K, Job>()
    private val _active = MutableStateFlow(emptySet<K>())
    val active = _active.asStateFlow()

    fun start(feed: K, fetch: suspend () -> Unit) {
        if (feed in jobs) return
        // Register before starting. Cached data can complete synchronously on Main.immediate.
        val job = scope.launch(start = CoroutineStart.LAZY) { fetch() }
        jobs[feed] = job
        _active.value = jobs.keys.toSet()
        job.invokeOnCompletion {
            if (jobs[feed] === job) {
                jobs.remove(feed)
                _active.value = jobs.keys.toSet()
            }
        }
        job.start()
    }

    fun cancel(feed: K) {
        val job = jobs.remove(feed) ?: return
        _active.value = jobs.keys.toSet()
        job.cancel()
    }

    fun cancelAll() = jobs.keys.toList().forEach(::cancel)
}
