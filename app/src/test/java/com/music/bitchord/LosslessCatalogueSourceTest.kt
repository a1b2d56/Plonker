package com.music.bitchord

import com.music.bitchord.data.sources.LosslessCatalogueSource
import com.music.bitchord.data.sources.SourceConfig
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.data.sources.SourceResolver
import com.music.bitchord.data.sources.StreamRequest
import com.music.bitchord.data.sources.TrackMatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LosslessCatalogueSourceTest {
    private val qobuz = SourceConfig(id = "q", kind = SourceKind.QOBUZ)
    private val netease = SourceConfig(id = "n", kind = SourceKind.NETEASE)
    private val qRows = """{"tracks":{"items":[null,{"id":"bad"},
        {"id":42,"title":"A & B","performer":{"name":"Artist"},"duration":183,"album":{"title":"Album"}},
        {"id":42,"title":"Duplicate","artist":"Artist","duration":183}]}}"""
    private val nRows = """{"result":{"songs":[
        {"id":74,"name":"A & B","ar":[{"name":"Artist"}],"dt":182950,"al":{"name":"Album"}}]}}"""
    private val qFile = """{"url":"https://streaming.qobuz.com/audio?signature=temporary","track_id":42}"""
    private val nFile = """{"url":"http://m8.music.126.net/audio","br":999}"""

    /** Synthetic metadata only, no audio frames. */
    private fun header(bits: Int = 16, rate: Int = 44_100, seconds: Int = 183) =
        java.nio.ByteBuffer.allocate(42).apply {
            putInt(0x664c6143)
            putInt(34)
            position(18)
            putLong((rate.toLong() shl 44) or (1L shl 41) or ((bits - 1L) shl 36) or (seconds.toLong() * rate))
        }.array()

    @Test
    fun catalogueRowsUseAlbumCreditsAndTrustedCoverArt() = runTest {
        val q = LosslessCatalogueSource(qobuz) { _, _ ->
            """{"items":[
                {"id":1,"title":"Night","duration":200,"parental_warning":1,"album":{"performer":{"name":"Singer"},
                "image":{"large":"https://static.qobuz.com/cover.jpg?temporary=1"}}},
                {"id":2,"title":"Morning","duration":201,"artistNames":["One","Two"],
                "album":{"artist":{"name":"Compilation"},"image":{"large":"https://invalid.example/a.jpg",
                "small":"https://static.qobuz.com/small.jpg"}}}
            ]}""".toByteArray()
        }
        val results = q.search("x")
        assertEquals(listOf("Singer", "One, Two"), results.map { it.artist })
        assertEquals(true, results[0].isExplicit)
        assertEquals("https://static.qobuz.com/cover.jpg", results[0].thumbnailUrl)
        assertEquals("https://static.qobuz.com/small.jpg", results[1].thumbnailUrl)

        val n = LosslessCatalogueSource(netease) { _, _ ->
            """{"result":{"songs":[{"id":4,"name":"Song","dt":220000,"ar":[{"name":"A"}],
                "al":{"picUrl":"http://p1.music.126.net/art.jpg"}}]}}""".toByteArray()
        }
        assertEquals("https://p1.music.126.net/art.jpg", n.search("song").single().thumbnailUrl)
    }

    @Test
    fun missingOrUntrustedCoverArtNeverDropsATrack() = runTest {
        for (bad in listOf("file:///path.jpg", "https://unrelated.example/cover.jpg",
            "https://user@static.qobuz.com/a.jpg", "https://static.qobuz.com/audio.flac")) {
            val source = LosslessCatalogueSource(qobuz) { _, _ ->
                """{"items":[{"id":1,"title":"Night","duration":200,"artist":"A",
                    "album":{"image":{"large":"$bad"}}}]}""".toByteArray()
            }
            assertNull(source.search("x").single().thumbnailUrl)
        }
    }

    @Test
    fun qobuzNormalizesRowsAndRequestsCdIfHiResIsMissing() = runTest {
        val tiers = mutableListOf<String?>()
        val source = LosslessCatalogueSource(qobuz) { url, probe ->
            when {
                probe -> header()
                url.encodedPath.endsWith("/search/tracks") -> {
                    assertEquals("A & B", url.queryParameter("q"))
                    qRows.toByteArray()
                }
                else -> {
                    assertEquals("/qobuz/tracks/42/file-url", url.encodedPath)
                    tiers.add(url.queryParameter("format_id"))
                    if (tiers.size == 1) null else qFile.toByteArray()
                }
            }
        }
        val row = source.search(" A & B ").single()
        assertEquals("Album", row.albumName)
        assertEquals("3:03", row.durationText)
        assertEquals("q" to "42:183", SourceRegistry.parseTrackKey(row.videoId))
        val stream = source.stream("42:183", StreamRequest.Lossless)!!
        assertEquals(listOf("27", "6"), tiers)
        assertEquals(16, stream.format.bitDepth)
        assertEquals("q", stream.sourceConfigId)
    }

    @Test
    fun neteaseUsesMillisecondsAndOnlyOpensTheTlsCdnUrl() = runTest {
        val source = LosslessCatalogueSource(netease) { url, probe ->
            when {
                probe -> {
                    assertEquals("https://m8.music.126.net/audio", url.toString())
                    header(24, 96_000)
                }
                url.host == "music.163.com" -> nRows.toByteArray()
                else -> {
                    assertEquals("74", url.queryParameter("id"))
                    assertEquals("999", url.queryParameter("br"))
                    nFile.toByteArray()
                }
            }
        }
        val row = source.search("A & B").single()
        assertEquals("n" to "74:183", SourceRegistry.parseTrackKey(row.videoId))
        val stream = source.stream("74:183", StreamRequest.Lossless)!!
        assertEquals(96_000, stream.format.sampleRateHz)
        assertEquals(24, stream.format.bitDepth)
        assertEquals("NetEase", stream.backend)
    }

    @Test
    fun metadataCannotSendProbesElsewhereOrSwapTracks() = runTest {
        for (file in listOf(
            """{"url":"https://qobuz.com.invalid/file"}""",
            """{"url":"https://account@qobuz.com/file"}""",
            """{"url":"http://qobuz.com/file"}""",
            """{"url":"https://127.0.0.1/file"}""",
            """{"url":"https://qobuz.com:444/file"}""",
            """{"url":"https://qobuz.com/file","sample":true}""",
            qFile.replace("42", "43"),
            "invalid json",
        )) {
            val source = LosslessCatalogueSource(qobuz) { _, probe ->
                assertFalse(file, probe)
                file.toByteArray()
            }
            assertNull(source.stream("42:183", StreamRequest.Lossless))
        }
    }

    @Test
    fun previewsTruncationAndTranscodesAreRejected() = runTest {
        for (bad in listOf(header(seconds = 30), header(seconds = 0), header(bits = 8),
            header().copyOf(25), "Not a FLAC".toByteArray(), ByteArray(42))) {
            val source = LosslessCatalogueSource(netease) { _, probe -> if (probe) bad else nFile.toByteArray() }
            assertNull(source.stream("74:183", StreamRequest.Lossless))
        }
    }

    @Test
    fun malformedKeysAndLowerQualityRequestsNeverContactACatalogue() = runTest {
        val source = LosslessCatalogueSource(qobuz) { _, _ -> error("Unexpected request") }
        for (request in listOf(StreamRequest.Best, StreamRequest.Capped(128))) {
            assertTrue(source.search("title", request = request).isEmpty())
            assertNull(source.stream("42:183", request))
        }
        for (key in listOf("42", "42:0", "42:183:1", "../42:180", "-1:180")) {
            assertNull(source.stream(key, StreamRequest.Lossless))
        }
    }

    @Test
    fun backgroundSelectionPrefersTheMeasuredHigherResolutionAndSurvivesAMiss() = runTest {
        val cd = LosslessCatalogueSource(qobuz) { url, probe ->
            when {
                probe -> header()
                url.encodedPath.endsWith("/search/tracks") -> qRows.toByteArray()
                else -> qFile.toByteArray()
            }
        }
        var length = 183
        val hiRes = LosslessCatalogueSource(netease) { url, probe ->
            when {
                probe -> header(24, 96_000, seconds = length)
                url.host == "music.163.com" -> nRows.toByteArray()
                else -> nFile.toByteArray()
            }
        }
        suspend fun best() = SourceResolver.bestAcross(
            listOf(cd, hiRes), TrackMatcher.Target("A & B", "Artist", durationSec = 183),
            StreamRequest.Lossless, waitForAll = true, strictLength = true,
        )?.first?.kind
        assertEquals(SourceKind.NETEASE, best())
        length = 30
        assertEquals(SourceKind.QOBUZ, best())
    }
}
