package com.music.bitchord.data

import com.music.bitchord.data.YtMusicRepository.Listing
import com.music.bitchord.data.YtMusicRepository.readSongPages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SongPagesTest {
    private fun page(entry: String, next: String? = null, extra: String = "") = Json.parseToJsonElement(
        """{"continuationContents":{"musicPlaylistShelfContinuation":{
            "contents":[{"musicResponsiveListItemRenderer":{
                "playlistItemData":{"videoId":"repeat","playlistSetVideoId":"$entry"},
                "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{
                    "text":{"runs":[{"text":"Track"}]}
                }}]
            }}],
            "continuations":[${next?.let { """{"nextContinuationData":{"continuation":"$it"}}""" }.orEmpty()}]
        }$extra}}""",
    ).jsonObject

    @Test
    fun queueAndReorderKeepDistinctEntriesPastThePreviewLimit() = runBlocking {
        for (listing in Listing.entries) {
            val rows = readSongPages(page("1", "2"), listing) { token ->
                page(token, (token.toInt() + 1).takeIf { it <= 14 }?.toString())
            }
            val end = if (listing == Listing.PREVIEW) YtMusicRepository.MAX_PAGES else 14
            assertEquals((1..end).map { it.toString() }, rows.map { it.setVideoId })
        }
    }

    @Test
    fun aFinalPlaylistShelfDoesNotFollowAnUnrelatedContinuation() = runBlocking {
        val extra = """, "related":{"nextContinuationData":{"continuation":"unrelated"}}"""
        val rows = readSongPages(page("one", extra = extra), Listing.COMPLETE) { error("wrong shelf") }
        assertEquals("one", rows.single().setVideoId)
    }

    @Test
    fun invalidOrFailedContinuationsCannotProduceAPartialQueueOrReorder() = runBlocking {
        val first = page("first", "next")
        for (listing in listOf(Listing.COMPLETE, Listing.REORDER)) {
            assertFailsWith<IOException> { readSongPages(first, listing) { throw IOException() } }
            assertFailsWith<IllegalStateException> {
                readSongPages(first, listing) { Json.parseToJsonElement("{}").jsonObject }
            }
            var calls = 0
            assertFailsWith<IllegalStateException> {
                readSongPages(first, listing) {
                    require(++calls == 1)
                    page("second", "next")
                }
            }
            assertEquals(1, calls)
        }
    }

    @Test
    fun previewKeepsItsPrefixOnFailureAndPropagatesCancellation() = runBlocking {
        val first = page("first", "next")
        val rows = readSongPages(first, Listing.PREVIEW) { throw IOException() }
        assertEquals("first", rows.single().setVideoId)
        assertFailsWith<CancellationException> {
            readSongPages(first, Listing.PREVIEW) { throw CancellationException() }
        }
        Unit
    }

    @Test
    fun reorderRequiresAnEntryIdOnEveryPage() = runBlocking {
        assertFailsWith<IllegalStateException> {
            readSongPages(page("first", "next"), Listing.REORDER) { page(" ") }
        }
        Unit
    }
}
