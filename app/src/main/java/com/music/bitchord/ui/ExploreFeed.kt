package com.music.bitchord.ui

import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.UiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** Owned by the view model on the main dispatcher. Covers belong to one listener and grid. */
internal class ExploreFeed(
    private val scope: CoroutineScope,
    private val categories: suspend () -> Result<List<MoodGenreSection>>,
    private val artwork: suspend (MoodGenre) -> String?,
    private val errorMessage: (Throwable?) -> String,
) {
    private val _state = MutableStateFlow<UiState<List<MoodGenreSection>>>(UiState.Loading)
    val state = _state.asStateFlow()
    private var requested = false
    private var request: Job? = null
    private var covers: Job? = null

    init {
        // Both phone and TV subscribe when the grid opens. Avoid loading it alongside Home.
        scope.launch {
            _state.subscriptionCount.collect { count ->
                if (count > 0 && !requested) load()
            }
        }
    }

    fun reset() {
        request?.cancel()
        covers?.cancel()
        requested = false
        _state.value = UiState.Loading
        if (_state.subscriptionCount.value > 0) load()
    }

    fun load() {
        requested = true
        _state.value = UiState.Loading
        scope.launch(start = CoroutineStart.UNDISPATCHED) { refresh() }
    }

    suspend fun refresh() = coroutineScope {
        requested = true
        request?.cancel()
        request = coroutineContext.job
        val result = categories()
        ensureActive()
        val sections = result.getOrNull()
        if (sections.isNullOrEmpty()) {
            if (_state.value !is UiState.Success) _state.value = UiState.Error(errorMessage(result.exceptionOrNull()))
            return@coroutineScope
        }

        covers?.cancelAndJoin()
        ensureActive()
        val previous = (_state.value as? UiState.Success)?.data.orEmpty()
            .flatMap { it.items }
            .associate { (it.browseId to it.params) to it.thumbnailUrl }
        val pending = ArrayDeque<Pair<Int, Int>>()
        val grid = sections.mapIndexed { sectionIndex, section ->
            section.copy(items = section.items.mapIndexed { itemIndex, item ->
                val url = item.thumbnailUrl ?: previous[item.browseId to item.params]
                if (url == null) pending.addLast(sectionIndex to itemIndex)
                if (url == item.thumbnailUrl) item else item.copy(thumbnailUrl = url)
            })
        }
        _state.value = UiState.Success(grid)

        // One worker per available slot. The repository moves each network call to IO.
        covers = scope.launch {
            repeat(minOf(4, pending.size)) {
                launch worker@{
                    while (pending.isNotEmpty()) {
                        ensureActive()
                        val (section, index) = pending.removeFirst()
                        val url = artwork(grid[section].items[index]) ?: continue
                        ensureActive()
                        val current = (_state.value as? UiState.Success)?.data ?: return@worker
                        val items = current[section].items.toMutableList()
                        items[index] = items[index].copy(thumbnailUrl = url)
                        val updated = current.toMutableList()
                        updated[section] = current[section].copy(items = items)
                        _state.value = UiState.Success(updated)
                    }
                }
            }
        }
    }
}
