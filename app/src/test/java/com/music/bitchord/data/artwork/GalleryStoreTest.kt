package com.music.bitchord.data.artwork

import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryStoreTest {
    @Test
    fun titlesRemainReadableAndWithinTheByteLimit() {
        assertEquals("lyrics-a-b-mix.png", GalleryStore.shareName("lyrics", "A/B: Mix", "png"))
        assertEquals("replay.png", GalleryStore.shareName("replay", "  ", "png"))
        val name = GalleryStore.shareName("lyrics", "夜空🎶".repeat(100), "mp4")
        assertTrue(name.startsWith("lyrics-夜空🎶"))
        assertTrue(name.endsWith(".mp4"))
        assertTrue(name.toByteArray().size <= 204)
        assertEquals(name, name.toByteArray().decodeToString())
    }

    @Test
    fun publishOnlyAfterClosingAndNeverDiscardASuccessfulRow() {
        val events = mutableListOf<String>()
        GalleryStore.writeAndPublish(
            open = { object : ByteArrayOutputStream() {
                override fun close() { events += "close" }
            } },
            write = { events += "write"; true },
            publish = { events += "publish"; true },
            discard = { events += "discard" },
        )
        assertEquals(listOf("write", "close", "publish"), events)
    }

    @Test
    fun everyFailedStageDiscardsOnlyThePendingRow() {
        for (stage in listOf("open", "encode", "write", "close", "publish")) {
            var discarded = 0
            var published = false
            val result = runCatching {
                GalleryStore.writeAndPublish(
                    open = {
                        if (stage == "open") null else object : ByteArrayOutputStream() {
                            override fun close() {
                                if (stage == "close") throw IOException()
                            }
                        }
                    },
                    write = {
                        if (stage == "write") throw IOException()
                        stage != "encode"
                    },
                    publish = {
                        published = true
                        stage != "publish"
                    },
                    discard = { discarded++ },
                )
            }
            assertFalse(stage, result.isSuccess)
            assertEquals(stage, 1, discarded)
            assertEquals(stage, stage == "publish", published)
        }
    }
}
