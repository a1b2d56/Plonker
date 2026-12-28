package com.music.bitchord.data.model

/** One index per ordered snapshot. Keep duplicate tracks and the caller's original row identities. */
class MusicSearchIndex<T>(private val rows: List<T>, text: (T) -> String) {
    private val terms = rows.map { normalizedArtistName(text(it)) }

    fun matching(query: String): List<T> {
        val search = normalizedArtistName(query)
        if (search.isEmpty()) return rows
        val words = search.split(' ')
        return rows.filterIndexed { index, _ -> words.all { it in terms[index] } }
    }
}

fun Song.musicSearchText(): String = buildString {
    append(title).append(' ').append(artist)
    artists.forEach { append(' ').append(it.name) }
    albumName?.let { append(' ').append(it) }
}
