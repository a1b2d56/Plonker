package com.music.bitchord.data.model

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** One index per ordered snapshot. Keep duplicate tracks and the caller's original row identities. */
class MusicSearchIndex<T>(private val rows: List<T>, text: (T) -> String) {
    private val terms = rows.map { musicSearchTerm(text(it)) }

    fun matching(query: String): List<T> = findMatches(query) {}

    suspend fun matchingInBackground(query: String): List<T> = withContext(Dispatchers.Default) {
        findMatches(query) { ensureActive() }
    }

    private inline fun findMatches(query: String, checkActive: () -> Unit): List<T> {
        if (query.isBlank()) return rows
        val search = musicSearchTerm(query)
        if (search.isEmpty()) return rows
        val words = search.split(' ')
        return rows.filterIndexed { index, _ ->
            if (index % 128 == 0) checkActive()
            val term = terms[index]
            words.all { it in term }
        }
    }
}

// A missing apostrophe or slash is common when typing on a phone. Only remove
// punctuation inside a word, keeping symbols such as "+" and "#" searchable.
private val insideWord = Regex("""(?<=[\p{L}\p{N}])['‘’ʼ＇/／.‐‑‒–—-](?=[\p{L}\p{N}])""")

private fun musicSearchTerm(text: String): String = normalizedArtistName(text).replace(insideWord, "")

fun Song.musicSearchText(): String = buildString {
    append(title).append(' ').append(artist)
    artists.forEach { append(' ').append(it.name) }
    albumName?.let { append(' ').append(it) }
}
