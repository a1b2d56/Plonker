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

    suspend fun match(target: Target): Song? = lookup(target, null, ::search)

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
    ): List<Song?> = coroutineScope {
        val counts = targets.groupingBy { it }.eachCount()
        val distinct = counts.keys.toList()
        val next = AtomicInteger()
        val results = mutableMapOf<Target, Song?>()
        val lock = Mutex()
        var completed = 0
        // Keep at most four searches in flight even for a library with thousands of rows.
        List(minOf(4, distinct.size)) {
            async {
                while (true) {
                    ensureActive()
                    val target = distinct.getOrNull(next.getAndIncrement()) ?: break
                    val song = withContext(Dispatchers.IO) { lookup(target, language, search) }
                    lock.withLock {
                        results[target] = song
                        completed += counts.getValue(target)
                        onProgress(completed, targets.size)
                    }
                }
            }
        }.awaitAll()
        targets.map(results::get)
    }
}
