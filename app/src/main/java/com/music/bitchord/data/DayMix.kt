package com.music.bitchord.data

import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.ShelfLayout
import com.music.bitchord.data.model.Song
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

/** Preserve the same credits and explicit badge when playing a card or including it in a mix. */
internal fun ShelfItem.homeSong(): Song? = videoId?.let { id ->
    Song(
        videoId = id,
        title = title,
        artist = InnertubeParser.artistFromSubtitle(subtitle),
        thumbnailUrl = thumbnailUrl,
        artistId = channels.firstOrNull()?.browseId,
        artists = channels,
        isExplicit = true.takeIf { isExplicit },
        isVideo = isVideo,
    )
}

/** A time-of-day mix built only from songs the listener is allowed to see on Home. */
internal data class DayMix(val date: LocalDate, val period: Period) {
    enum class Period(words: String) {
        MORNING("morning|energy|upbeat|sunrise|wake up|workout|feel.good|happy"),
        AFTERNOON("afternoon|focus|study|flow|daytime|drive|instrumental|work"),
        EVENING("evening|sunset|chill|unwind|romantic|acoustic|soul"),
        NIGHT("night|midnight|lo.fi|sleep|dream|ambient|piano|quiet");

        val mood = Regex("""\b(?:$words)\b""", RegexOption.IGNORE_CASE)
    }

    private data class Candidate(
        val song: Song,
        val artist: String,
        val recent: Boolean,
        val themed: Boolean,
        val shuffleOrder: Int,
    )

    fun queue(shelves: List<HomeShelf>): List<Song> {
        // Keep the cost fixed as Home pages in. The same listening window gives the same queue.
        val seed = date.toEpochDay() * Period.entries.size + period.ordinal
        val cards = shelves.asSequence().take(MAX_SHELVES).filterNot { it.layout == ShelfLayout.VIDEO }
            .flatMap { shelf ->
                val recent = shelf.title == YtMusicRepository.RECENT_TITLE
                val themed = period.mood.containsMatchIn(shelf.title)
                shelf.items.asSequence().take(24).mapNotNull { item ->
                    if (item.browseId != null || item.isVideo || item.title.isBlank() ||
                        !catalogueId.matches(item.videoId.orEmpty())
                    ) return@mapNotNull null
                    val song = item.homeSong() ?: return@mapNotNull null
                    val artist = song.artist.trim().lowercase().ifBlank { return@mapNotNull null }
                    // A duplicate on a newly loaded shelf must not reshuffle every other track.
                    val order = Random(seed xor song.videoId.hashCode().toLong()).nextInt()
                    Candidate(song, artist, recent, themed || period.mood.containsMatchIn(song.title), order)
                }
            }.toList()
        val recentArtists = cards.filter { it.recent }.mapTo(hashSetOf()) { it.artist }
        val ranked = cards
            .sortedWith(compareByDescending<Candidate> { it.themed }
                .thenByDescending { it.artist in recentArtists }
                .thenByDescending { it.recent }
                .thenBy { it.shuffleOrder })
            .distinctBy { it.song.videoId }
            .distinctBy { it.artist to it.song.title.trim().lowercase() }
        // Spread an artist's appearances across the queue, even when one shelf is all theirs.
        val artists = ranked.groupBy { it.artist }.values
        val mix = buildList<Song> {
            var lastArtist: String? = null
            for (round in 0..2) {
                for (tracks in artists) {
                    val next = tracks.getOrNull(round) ?: continue
                    if (lastArtist == next.artist) continue
                    add(next.song)
                    lastArtist = next.artist
                    if (size == 25) return@buildList
                }
            }
        }
        return mix.takeIf { it.size >= 6 }.orEmpty()
    }

    companion object {
        const val MAX_SHELVES = 16
        private val catalogueId = Regex("[A-Za-z0-9_-]{11}")

        fun at(now: LocalDateTime): DayMix {
            val period = when (now.hour) {
                in 5..11 -> Period.MORNING
                in 12..16 -> Period.AFTERNOON
                in 17..21 -> Period.EVENING
                else -> Period.NIGHT
            }
            // Midnight belongs to the previous evening's night mix.
            return DayMix(now.minusHours(5).toLocalDate(), period)
        }
    }
}
