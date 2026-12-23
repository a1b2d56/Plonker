package com.music.bitchord.data.canvas

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasRepositoryMissTtlTest {

    @Test
    fun `hits never expire while misses expire after ttl`() {
        val now = 1_000_000L
        assertTrue(
            CanvasRepository.isEntryReusable(
                hasArtwork = true,
                entryWithAlbum = false,
                storedAtMs = now - CanvasRepository.MISS_TTL_MS * 10,
                withAlbum = true,
                nowMs = now,
            ),
        )
        assertTrue(
            CanvasRepository.isEntryReusable(
                hasArtwork = false,
                entryWithAlbum = true,
                storedAtMs = now - CanvasRepository.MISS_TTL_MS + 1L,
                withAlbum = true,
                nowMs = now,
            ),
        )
        assertFalse(
            CanvasRepository.isEntryReusable(
                hasArtwork = false,
                entryWithAlbum = true,
                storedAtMs = now - CanvasRepository.MISS_TTL_MS,
                withAlbum = true,
                nowMs = now,
            ),
        )
        assertFalse(
            CanvasRepository.isEntryReusable(
                hasArtwork = false,
                entryWithAlbum = false,
                storedAtMs = now - 1_000L,
                withAlbum = true,
                nowMs = now,
            ),
        )
    }
}
