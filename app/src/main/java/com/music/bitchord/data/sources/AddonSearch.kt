package com.music.bitchord.data.sources

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Search the same enabled catalogues as Sources. YouTube has its own search tab. */
internal object AddonSearch {
    private const val LIMIT = 20
    private const val TIMEOUT_MS = 12_000L

    fun catalogues(active: List<MusicSource>): List<MusicSource> =
        active.filterNot { it.kind == SourceKind.YOUTUBE }.distinctBy { it.configId }

    private data class Release(
        val title: String,
        val artist: String,
        val album: String,
        val duration: String,
        val explicit: Boolean?,
    )

    /** One row for an identical release in the automatic group. Keep user servers independent. */
    fun visibleSongs(songs: List<Song>, configs: List<SourceConfig>): List<Song> {
        val enabled = SourceRegistry.enabledConfigs(configs).associateBy { it.id }
        val positions = mutableMapOf<Release, Int>()
        return buildList<Song> {
            for (song in songs) {
                val (source, track) = SourceRegistry.parseTrackKey(song.videoId) ?: continue
                val config = enabled[source] ?: continue
                if (track.isBlank() || config.kind == SourceKind.YOUTUBE) continue
                val album = song.albumName
                val duration = song.durationText
                if (!config.isAutomaticLossless || song.sourceQuality != "LOSSLESS" ||
                    album.isNullOrBlank() || duration.isNullOrBlank() || song.artist.isBlank() ||
                    song.title.isBlank()
                ) {
                    add(song)
                    continue
                }
                val key = Release(
                    song.title.trim().lowercase(), song.artist.trim().lowercase(),
                    album.trim().lowercase(), duration, song.isExplicit,
                )
                val position = positions.putIfAbsent(key, size)
                if (position == null) {
                    add(song)
                } else {
                    val previous = get(position)
                    if (song.sourceHiRes && !previous.sourceHiRes) set(position, song)
                }
            }
        }
    }

    /** An empty list means a completed search. No emission means every request failed. */
    fun results(
        sources: List<MusicSource>,
        query: String,
        timeoutMs: Long = TIMEOUT_MS,
    ): Flow<List<Song>> = flow {
        val term = query.trim()
        if (term.isEmpty()) return@flow
        val pages = List(sources.size) { emptyList<Song>() }.toMutableList()
        var answered = false
        channelFlow {
            sources.forEachIndexed { index, source ->
                launch(Dispatchers.IO) {
                    val rows = try {
                        withTimeoutOrNull(timeoutMs) { source.search(term, limit = LIMIT) }
                    } catch (_: Exception) {
                        ensureActive()
                        null
                    }
                    if (rows != null) send(index to rows.take(LIMIT))
                }
            }
        }.collect { (index, rows) ->
            answered = true
            if (rows.isNotEmpty()) {
                pages[index] = rows
                emit(interleave(pages))
            }
        }
        if (answered && pages.all { it.isEmpty() }) emit(emptyList())
    }

    // Keep the user's provider order even if a lower-ranked server answers first.
    private fun interleave(pages: List<List<Song>>): List<Song> = buildList {
        val seen = HashSet<String>()
        for (index in 0 until (pages.maxOfOrNull { it.size } ?: 0)) {
            for (page in pages) {
                val song = page.getOrNull(index) ?: continue
                if (seen.add(song.videoId)) add(song)
            }
        }
    }
}
