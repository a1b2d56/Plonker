package com.music.bitchord.data.lyrics

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LyricsRepositoryIdentifyTest {

    private val wordLine = listOf(
        LyricLine(
            timeMs = 1_000L,
            text = "hello",
            words = listOf(LyricWord(1_000L, 1_500L, "hello")),
        ),
    )

    @Test
    fun `non-ISRC sources run without waiting for identify and cancel pending identify on win`() = runBlocking {
        val identifyStarted = CompletableDeferred<Unit>()
        val identifyCancelled = CompletableDeferred<Unit>()

        val result = withTimeout(1_000L) {
            LyricsRepository.lyricsWith(
                videoId = "non-isrc-wins-before-identify",
                title = "Track",
                artist = "Artist",
                durationMs = 180_000L,
                sources = setOf(LyricsSource.BETTER_LYRICS, LyricsSource.BINI_LYRICS),
                order = listOf(LyricsSource.BETTER_LYRICS, LyricsSource.BINI_LYRICS),
                rememberMisses = false,
                identifyTrack = { _, _, _, _ ->
                    identifyStarted.complete(Unit)
                    try {
                        awaitCancellation()
                    } catch (t: Throwable) {
                        identifyCancelled.complete(Unit)
                        throw t
                    }
                },
                fetchSource = { source, _, _, _, _, _, _, _, _ ->
                    if (source == LyricsSource.BETTER_LYRICS) {
                        identifyStarted.await()
                        wordLine
                    } else {
                        null
                    }
                },
            )
        }

        assertEquals(LyricsSource.BETTER_LYRICS, result?.source)
        withTimeout(1_000L) { identifyCancelled.await() }
    }

    @Test
    fun `identify runs once and supplies recording ISRC and hit to ISRC-aware sources`() = runBlocking {
        val identifyGate = CompletableDeferred<Unit>()
        val identifyCalls = AtomicInteger(0)
        val nonIsrcFetchedBeforeIdentifyFinished = CompletableDeferred<Boolean>()
        val receivedIsrcs = mutableMapOf<LyricsSource, String?>()
        var biniReceivedHit: BiniLyrics.Hit? = null
        val expectedHit = BiniLyrics.Hit(
            isrc = "USABC2600001",
            lyricsUrl = "https://lrc.red/s/USABC2600001.ttml",
        )

        val result = withTimeout(1_000L) {
            coroutineScope {
                val lookup = async {
                    LyricsRepository.lyricsWith(
                        videoId = "shared-identify-isrc-test",
                        title = "Song",
                        artist = "Singer",
                        durationMs = 200_000L,
                        sources = setOf(
                            LyricsSource.LRC_RED,
                            LyricsSource.BINI_LYRICS,
                            LyricsSource.LYRICS_PLUS,
                            LyricsSource.BETTER_LYRICS,
                        ),
                        order = listOf(
                            LyricsSource.LRC_RED,
                            LyricsSource.BINI_LYRICS,
                            LyricsSource.LYRICS_PLUS,
                            LyricsSource.BETTER_LYRICS,
                        ),
                        rememberMisses = false,
                        identifyTrack = { _, _, _, _ ->
                            identifyCalls.incrementAndGet()
                            identifyGate.await()
                            expectedHit
                        },
                        fetchSource = { source, _, _, _, _, _, isrc, hit, _ ->
                            when (source) {
                                LyricsSource.BETTER_LYRICS -> {
                                    nonIsrcFetchedBeforeIdentifyFinished.complete(!identifyGate.isCompleted)
                                    null
                                }
                                LyricsSource.LRC_RED -> {
                                    synchronized(receivedIsrcs) { receivedIsrcs[source] = isrc }
                                    null
                                }
                                LyricsSource.BINI_LYRICS -> {
                                    synchronized(receivedIsrcs) { receivedIsrcs[source] = isrc }
                                    biniReceivedHit = hit
                                    null
                                }
                                LyricsSource.LYRICS_PLUS -> {
                                    synchronized(receivedIsrcs) { receivedIsrcs[source] = isrc }
                                    wordLine
                                }
                                else -> null
                            }
                        },
                    )
                }

                assertTrue(nonIsrcFetchedBeforeIdentifyFinished.await())
                identifyGate.complete(Unit)
                lookup.await()
            }
        }

        assertNotNull(result)
        assertEquals(LyricsSource.LYRICS_PLUS, result.source)
        assertEquals(1, identifyCalls.get())
        assertEquals("USABC2600001", receivedIsrcs[LyricsSource.LRC_RED])
        assertEquals("USABC2600001", receivedIsrcs[LyricsSource.BINI_LYRICS])
        assertEquals("USABC2600001", receivedIsrcs[LyricsSource.LYRICS_PLUS])
        assertEquals(expectedHit, biniReceivedHit)
    }
}
