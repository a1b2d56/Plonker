package com.music.bitchord.playback

import com.music.bitchord.data.innertube.InnerTubeXResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MusicVideoCacheTest {
    private fun key(query: String, id: String = "one", height: Int = 720) = musicVideoCacheKey(
        InnerTubeXResolver.VideoStream(
            id, "https://example.test/video?$query", 1280, height, "video/mp4",
            emptyMap(), listOf(height), "client",
        ),
    )

    @Test fun refreshedStreamKeepsItsCacheWithoutStoringUrlCredentialsInTheKey() {
        val first = key("itag=22&lmt=50&clen=1200&sig=private")
        val refreshed = key("sig=new&clen=1200&itag=22&lmt=50")
        assertEquals(first, refreshed)
        assertFalse(first.contains("private"))
        assertFalse(first.contains("example.test"))
    }

    @Test fun differentTracksEditsAndFormatsNeverShareRanges() {
        val query = "itag=22&lmt=50&clen=1200"
        val baseline = key(query)
        assertNotEquals(baseline, key(query, id = "two"))
        assertNotEquals(baseline, key(query, height = 1080))
        assertNotEquals(baseline, key(query.replace("22", "23")))
        assertNotEquals(baseline, key(query.replace("50", "51")))
        assertNotEquals(baseline, key(query.replace("1200", "1300")))
    }

    @Test fun incompleteRevisionFallsBackToExactUrl() {
        assertNotEquals(key("itag=22&token=a"), key("itag=22&token=b"))
        assertNotEquals(key("lmt=0&itag=22&clen=1200&v=a"), key("lmt=0&itag=22&clen=1200&v=b"))
    }
}
