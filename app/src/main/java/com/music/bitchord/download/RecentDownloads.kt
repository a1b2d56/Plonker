package com.music.bitchord.download

import com.music.bitchord.data.model.Song

/**
 * A video and its matched audio can point to the same download. Hiding either
 * should hide the file. Check availability only until the shelf is full.
 */
internal fun recentDownloads(
    metadata: Collection<SavedSongMetadata>,
    saved: Map<String, String>,
    allow: ((Song) -> Boolean)?,
    available: (String) -> Boolean,
): List<Song> {
    val files = metadata.asSequence()
        .filter { it.videoId.isNotBlank() && it.uri.isNotBlank() && saved[it.videoId] == it.uri }
        .sortedByDescending { it.dateAddedSeconds ?: 0L }
        .groupBy { it.uri }
    // Grouping preserves the order of the newest alias. Materialise only
    // the rows needed for this shelf, even with a large download library.
    return buildList {
        for ((uri, aliases) in files) {
            if (allow != null && aliases.any { !allow(it.toSong()) }) continue
            if (!available(uri)) continue
            add(aliases.first().toSong())
            if (size == 20) break
        }
    }
}
