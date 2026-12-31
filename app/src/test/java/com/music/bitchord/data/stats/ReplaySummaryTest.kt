package com.music.bitchord.data.stats

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReplaySummaryTest {
    private val today = LocalDate.of(2026, 1, 2) // Friday

    @Test
    fun songInfoIncludesSavedMonthsAndPeersWithoutCountingOtherUploads() {
        val song = Song("id", "Song", "Artist", null, localUri = "content://downloads/1")
        val earlier = TrackEntry("id", "Old title", ms = 60_000, plays = 1, last = 100)
        val later = TrackEntry("id", "Song", "Artist", ms = 180_000, plays = 2, last = 300)
        val otherUpload = later.copy(id = "other", last = 500)
        val buckets = sequenceOf(
            StoredBucket(month = "2025-12", tracks = listOf(earlier)),
            StoredBucket(month = "2026-01", tracks = listOf(later, otherUpload)),
            StoredBucket(month = "2026-01", tracks = listOf(earlier.copy(ms = 7_000, plays = 0, last = 250))),
        )
        assertEquals(TrackListening(3, 247_000, 300), ListeningStats.listeningFor(song, buckets))
        assertEquals(1, earlier.plays)
        assertEquals(180_000L, later.ms)
    }

    @Test
    fun songInfoMatchesFilesByTitleAndArtistAcrossDifferentStorageUris() {
        val song = Song("content://media/42", "Song", "Artist", null)
        val own = TrackEntry(song.videoId, song.title, song.artist, ms = 80, plays = 1)
        val peer = own.copy(id = "file:///music/song.mp3", artist = "ARTIST", ms = 90, last = 40)
        val reusedUri = own.copy(title = "Other song", last = 50)
        val bucket = StoredBucket(month = "2026-01", tracks = listOf(own, peer, reusedUri))
        assertEquals(TrackListening(2, 170, 40), ListeningStats.listeningFor(song, sequenceOf(bucket)))
    }

    @Test
    fun songInfoKeepsShortListensAndDoesNotInventDatesOrEmptyHistory() {
        val song = Song("id", "Song", "Artist", null)
        val partial = TrackEntry("id", ms = 9_000)
        fun history(vararg tracks: TrackEntry) = sequenceOf(StoredBucket(month = "2026-01", tracks = tracks.toList()))
        assertEquals(TrackListening(0, 9_000, null), ListeningStats.listeningFor(song, history(partial)))
        assertNull(ListeningStats.listeningFor(song, history(TrackEntry("id", last = 500))))
        assertNull(ListeningStats.listeningFor(song, history(partial.copy(id = "other"))))
        assertNull(ListeningStats.listeningFor(song.copy(videoId = ""), history(partial.copy(id = ""))))
    }

    @Test
    fun busiestDayMergesLocalPlaysAcrossPhonesAndReturnsThePlayableChartSong() {
        fun track(id: String, title: String, ms: Long) = TrackEntry(
            id, title, "Artist", ms = ms, plays = 1,
            days = mutableMapOf(today.toString() to DayStats(ms, 1)),
        )
        val local = track("content://media/42", "Song", 60)
        val peer = track("file:///other/song.flac", "SONG", 60)
        val other = track("radio", "Other", 100)
        val episode = track("episode", "Podcast", 900).copy(podcast = true)
        val buckets = listOf(
            StoredBucket(month = "2026-01", tracks = listOf(local, other)),
            StoredBucket(month = "2026-01", tracks = listOf(peer, episode)),
        )
        val year = ListeningStats.MergedBucket(ReplayPeriod.THIS_YEAR, today)
        buckets.forEach(year::add)
        val songs = year.toSummary().songs
        assertEquals(local.id, ListeningStats.busiestDaySong(today.toString(), buckets, songs)?.videoId)
        assertNull(ListeningStats.busiestDaySong("2026-01-01", buckets, songs))
    }

    @Test
    fun weeklyCalendarIncludesMondayThroughTodayAcrossNewYear() {
        val week = ListeningStats.MergedBucket(ReplayPeriod.THIS_WEEK, today)
        week.add(StoredBucket(month = "2025-12", days = mapOf(28 to 999L, 29 to 10L, 31 to 20L)))
        week.add(StoredBucket(month = "2026-01", days = mapOf(1 to 40L, 2 to 30L, 3 to 999L)))
        week.add(StoredBucket(month = "2026-01", days = mapOf(2 to 15L)))
        val summary = week.toSummary()
        // Calendar totals also include plays no longer on the track chart.
        assertEquals(115L, summary.totalMs)
        assertEquals("2026-01-02", summary.busiestDay)
        assertEquals(45L, summary.busiestDayMs)
        assertEquals(4, week.days.size)
    }

    @Test
    fun weeklyChartsReadOldLocalDigitsAndExcludeOtherDays() {
        val breakdown = mutableMapOf(
            "2025-١٢-٢٩" to DayStats(50, 1),
            "2025-12-29" to DayStats(70, 2),
            "2025-12-28" to DayStats(400, 3),
        )
        val month = StoredBucket(
            month = "2025-12",
            tracks = listOf(TrackEntry("id", artist = "Singer", ms = 520, plays = 6, days = breakdown)),
            artists = listOf(NameEntry(name = "Singer", ms = 520, plays = 6, days = breakdown)),
            albums = listOf(NameEntry(name = "Album", ms = 520, plays = 6, days = breakdown)),
            days = mapOf(29 to 120L, 28 to 400L),
        )
        val week = ListeningStats.MergedBucket(ReplayPeriod.THIS_WEEK, today)
        week.add(month)
        val result = week.toSummary()
        assertEquals(120L, result.songs.single().ms)
        assertEquals(3, result.totalPlays)
        assertEquals(120L, result.artists.single().ms)
        assertEquals(3, result.albums.single().plays)
        assertEquals("2025-12-29", result.busiestDay)
    }

    @Test
    fun repeatedMergesDoNotModifyTheSourceMonthOrItsDailyCounters() {
        val day = DayStats(80, 1)
        val track = TrackEntry("a", ms = 80, plays = 1, days = mutableMapOf("2026-01-02" to day))
        val bucket = StoredBucket(month = "2026-01", tracks = listOf(track), days = mapOf(2 to 80L))
        for (period in ReplayPeriod.entries) {
            val chart = ListeningStats.MergedBucket(period, today)
            repeat(2) { chart.add(bucket) }
            val result = chart.toSummary()
            assertEquals(160L, result.songs.single().ms)
            assertEquals(2, result.totalPlays)
            assertEquals(DayStats(80, 1), day)
        }
    }

    @Test
    fun legacyMonthlyTotalsDoNotFillAWeekWithNoListens() {
        val week = ListeningStats.MergedBucket(ReplayPeriod.THIS_WEEK, today)
        week.add(StoredBucket(
            month = "2025-12",
            tracks = listOf(TrackEntry("old", ms = 900, plays = 1)),
            days = mapOf(6 to 900L, 32 to 99L),
        ))
        val result = week.toSummary()
        assertTrue(result.songs.isEmpty())
        assertEquals(0L, result.totalMs)
        assertNull(result.busiestDay)
    }
}
