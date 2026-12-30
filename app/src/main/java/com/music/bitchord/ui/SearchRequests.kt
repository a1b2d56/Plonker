package com.music.bitchord.ui

import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterIsInstance

internal fun UiState<Int>?.canLoadSearchPage(retry: Boolean): Boolean = when (this) {
    is UiState.Success -> !retry
    is UiState.Error -> retry
    UiState.Loading, null -> false
}

/** Separate anonymous and account results, including any continuation tokens. */
internal data class SearchKey(val query: String, val filter: SearchFilter, val anonymous: Boolean) {
    fun isPrefixOf(other: SearchKey): Boolean =
        filter == other.filter && anonymous == other.anonymous && other.query.startsWith(query, ignoreCase = true)
}

/** Each action has its own identity, even when the user retypes or resubmits the same query. */
internal class SearchRequests {
    sealed interface Action
    class Edit(val text: String) : Action
    class Submit(val key: SearchKey) : Action

    private val current = MutableStateFlow<Action?>(null)
    val edits = current.filterIsInstance<Edit>()
    val submissions = current.filterIsInstance<Submit>()

    fun isCurrent(action: Action) = current.value === action

    fun clear() {
        current.value = null
    }

    fun edit(text: String) {
        current.value = Edit(text)
    }

    fun submit(text: String, filter: SearchFilter, recordHistory: Boolean) {
        // Only the account's own library requires authentication for every lookup.
        val anonymous = !filter.requiresAuth && !recordHistory
        current.value = Submit(SearchKey(text.trim(), filter, anonymous))
    }
}
