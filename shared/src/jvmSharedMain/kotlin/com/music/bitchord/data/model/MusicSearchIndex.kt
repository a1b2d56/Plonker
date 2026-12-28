package com.music.bitchord.data.model

/** One index per ordered snapshot. Keep duplicate tracks and the caller's original row identities. */
class MusicSearchIndex<T>(private val rows: List<T>, text: (T) -> String) {
    private val terms = rows.map { musicSearchTerm(text(it)) }

    fun matching(query: String): List<T> {
        val search = musicSearchTerm(query)
        if (search.isEmpty()) return rows
        val words = search.split(' ')
        return rows.filterIndexed { index, _ -> words.all { it in terms[index] } }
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
