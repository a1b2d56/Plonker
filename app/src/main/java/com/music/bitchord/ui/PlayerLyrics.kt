package com.music.bitchord.ui

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** Duration can arrive after the song, including while reading embedded lyrics. */
internal data class LyricsLookupKey(
    val videoId: String,
    val sources: Set<LyricsSource>,
    val order: List<LyricsSource>,
    val prioritizeSyllableSync: Boolean,
    val title: String,
    val artist: String,
    val album: String?,
    val localUri: String?,
    val localPath: String? = null,
)

internal class LyricsProviderEvents(
    val started: (LyricsSource) -> Unit,
    val finished: (LyricsSource, LyricsRepository.Result?) -> Unit,
    val cancelled: (LyricsSource) -> Unit,
)

private suspend fun fetchPlayerLyrics(
    key: LyricsLookupKey,
    durationMs: Long,
    manual: LyricsSource?,
    events: LyricsProviderEvents,
) = LyricsRepository.lyrics(
    videoId = key.videoId,
    title = key.title,
    artist = key.artist,
    durationMs = durationMs,
    album = key.album,
    sources = manual?.let { setOf(it) } ?: key.sources,
    order = manual?.let { listOf(it) } ?: key.order,
    prioritizeSyllableSync = manual == null && key.prioritizeSyllableSync,
    rememberMisses = manual == null,
    onSourceStarted = events.started,
    onSourceResult = events.finished,
    onSourceCancelled = events.cancelled,
)

/** Provider jobs call back from IO. Only the current track's main scope may update the player. */
internal class PlayerLyrics(
    private val scope: CoroutineScope,
    private val embedded: suspend (String, String?) -> List<LyricLine>?,
    private val publish: (LyricsLookupKey?, List<LyricLine>?) -> Unit,
    private val fetch: suspend (LyricsLookupKey, Long, LyricsSource?, LyricsProviderEvents) -> LyricsRepository.Result? =
        ::fetchPlayerLyrics,
) : LyricsProviderPicker {
    private val initialStates: Map<LyricsSource, LyricsProviderState> =
        LyricsSource.entries.associateWith { LyricsProviderState.NotFetched }
    private val _states = MutableStateFlow(initialStates)
    override val states = _states.asStateFlow()
    private val _preview = MutableStateFlow<LyricsPreview?>(null)
    override val preview = _preview.asStateFlow()
    private val _lines = MutableStateFlow<List<LyricLine>?>(null)
    val lines = _lines.asStateFlow()
    private val _source = MutableStateFlow<LyricsSource?>(null)
    val source = _source.asStateFlow()
    private val _checked = MutableStateFlow(false)
    val checked = _checked.asStateFlow()
    private var current: Session? = null

    fun load(key: LyricsLookupKey?, durationMs: Long) {
        if (current?.key != key) {
            current?.work?.cancel()
            current = null
            _lines.value = null
            _source.value = null
            _states.value = initialStates
            _preview.value = null
            publish(null, null)
            if (key != null) {
                val session = Session(key)
                current = session
                val canLookUp = key.localUri != null || key.sources.isNotEmpty()
                _checked.value = !canLookUp
                if (canLookUp) session.start()
            }
        }
        if (key == null) _checked.value = true
        if (durationMs > 0) current?.duration?.complete(durationMs)
    }

    override fun showPreview(source: LyricsSource?) {
        if (source == null) {
            _preview.value = null
        } else if (!source.hidden) {
            current?.preview(source)
        }
    }

    override fun select(source: LyricsSource) {
        if (source.hidden) return
        current?.select(source)
    }

    private inner class Session(val key: LyricsLookupKey) {
        val work = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext.job))
        val duration = CompletableDeferred<Long>()
        private val hits = mutableMapOf<LyricsSource, LyricsRepository.Result>()
        private val manual = mutableSetOf<LyricsSource>()
        private var selected: LyricsSource? = null

        fun start() {
            work.launch {
                val local = key.localUri?.let { embedded(it, key.localPath) }
                ensureActive()
                if (!local.isNullOrEmpty()) {
                    if (selected !in hits) show(null, local)
                    return@launch
                }
                // No online source is allowed. Do not wait for a duration
                // that a paused local file may never report.
                if (key.sources.isEmpty()) {
                    _checked.value = true
                    return@launch
                }
                val automatic = fetch(key, duration.await(), null, events(automatic = true))
                ensureActive()
                val result = hits[selected] ?: automatic
                if (result != null) show(result.source, result.lines)
                _checked.value = true
            }
        }

        fun preview(source: LyricsSource) {
            if (_states.value[source] == LyricsProviderState.NotFound) return
            val hit = hits[source]
            val sample = hit?.lines.orEmpty().asSequence().filterNot { it.text.isBlank() }.take(4).toList()
            _preview.value = LyricsPreview(source, sample)
            if (hit == null && _states.value[source] != LyricsProviderState.Fetching) request(source)
        }

        fun select(source: LyricsSource) {
            if (_states.value[source] == LyricsProviderState.NotFound) return
            _preview.value = null
            selected = source
            hits[source]?.let {
                show(it.source, it.lines)
                return
            }
            if (_states.value[source] != LyricsProviderState.Fetching) request(source)
        }

        private fun request(source: LyricsSource) {
            if (!manual.add(source)) return
            setState(source, LyricsProviderState.Fetching)
            work.launch {
                try {
                    fetch(key, duration.await(), source, events(automatic = false))
                } finally {
                    manual.remove(source)
                }
            }
        }

        private fun setState(source: LyricsSource, state: LyricsProviderState) {
            _states.value = _states.value + (source to state)
        }

        private fun clearRequest(source: LyricsSource) {
            if (_preview.value?.source == source) _preview.value = null
            if (selected == source) selected = null
        }

        private fun events(automatic: Boolean) = LyricsProviderEvents(
            started = { source ->
                work.launch {
                    if (source !in hits) setState(source, LyricsProviderState.Fetching)
                }
            },
            finished = { source, result ->
                work.launch {
                    if (result != null) {
                        hits[source] = result
                        setState(source, LyricsProviderState.Found(result.timing))
                        if (_preview.value?.source == source) preview(source)
                        if (selected == source) show(source, result.lines)
                    } else if (source !in hits && (!automatic || source !in manual)) {
                        clearRequest(source)
                        setState(source, LyricsProviderState.NotFound)
                    }
                }
            },
            cancelled = { source ->
                work.launch {
                    if (source in hits || (automatic && source in manual)) return@launch
                    setState(source, LyricsProviderState.NotFetched)
                    // Retry a cancelled race once, only while the listener still wants this provider.
                    if (automatic && (selected == source || _preview.value?.source == source)) {
                        request(source)
                    } else {
                        clearRequest(source)
                    }
                }
            },
        )

        private fun show(source: LyricsSource?, lines: List<LyricLine>) {
            _lines.value = lines
            _source.value = source
            _checked.value = true
            publish(key, lines)
        }
    }
}
