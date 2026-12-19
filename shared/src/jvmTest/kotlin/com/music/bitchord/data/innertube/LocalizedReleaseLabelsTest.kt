package com.music.bitchord.data.innertube

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class LocalizedReleaseLabelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun albumJson(headerSubtitle: String, trackSubtitle: String = "") = json.parseToJsonElement(
        """
        {
          "header": {
            "musicResponsiveHeaderRenderer": {
              "subtitle": { "runs": [ { "text": "$headerSubtitle" } ] }
            }
          },
          "contents": {
            "item": {
              "musicResponsiveListItemRenderer": {
                "playlistItemData": { "videoId": "abcdefghijk" },
                "flexColumns": [
                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Track One" } ] } } },
                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "$trackSubtitle" } ] } } }
                ]
              }
            }
          }
        }
        """.trimIndent(),
    ).jsonObject

    @Test
    fun localizedReleaseTypeWithoutArtistFallsBackToUnknownArtist() {
        for (subtitle in listOf("Álbum • 2020", "Albüm • 2021", "アルバム • 2022", "앨범 • 2023", "专辑 • 2024", "Sencillo • 2020")) {
            val song = InnertubeParser.collectSongsDeep(albumJson(subtitle)).single()
            assertEquals("Unknown artist", song.artist, "Header '$subtitle' leaked as artist")
        }
    }

    @Test
    fun localizedReleaseTypeHeaderStillExtractsUnlinkedArtist() {
        val song = InnertubeParser.collectSongsDeep(albumJson("Sfera Ebbasta • Álbum • 2020")).single()
        assertEquals("Sfera Ebbasta", song.artist)
    }

    @Test
    fun artistNamesContainingReleaseWordsStayUntouched() {
        val song = InnertubeParser.collectSongsDeep(albumJson("Album • 2020", "The Album Leaf • 3:45")).single()
        assertEquals("The Album Leaf", song.artist)
    }
}
