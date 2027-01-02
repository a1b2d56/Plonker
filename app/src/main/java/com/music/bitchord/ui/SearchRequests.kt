package com.music.bitchord.ui

import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.YouTubeLink
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull

/** Separate anonymous and account results, including any continuation tokens. */
internal data class SearchKey(val query: String, val filter: SearchFilter, val anonymous: Boolean) {
    val isLink = YouTubeLink.containsUrl(query)

    fun isPrefixOf(other: SearchKey): Boolean =
        !isLink && !other.isLink && filter == other.filter && anonymous == other.anonymous &&
            other.query.startsWith(query, ignoreCase = true)
}

/** Each action has its own identity, even when the user retypes or resubmits the same query. */
internal class SearchRequests {
    sealed interface Action
    class Edit(val text: String) : Action
    class Submit(val key: SearchKey, val recordHistory: Boolean) : Action

    private val current = MutableStateFlow<Action?>(null)
    // Null tells collectLatest to cancel work when the other kind of action takes over.
    val edits = current.map { it as? Edit }
    val submissions = current.map { it as? Submit }

    fun isCurrent(action: Action) = current.value === action

    /** A Library filter may require a session even when the original query was anonymous. */
    fun continueRecording(text: String, historyAllowed: Boolean): Boolean {
        val previous = current.value as? Submit ?: return false
        return historyAllowed && previous.recordHistory && previous.key.query == text.trim()
    }

    fun clear() {
        current.value = null
    }

    fun edit(text: String) {
        // Keep the local submit action, but don't pass a shared URL to autocomplete or typeahead.
        current.value = if (YouTubeLink.containsUrl(text)) null else Edit(text)
    }

    fun submit(text: String, filter: SearchFilter, recordHistory: Boolean) {
        // Only the account's own library requires authentication for every lookup.
        val anonymous = !filter.requiresAuth && !recordHistory
        current.value = Submit(SearchKey(text.trim(), filter, anonymous), recordHistory)
    }
}

/** One deadline per visible page, including any retries made by the repository. */
internal suspend fun <T> searchWithDeadline(fetch: suspend () -> Result<T>): Result<T> =
    withTimeoutOrNull(15_000L) { fetch() } ?: Result.failure(java.net.SocketTimeoutException())
