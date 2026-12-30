package com.music.bitchord.data.innertube

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class MoodGenreGridTest {
    private fun button(name: String, params: String, id: String = "category") = """
        {"musicNavigationButtonRenderer":{
          "buttonText":{"runs":[{"text":"$name"}]},
          "clickCommand":{"browseEndpoint":{"browseId":"$id","params":"$params"}}
        }}
    """

    private fun grid(title: String, vararg buttons: String) = """
        {"gridRenderer":{
          "header":{"gridHeaderRenderer":{"title":{"runs":[{"text":"$title"}]}}},
          "items":[${buttons.joinToString()}]
        }}
    """

    private fun parse(vararg grids: String) = InnertubeParser.parseMoodAndGenres(
        Json.parseToJsonElement(
            """{"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[
               {"tabRenderer":{"content":{"sectionListRenderer":{"contents":[${grids.joinToString()}]}}}}
            ]}}}""",
        ).jsonObject,
    )

    @Test
    fun sharedButtonKeepsUniqueNeighboursAndLaterLabel() {
        val result = parse(
            grid("Pour vous", button("Shortcut", "jazz")),
            grid("Ambiances", button("Relax", "relax"), button("Jazz shortcut", "jazz"), button("Focus", "focus")),
            grid("Genres", button("Jazz", "jazz"), button("Rock", "rock")),
        )
        assertEquals(listOf("Ambiances", "Genres"), result.map { it.title })
        assertEquals(listOf("Relax", "Focus", "Jazz", "Rock"), result.flatMap { it.items }.map { it.title })
    }

    @Test
    fun exactEndpointsAreUniqueWithoutDiscardingTheOnlyGrid() {
        val result = parse(
            grid("For you", button("A", "a"), button("Again", "a"), button("B", "a", "other"), button("Bad", "x", "")),
        )
        assertEquals(listOf("A", "B"), result.single().items.map { it.title })
    }
}
