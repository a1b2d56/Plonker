package com.music.bitchord.playback

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isUnresolvedMatch
import com.music.bitchord.data.model.musicSearchText
import com.music.bitchord.data.model.normalizedArtistName

/** Compile the spoken or typed request once. Only matching rows need a sort key. */
internal class OfflineSongQuery(query: String) {
    private val words = query.carSearchWords()
    private val longWords = words.any { it.length > 2 }
    private val terms = words.map { word ->
        Term(word, !longWords || word.length > 2, word.any { Character.UnicodeScript.of(it.code) in UNSPACED_SCRIPTS })
    }

    private data class Term(val text: String, val required: Boolean, val unspaced: Boolean)

    /** A null score is a miss. Short words like "by" help rank matches but needn't be in the title. */
    fun score(song: Song): Int? {
        if (terms.isEmpty() || song.isUnresolvedMatch) return null
        val fields = song.musicSearchText().carSearchWords()
        var hits = 0
        for (term in terms) {
            val found = fields.any { if (term.unspaced) term.text in it else it.startsWith(term.text) }
            if (found) hits++ else if (term.required) return null
        }
        // A voice request starts playing the first hit. Prefer the named song over its album.
        val title = song.title.carSearchWords()
        val startsWithTitle = title.isNotEmpty() && title.size <= words.size && title.indices.all { title[it] == words[it] }
        return hits + if (startsWithTitle) 1 else 0
    }

    fun results(songs: Sequence<Song>, limit: Int): List<Song> {
        if (terms.isEmpty() || limit <= 0) return emptyList()
        return songs.mapNotNull { song -> score(song)?.let { it to song } }
            .sortedByDescending { it.first }
            .map { it.second }
            .distinctBy { it.videoId }
            .take(limit)
            .toList()
    }
}

private val MATCH_SEPARATORS = Regex("""[\s\p{P}]+""")
private val APOSTROPHE = Regex("""(?<=[\p{L}\p{N}])['‘’ʼ＇](?=[\p{L}\p{N}])""")
private val UNSPACED_SCRIPTS = setOf(
    Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA,
    Character.UnicodeScript.THAI, Character.UnicodeScript.LAO, Character.UnicodeScript.KHMER,
    Character.UnicodeScript.MYANMAR,
)

internal fun String.carSearchWords(): List<String> =
    normalizedArtistName(this).replace(APOSTROPHE, "").split(MATCH_SEPARATORS).filter { it.isNotEmpty() }
