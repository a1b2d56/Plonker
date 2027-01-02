package com.music.bitchord

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.ui.LyricsLookupKey
import com.music.bitchord.ui.LyricsProviderEvents
import com.music.bitchord.ui.LyricsProviderState
import com.music.bitchord.ui.PlayerLyrics
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerLyricsTest {
    private val first = LyricsSource.LRCLIB
    private val other = LyricsSource.LASTWAVE
    private val key = LyricsLookupKey("a", setOf(first, other), listOf(first, other), false, "Title", "Artist", null, null)
    private val hit = LyricsRepository.Result(first, listOf(LyricLine(1_000, "First")))
    private val picked = LyricsRepository.Result(other, listOf(LyricLine(1_000, "Other")))

    @Test
    fun durationDuringLocalReadStartsOneFallbackLookup() = runTest {
        val read = CompletableDeferred<List<LyricLine>?>()
        val calls = mutableListOf<Long>()
        val player = PlayerLyrics(backgroundScope, { _, _ -> read.await() }, { _, _ -> }) { _, duration, _, _ ->
            calls += duration
            hit
        }
        val local = key.copy(localUri = "content://audio/1")
        player.load(local, 0)
        runCurrent()
        player.load(local, 123_000)
        runCurrent()
        assertTrue(calls.isEmpty())
        read.complete(null)
        runCurrent()
        player.load(local, 123_001)
        runCurrent()
        assertEquals(listOf(123_000L), calls)
        assertEquals(hit.lines, player.lines.value)
        assertTrue(player.checked.value)
    }

    @Test
    fun mediaStorePathArrivingLaterRetriesTheLocalLookup() = runTest {
        val paths = mutableListOf<String?>()
        val player = PlayerLyrics(backgroundScope, { _, path ->
            paths += path
            if (path == null) null else hit.lines
        }, { _, _ -> }) { _, _, _, _ -> error("no provider enabled") }
        val local = key.copy(sources = emptySet(), localUri = "content://media/external/audio/media/1")
        player.load(local, 0)
        runCurrent()
        assertNull(player.lines.value)
        val withPath = local.copy(localPath = "/storage/emulated/0/Music/Song.flac")
        player.load(withPath, 0)
        runCurrent()
        assertEquals(listOf(null, withPath.localPath), paths)
        assertEquals(hit.lines, player.lines.value)
    }

    @Test
    fun disablingProvidersStillReadsLocalLyricsAndFinishesMissesWhilePaused() = runTest {
        val local = key.copy(sources = emptySet(), localUri = "file:///song.flac")
        var reads = 0
        val player = PlayerLyrics(backgroundScope, { _, _ ->
            reads++
            if (reads == 1) hit.lines else null
        }, { _, _ -> }) { _, _, _, _ -> error("no provider enabled") }
        player.load(local, 0)
        assertFalse(player.checked.value)
        runCurrent()
        assertEquals(hit.lines, player.lines.value)
        assertTrue(player.checked.value)
        player.load(local.copy(localUri = "file:///other.flac"), 0)
        runCurrent()
        assertNull(player.lines.value)
        assertTrue(player.checked.value)
        player.load(local.copy(localUri = null), 0)
        runCurrent()
        assertTrue(player.checked.value)
        assertEquals(2, reads)
    }

    @Test
    fun embeddedLyricsNeedNeitherDurationNorNetwork() = runTest {
        val player = PlayerLyrics(backgroundScope, { _, _ -> hit.lines }, { _, _ -> }) { _, _, _, _ ->
            error("unexpected network lookup")
        }
        player.load(key.copy(localUri = "file:///local"), 0)
        runCurrent()
        assertEquals(hit.lines, player.lines.value)
        assertTrue(player.checked.value)
        assertNull(player.source.value)
    }

    @Test
    fun switchingToAnUnpreparedTrackClearsOldLinesAndRejectsLateEvents() = runTest {
        lateinit var old: LyricsProviderEvents
        var published: List<LyricLine>? = null
        val player = PlayerLyrics(backgroundScope, { _, _ -> null }, { _, lines -> published = lines }) { _, _, _, events ->
            old = events
            events.finished(first, hit)
            hit
        }
        player.load(key, 10_000)
        runCurrent()
        assertEquals(hit.lines, published)
        player.load(key.copy(videoId = "next"), 0)
        old.started(other)
        old.finished(other, picked)
        old.cancelled(first)
        runCurrent()
        assertFalse(player.checked.value)
        assertNull(player.lines.value)
        assertNull(player.source.value)
        assertNull(published)
        assertTrue(player.states.value.values.all { it == LyricsProviderState.NotFetched })
        player.load(null, 0)
        assertTrue(player.checked.value)
    }

    @Test
    fun userChoiceWinsOverSlowAutomaticResultAndDoubleTapsShareOneRequest() = runTest {
        val gate = CompletableDeferred<Unit>()
        var manual = 0
        val player = PlayerLyrics(backgroundScope, { _, _ -> null }, { _, _ -> }) { _, _, source, events ->
            if (source == null) {
                gate.await()
                events.finished(first, hit)
                hit
            } else {
                manual++
                events.finished(other, picked)
                picked
            }
        }
        player.load(key, 30_000)
        runCurrent()
        player.select(other)
        player.select(other)
        runCurrent()
        assertEquals(picked.lines, player.lines.value)
        gate.complete(Unit)
        runCurrent()
        assertEquals(other, player.source.value)
        player.select(first)
        assertEquals(hit.lines, player.lines.value)
        player.select(other)
        assertEquals(picked.lines, player.lines.value)
        assertEquals(1, manual)
    }

    @Test
    fun previewReusesTheResultWithoutPublishingUntilSelected() = runTest {
        val rows = listOf(LyricLine(0, "")) + (1..6).map { LyricLine(it * 1000L, "Row $it") }
        val result = picked.copy(lines = rows)
        val published = mutableListOf<List<LyricLine>?>()
        var requests = 0
        val player = PlayerLyrics(backgroundScope, { _, _ -> null }, { _, lines -> published += lines }) { _, _, source, events ->
            if (source == null) hit else {
                requests++
                events.finished(source, result)
                result
            }
        }
        player.load(key, 60_000)
        runCurrent()
        player.showPreview(other)
        player.showPreview(other)
        runCurrent()
        assertEquals(rows.slice(1..4), player.preview.value?.lines)
        assertEquals(LyricsProviderState.Found(LyricsRepository.Timing.LINE), player.states.value[other])
        assertEquals(first, player.source.value)
        assertEquals(hit.lines, published.last())
        player.showPreview(null)
        player.showPreview(other)
        player.select(other)
        runCurrent()
        assertNull(player.preview.value)
        assertEquals(rows, published.last())
        assertEquals(1, requests)
    }

    @Test
    fun dismissedPreviewDoesNotRestartACancelledAutomaticRequest() = runTest {
        val gate = CompletableDeferred<Unit>()
        val player = PlayerLyrics(backgroundScope, { _, _ -> null }, { _, _ -> }) { _, _, source, events ->
            assertNull(source)
            events.started(other)
            gate.await()
            events.cancelled(other)
            hit
        }
        player.load(key, 60_000)
        runCurrent()
        player.showPreview(other)
        player.showPreview(null)
        gate.complete(Unit)
        runCurrent()
        assertNull(player.preview.value)
        assertEquals(first, player.source.value)
        assertEquals(LyricsProviderState.NotFetched, player.states.value[other])
    }

    @Test
    fun previewAfterAFailedSwitchCannotReplaceLyricsOrFollowTheNextTrack() = runTest {
        var requests = 0
        val player = PlayerLyrics(backgroundScope, { _, _ -> null }, { _, _ -> }) { _, _, source, events ->
            when {
                source == null -> hit
                ++requests == 1 -> { events.cancelled(other); null }
                else -> { events.finished(other, picked); picked }
            }
        }
        player.load(key, 60_000)
        runCurrent()
        player.select(other)
        runCurrent()
        player.showPreview(other)
        runCurrent()
        assertEquals(picked.lines, player.preview.value?.lines)
        assertEquals(first, player.source.value)
        player.load(key.copy(videoId = "b"), 0)
        assertNull(player.preview.value)
    }

    @Test
    fun selectingARaceLoserRetriesOnceAndARecoverableFailureCanBeTappedAgain() = runTest {
        val gate = CompletableDeferred<Unit>()
        var retries = 0
        val player = PlayerLyrics(backgroundScope, { _, _ -> null }, { _, _ -> }) { _, _, source, events ->
            when {
                source == null -> {
                    events.started(other)
                    gate.await()
                    events.cancelled(other)
                    hit
                }
                ++retries == 1 -> {
                    events.cancelled(other)
                    null
                }
                else -> {
                    events.finished(other, picked)
                    picked
                }
            }
        }
        player.load(key, 1_000)
        runCurrent()
        player.select(other)
        assertEquals(0, retries)
        gate.complete(Unit)
        runCurrent()
        assertEquals(1, retries)
        assertEquals(LyricsProviderState.NotFetched, player.states.value[other])
        assertEquals(hit.lines, player.lines.value)
        player.select(other)
        runCurrent()
        assertEquals(2, retries)
        assertEquals(picked.lines, player.lines.value)
    }
}
