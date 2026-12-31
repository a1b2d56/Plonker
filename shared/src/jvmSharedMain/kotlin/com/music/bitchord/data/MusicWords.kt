package com.music.bitchord.data

/**
 * A word begins with a letter or number. Keep vowel signs, viramas and joiners inside it.
 * Consume detached marks with the separator so emoji and stray joiners cannot match a track.
 */
internal val MUSIC_WORD_SEPARATORS = Regex("""^[^\p{L}\p{N}]+|[^\p{L}\p{N}\p{M}\u200C\u200D][^\p{L}\p{N}]*""")
