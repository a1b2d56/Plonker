package com.music.bitchord.data.innertube

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class PlaylistShelfTest {
    private fun row(video: String, entry: String? = null): String {
        val id = entry?.let { """, "playlistSetVideoId": "$it"""" }.orEmpty()
        return """{"musicResponsiveListItemRenderer":{
            "playlistItemData":{"videoId":"$video"$id},
            "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{
                "text":{"runs":[{"text":"$video"}]}
            }}]
        }}"""
    }

    @Test
    fun differentEntriesOfOneSongSurviveButRepeatedRowsAndSuggestionsDoNot() {
        val rows = listOf(row("a", "one"), row("b", "two"), row("a", "three"), row("a", "one"))
        val json = """{"contents":{"twoColumnBrowseResultsRenderer":{"secondaryContents":{
            "contents":[
                {"musicPlaylistShelfRenderer":{"contents":[${rows.joinToString()}]}},
                {"musicShelfRenderer":{"title":{"runs":[{"text":"Suggestions"}]},
                 "contents":[${row("a")},${row("c")},${row("c")}]}}
            ]
        }}}}"""
        val page = assertNotNull(InnertubeParser.parsePlaylistShelf(Json.parseToJsonElement(json)))
        assertEquals(listOf("a", "b", "a"), page.songs.map { it.videoId })
        assertEquals(listOf("one", "two", "three"), page.songs.map { it.setVideoId })
        assertEquals(listOf("c"), page.suggested.map { it.videoId })
    }

    @Test
    fun missingOrBlankEntryIdsFallBackToVideoIdentityOnContinuations() {
        val json = """{"continuationContents":{"musicPlaylistShelfContinuation":{
            "contents":[${row("a", " ")},${row("a")},${row("b")},${row("c", "three")}]
        }}}"""
        val page = assertNotNull(InnertubeParser.parsePlaylistShelf(Json.parseToJsonElement(json)))
        assertEquals(listOf("a", "b", "c"), page.songs.map { it.videoId })
        assertEquals(listOf(null, null, "three"), page.songs.map { it.setVideoId })
    }
}
