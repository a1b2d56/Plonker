package com.music.bitchord

import com.music.bitchord.data.DayMix
import com.music.bitchord.data.DayMix.Period
import com.music.bitchord.data.DayMixSkips
import com.music.bitchord.data.TopPicks
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.homeSong
import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.ShelfLayout
import com.music.bitchord.data.model.TopPick
import com.music.bitchord.data.model.TopPickKind
import com.music.bitchord.data.model.withoutExplicit
import java.time.LocalDateTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DayMixTest {
    private fun at(hour: Int, day: Int = 10) = DayMix.at(LocalDateTime.of(2026, 6, day, hour, 0))

    private fun item(number: Int, artist: String = "Artist $number") = ShelfItem(
        title = "Title $number", subtitle = "Song • $artist", thumbnailUrl = null,
        videoId = number.toString().padStart(11, '0'), browseId = null,
    )

    private val songs = (1..10).map { item(it) }
    private val feed = listOf(HomeShelf("Picks", songs))

    @Test
    fun localTimeChangesMixAtEachBoundaryAndNotAtMidnight() {
        assertEquals(Period.NIGHT, at(4).period)
        assertEquals(Period.MORNING, at(5).period)
        assertEquals(Period.MORNING, at(11).period)
        assertEquals(Period.AFTERNOON, at(12).period)
        assertEquals(Period.AFTERNOON, at(16).period)
        assertEquals(Period.EVENING, at(17).period)
        assertEquals(Period.EVENING, at(21).period)
        assertEquals(Period.NIGHT, at(22).period)
        assertEquals(at(22), at(2, day = 11))
        assertEquals(at(22).queue(feed), at(2, day = 11).queue(feed))
        assertNotEquals(at(5).queue(feed), at(5, day = 11).queue(feed))
    }

    @Test
    fun theCurrentMoodAndRecentlyHeardArtistsLeadTheMix() {
        val shelves = feed + listOf(
            HomeShelf("Morning energy", listOf(item(11))),
            HomeShelf("Afternoon focus", listOf(item(12))),
            HomeShelf("Evening chill", listOf(item(13))),
            HomeShelf("Midnight", listOf(item(14))),
            HomeShelf(YtMusicRepository.RECENT_TITLE, listOf(item(15))),
        )
        for ((hour, lead) in mapOf(9 to 11, 13 to 12, 18 to 13, 23 to 14)) {
            val mix = at(hour).queue(shelves)
            assertEquals(item(lead).videoId, mix.first().videoId)
            assertEquals(item(15).videoId, mix[1].videoId)
        }
    }

    @Test
    fun favoritesMoveUpButDislikesAndEarlySkipsStayOut() {
        val morning = at(7)
        val initial = morning.queue(feed)
        val liked = initial.last().videoId
        val skipped = initial.first().videoId
        val disliked = initial[2].videoId
        val ratings = mapOf(liked to LikeStatus.LIKE, skipped to LikeStatus.LIKE, disliked to LikeStatus.DISLIKE)
        val mix = morning.queue(feed, ratings, setOf(skipped))
        assertEquals(liked, mix.first().videoId)
        assertEquals(initial.filterNot { it.videoId in ratings }, mix.drop(1))
        assertEquals(initial, morning.queue(feed, mapOf(liked to LikeStatus.INDIFFERENT)))
    }

    @Test
    fun skipMemoryRespectsPrivacyAndTheTwentySecondCutoff() {
        val history = DayMixSkips()
        val now = LocalDateTime.of(2026, 6, 10, 20, 0)
        val id = songs.first().videoId!!
        history.onNext(id, 500L, historyPaused = true, now)
        history.onNext(id, -1L, historyPaused = false, now)
        history.onNext(id, 20_000L, historyPaused = false, now)
        history.onNext("content://local", 100L, historyPaused = false, now)
        assertTrue(history.skips.value.ids.isEmpty())
        history.onNext(id, 19_999L, historyPaused = false, now)
        assertEquals(setOf(id), history.skips.value.forMix(at(21)))
        assertEquals(setOf(id), history.skips.value.forMix(at(4, day = 11)))
        assertTrue(history.skips.value.forMix(at(5, day = 11)).isEmpty())
        history.clear()
        assertTrue(history.skips.value.forMix(at(21)).isEmpty())
    }

    @Test
    fun skipMemoryIsBoundedAndStartsFreshWithTheMorningMix() {
        val history = DayMixSkips()
        val now = LocalDateTime.of(2026, 6, 10, 4, 59)
        for (number in 1..101) history.onNext(item(number).videoId!!, 1_000L, false, now)
        assertEquals(100, history.skips.value.ids.size)
        assertFalse(item(1).videoId in history.skips.value.ids)
        val newId = item(102).videoId!!
        history.onNext(newId, 1_000L, false, now.plusMinutes(1))
        assertEquals(setOf(newId), history.skips.value.forMix(at(5)))
    }

    @Test
    fun mixSkipsNonTracksHiddenSongsAndRepeatedRecordings() {
        val bad = listOf(
            item(21).copy(videoId = "src:custom::123"),
            item(22).copy(videoId = null),
            item(23).copy(browseId = "VL123"),
            item(24).copy(isVideo = true),
            item(25).copy(isExplicit = true),
            item(26).copy(title = ""),
            item(27).copy(videoId = "content://media/local"),
        )
        val shelves = listOf(
            HomeShelf("Cards", songs + bad + songs + item(1).copy(videoId = item(28).videoId)),
            HomeShelf("Videos", listOf(item(29)), layout = ShelfLayout.VIDEO),
        ).withoutExplicit()
        val mix = at(9).queue(shelves)
        assertEquals(songs.size, mix.size)
        assertEquals(songs.map { it.title }.toSet(), mix.map { it.title }.toSet())
        assertEquals(mix.size, mix.distinctBy { it.videoId }.size)
        assertTrue(at(9).queue(listOf(HomeShelf("Too small", songs.take(5)))).isEmpty())
    }

    @Test
    fun repeatsAreSpacedAndPagingDoesNotChangeABuiltMix() {
        val lots = (0..100).map { item(it, artist = "Artist ${it % 10}") }
        val pages = lots.chunked(7).map { HomeShelf("Tracks", it) }
        val mix = at(13).queue(pages)
        assertEquals(25, mix.size)
        assertFalse(mix.zipWithNext().any { (a, b) -> a.artist == b.artist })
        assertTrue(mix.groupingBy { it.artist }.eachCount().values.all { it <= 3 })
        assertEquals(mix, at(13).queue(pages + HomeShelf("More", songs)))
        assertEquals(mix, at(13).queue(pages + HomeShelf("More", songs) + HomeShelf("Later", listOf(item(120)))))
    }

    @Test
    fun playingHomeCardsRetainsExplicitAndArtistMetadata() {
        val credits = listOf(ArtistRef("Artist", "UC1"), ArtistRef("Guest", "UC2"))
        val song = item(3).copy(isExplicit = true, channels = credits).homeSong()!!
        assertEquals(true, song.isExplicit)
        assertEquals(credits, song.artists)
        assertEquals("UC1", song.artistId)
        assertEquals("Artist 3", song.artist)
    }

    @Test
    fun theCardPlaysItsExactQueueWithoutAddingSongsToTheCachedPicks() = runTest {
        val queue = at(20).queue(feed)
        val card = TopPick(TopPickKind.DAY_MIX, mixSongs = queue)
        assertEquals(queue, TopPicks.queue(card).getOrThrow())
        val serialized = Json.encodeToString(card)
        assertFalse(serialized.contains(queue.first().videoId))
        assertFalse(serialized.contains("mixSongs"))
    }
}
