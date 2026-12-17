package com.music.bitchord.data.canvas

import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AppleArtistArtUpdatesTest {

    private fun sampleArt(heroUrl: String) = AppleArtistArt(
        heroUrl = heroUrl,
        logoUrl = null,
        logoAspect = 1f,
        videoUrl = null,
        background = 0xFF112233.toInt(),
        accent = 0xFF445566.toInt(),
        stillKeyColors = null,
        keyColor = null,
    )

    @Test
    fun `updatesFor null emits null once without listening to global updates`() = runTest {
        val emitted = AppleArtistArtRepository.updatesFor(null).toList()
        assertEquals(listOf<AppleArtistArt?>(null), emitted)
    }

    @Test
    fun `updatesFor artist id ignores updates for other artists`() = runTest {
        val targetId = "UC_test_target_${System.nanoTime()}"
        val otherId = "UC_test_other_${System.nanoTime()}"
        val expected = sampleArt("https://example.com/target.jpg")

        val collector = async {
            AppleArtistArtRepository.updatesFor(targetId).take(2).toList()
        }
        testScheduler.advanceUntilIdle()

        // Unrelated artist updates must not emit to targetId's scoped flow.
        AppleArtistArtRepository.putForTest(otherId, sampleArt("https://example.com/other1.jpg"))
        AppleArtistArtRepository.putForTest(otherId, sampleArt("https://example.com/other2.jpg"))
        testScheduler.advanceUntilIdle()
        assertFalse(collector.isCompleted)

        AppleArtistArtRepository.putForTest(targetId, expected)

        val emitted = collector.await()
        assertEquals(listOf<AppleArtistArt?>(null, expected), emitted)
    }
}
