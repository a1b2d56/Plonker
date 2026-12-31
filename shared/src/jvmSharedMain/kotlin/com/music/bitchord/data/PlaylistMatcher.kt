package com.music.bitchord.data

import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.TrackMatcher
import com.music.bitchord.data.sources.TrackMatcher.Target
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

/** Metadata searches shared by playlist files and connected music libraries. */
object PlaylistMatcher {
    private val languages = listOf(
        "Tamil", "Telugu", "Kannada", "Malayalam", "Hindi",
        "English", "Punjabi", "Marathi", "Bengali", "Bhojpuri", "Gujarati",
    )

    private suspend fun search(query: String): List<Song> =
        YtMusicRepository.search(query, SearchFilter.SONGS).getOrNull()
            ?.filterIsInstance<SearchResult.Track>()?.map { it.song }.orEmpty()

    private suspend fun lookup(target: Target, language: String?, search: suspend (String) -> List<Song>): Song? {
        if (target.title.isBlank()) return null
        val query = listOfNotNull(target.title, target.artist, language).filter { it.isNotBlank() }.joinToString(" ")
        val ranked = TrackMatcher.ranked(search(query), target)
        if (language == null) return ranked.firstOrNull()
        // A language preference can break ties only among plausible matches.
        val others = languages.filterNot { it.equals(language, ignoreCase = true) }
        return ranked.firstOrNull { song ->
            val text = "${song.title} ${song.artist} ${song.albumName.orEmpty()}"
            others.none {
                text.contains("($it)", true) || text.contains("$it version", true) || text.contains("$it song", true)
            }
        } ?: ranked.firstOrNull()
    }

    /** One result slot per input row. Repeats share a search, including when no track matches. */
    suspend fun matchAll(
        targets: List<Target>,
        language: String? = null,
        onProgress: (Int, Int) -> Unit,
    ): List<Song?> = resolve(targets, language, onProgress, ::search)

    internal suspend fun resolve(
        targets: List<Target>,
        language: String?,
        onProgress: (Int, Int) -> Unit,
        search: suspend (String) -> List<Song>,
    ): List<Song?> {
        val results = MutableList<Song?>(targets.size) { null }
        var completed = 0
        forEachMatch(targets, language, search) { positions, song ->
            positions.forEach { results[it] = song }
            completed += positions.size
            onProgress(completed, targets.size)
        }
        return results
    }

    /** Update every occurrence of a recording together as soon as its search finishes. */
    suspend fun matchRows(targets: List<Target>, onMatch: (List<Int>, Song?) -> Unit) =
        forEachMatch(targets, null, ::search, onMatch)

    internal suspend fun forEachMatch(
        targets: List<Target>,
        language: String?,
        search: suspend (String) -> List<Song>,
        onMatch: (List<Int>, Song?) -> Unit,
    ): Unit = coroutineScope {
        val distinct = targets.indices.groupBy { targets[it] }.entries.toList()
        val next = AtomicInteger()
        val lock = Mutex()
        // Keep at most four searches in flight even for a library with thousands of rows.
        List(minOf(4, distinct.size)) {
            async {
                while (true) {
                    ensureActive()
                    val (target, positions) = distinct.getOrNull(next.getAndIncrement()) ?: break
                    val song = withContext(Dispatchers.IO) { lookup(target, language, search) }
                    lock.withLock { onMatch(positions, song) }
                }
            }
        }.awaitAll()
    }
}
