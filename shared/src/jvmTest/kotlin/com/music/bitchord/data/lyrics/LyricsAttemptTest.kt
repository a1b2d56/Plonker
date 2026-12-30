package com.music.bitchord.data.lyrics

import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.runBlocking
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LyricsAttemptTest {
    private val providers = setOf(LyricsSource.LRCLIB, LyricsSource.LASTWAVE)
    private val retryable = ConcurrentHashMap.newKeySet<LyricsSource>()
    private val reported = ConcurrentHashMap.newKeySet<LyricsSource>()

    private suspend fun lookup(
        id: String,
        duration: Long = 150_000,
        deadline: Long = 1_000,
        fetch: (LyricsSource) -> List<LyricLine>? = { null },
    ) = LyricsRepository.lyricsWith(
        videoId = id,
        title = "Sample",
        artist = "Test",
        durationMs = duration,
        sources = providers,
        order = providers.toList(),
        catalogueTimeoutMs = deadline,
        onSourceResult = { source, _ -> reported.add(source) },
        onSourceCancelled = { retryable.add(it) },
        identifyTrack = { _, _, _, _ -> null },
        fetchSource = { source, _, _, _, _, _, _, _, _ -> fetch(source) },
    )

    @Test
    fun timedOutOrFailedProviderDoesNotSuppressAnotherLookup() = runBlocking {
        val id = "test-interrupted-lookup"
        try {
            assertNull(lookup(id, deadline = 0))
            assertEquals(setOf(LyricsSource.LASTWAVE), retryable)
            assertEquals(setOf(LyricsSource.LRCLIB), reported)
            assertFalse(LyricsRepository.misses.stands(id, providers))
            assertNull(lookup(id) { throw IOException("unavailable") })
            assertEquals(providers, retryable)
            assertFalse(LyricsRepository.misses.stands(id, providers))
            val recovered = lookup(id) { listOf(LyricLine(500, "Test")) }
            assertEquals(LyricsSource.LRCLIB, recovered?.source)
        } finally {
            LyricsRepository.misses.forget(id)
        }
    }

    @Test
    fun onlyACompletedMissWithKnownDurationIsRemembered() = runBlocking {
        val id = "test-lyrics-duration"
        try {
            assertNull(lookup(id, duration = 0))
            assertFalse(LyricsRepository.misses.stands(id, providers))
            assertNull(lookup(id))
            assertTrue(LyricsRepository.misses.stands(id, providers))
        } finally {
            LyricsRepository.misses.forget(id)
        }
    }

    @Test
    fun catalogueSeparatesMissingRecordsFromTemporaryFailures() {
        fun body(status: Int, text: String = "") = Response.Builder()
            .request(Request.Builder().url("https://example.invalid/").build())
            .protocol(Protocol.HTTP_1_1)
            .code(status)
            .message("test")
            .body(text.toResponseBody())
            .build()
            .use { it.catalogueBody() }
        assertEquals("{}", body(200, "{}"))
        assertNull(body(404))
        assertNull(body(410))
        assertFailsWith<IOException> { body(429) }
        assertFailsWith<IOException> { body(503) }
        assertFailsWith<IOException> { body(200, "x".repeat(2 * 1024 * 1024 + 1)) }
    }
}
