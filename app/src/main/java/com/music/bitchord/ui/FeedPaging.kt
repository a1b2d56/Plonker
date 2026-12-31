package com.music.bitchord.ui

import com.music.bitchord.data.model.HomeFeed
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.withoutRepeatsOf
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A list still near its end must not automatically retry a failed page. */
internal fun UiState<Int>?.canLoadPage(retry: Boolean): Boolean = when (this) {
    is UiState.Success -> !retry
    is UiState.Error -> retry
    UiState.Loading, null -> false
}

internal enum class HomeRecovery { KEEP, LOAD, REFRESH }

/** Called once on reconnect after the visible page's first request settles. */
internal fun homeRecovery(
    home: UiState<List<HomeShelf>>,
    cached: Boolean,
    selectedChip: UiState<List<HomeShelf>>?,
): HomeRecovery = when {
    // A refresh targets the selected chip. A full load would clear the selection.
    selectedChip is UiState.Success -> HomeRecovery.KEEP
    selectedChip != null -> HomeRecovery.REFRESH
    home !is UiState.Success -> HomeRecovery.LOAD
    cached -> HomeRecovery.REFRESH
    else -> HomeRecovery.KEEP
}

/** One instance per feed, confined to the view model's main dispatcher. */
internal class HomePager {
    private class Cursor(val token: String)
    private var cursor: Cursor? = null
    private val consumed = mutableSetOf<String>()
    private val _state = MutableStateFlow<UiState<Int>?>(null)
    val state = _state.asStateFlow()

    fun reset(firstToken: String? = null) {
        consumed.clear()
        advance(firstToken)
    }

    private fun advance(token: String?) {
        cursor = token?.takeIf { it.isNotBlank() && it !in consumed }?.let(::Cursor)
        // An empty or duplicate-only page still advances the list's paging effect.
        _state.value = cursor?.let { UiState.Success(consumed.size + 1) }
    }

    suspend fun next(
        retry: Boolean,
        describe: (Throwable) -> String,
        fetch: suspend (String) -> Result<HomeFeed>,
    ): HomeFeed? {
        val current = cursor ?: return null
        val previous = _state.value
        if (!previous.canLoadPage(retry)) return null
        _state.value = UiState.Loading
        try {
            val result = fetch(current.token)
            currentCoroutineContext().ensureActive()
            // A replacement first page can issue exactly the same token.
            if (cursor !== current) return null
            val page = result.getOrElse {
                _state.value = UiState.Error(describe(it))
                return null
            }
            consumed += current.token
            advance(page.continuation)
            return page
        } finally {
            if (cursor === current && _state.value is UiState.Loading) _state.value = previous
        }
    }
}

/** Derive titles from the shelves that actually made it onto this feed. */
internal fun List<HomeShelf>.newHomeShelves(existing: List<HomeShelf> = emptyList()): List<HomeShelf> {
    val titles = existing.mapTo(HashSet()) { it.title.trim().lowercase() }
    return filter { it.items.isNotEmpty() && titles.add(it.title.trim().lowercase()) }
        .withoutRepeatsOf(existing)
}
