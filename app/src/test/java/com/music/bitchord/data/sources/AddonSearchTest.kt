package com.music.bitchord.data.sources

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonSearchTest {
    private class Catalogue(
        override val configId: String,
        override val kind: SourceKind = SourceKind.ADDON,
        val answer: suspend () -> List<Song> = { emptyList() },
    ) : MusicSource {
        override val displayName = configId
        override suspend fun health() = error("Search must not probe the server")
        override suspend fun stream(trackId: String, request: StreamRequest) = error("Metadata only")
        override suspend fun search(
            query: String,
            limit: Int,
            waitForAll: Boolean,
            request: StreamRequest?,
        ): List<Song> = answer()
    }

    private fun song(id: String) = Song(id, "Track $id", "Artist", null)

    @Test
    fun freshInstallSearchesEnabledLosslessProvidersWithoutAUserServer() {
        val seeded = SourceRegistry.sourcesForInit(emptyList(), forceJioSaavnOff = true)
        val active = SourceRegistry.enabledConfigs(seeded).map { Catalogue(it.id, it.kind) }
        val providers = AddonSearch.catalogues(active)
        assertEquals(
            setOf(SourceKind.TIDAL, SourceKind.HIRES, SourceKind.QOBUZ, SourceKind.NETEASE),
            providers.map { it.kind }.toSet(),
        )
        assertTrue(AddonSearch.catalogues(active.filter { it.kind == SourceKind.YOUTUBE }).isEmpty())
    }

    @Test
    fun customSourcesAndOptInCataloguesRetainTheirOrderAndInstanceIds() {
        val custom = Catalogue("custom")
        val enabled = listOf(custom, Catalogue("second"), Catalogue("index", SourceKind.MODULE),
            Catalogue("jio", SourceKind.JIOSAAVN))
        assertEquals(enabled, AddonSearch.catalogues(enabled + custom + Catalogue("yt", SourceKind.YOUTUBE)))
    }

    @Test
    fun automaticCataloguesShareAnExactReleaseButKeepDistinctEditionsAndCustomServers() {
        val providers = listOf(
            SourceConfig(id = "q", kind = SourceKind.QOBUZ),
            SourceConfig(id = "n", kind = SourceKind.NETEASE),
            SourceConfig(id = "my", kind = SourceKind.TIDAL, label = "My server", baseUrl = "https://example.org"),
        )
        fun track(source: String, id: String) = Song(
            videoId = SourceRegistry.trackKey(source, id), title = "Song", artist = "Band",
            albumName = "Album", thumbnailUrl = null, durationText = "3:00", sourceQuality = "LOSSLESS",
        )
        val first = track("q", "1")
        val higher = track("n", "2").copy(title = "SONG", sourceHiRes = true)
        val distinct = listOf(
            track("q", "3").copy(durationText = "3:01"),
            track("q", "4").copy(albumName = "Album (Deluxe)"),
            track("q", "5").copy(isExplicit = true),
            track("q", "6").copy(albumName = null),
            track("my", "7"),
        )
        val rows = listOf(first) + distinct + higher
        assertEquals(listOf(higher) + distinct, AddonSearch.visibleSongs(rows, providers))
        assertEquals(listOf(first) + distinct, AddonSearch.visibleSongs(rows, providers.filterNot { it.id == "n" }))
    }

    @Test
    fun disabledAndRemovedSourcesLeaveTheCurrentResultsAndQueue() {
        val rows = listOf("removed", "off", "on").map { song(SourceRegistry.trackKey(it, "42")) }
        val configs = listOf(
            SourceConfig(id = "off", kind = SourceKind.QOBUZ, enabled = false),
            SourceConfig(id = "on", kind = SourceKind.NETEASE),
        )
        assertEquals(listOf(rows.last()), AddonSearch.visibleSongs(rows + song("unkeyed"), configs))
    }

    @Test
    fun actualCatalogueKeepsTheTrackKeyAndUsesTheSubmittedQuery() = runBlocking {
        val catalogue = LosslessCatalogueSource(SourceConfig(id = "q", kind = SourceKind.QOBUZ)) { url, _ ->
            assertEquals("A & B", url.queryParameter("q"))
            assertEquals("20", url.queryParameter("limit"))
            """{"items":[{"id":42,"title":"A & B","artist":"Band","duration":183}]}""".toByteArray()
        }
        val rows = AddonSearch.results(AddonSearch.catalogues(listOf(catalogue)), " A & B ").single()
        assertEquals("q" to "42:183", SourceRegistry.parseTrackKey(rows.single().videoId))
    }

    @Test
    fun fastRowsArriveBeforeTheSlowServerAndFinalOrderIsDeterministic() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val a = Catalogue("a") { release.await(); listOf(song("1"), song("2")) }
        val b = Catalogue("b") { listOf(song("3"), song("3"), song("4")) }
        val received = mutableListOf<List<String>>()
        withTimeout(5_000) {
            AddonSearch.results(listOf(a, b), "query").collect { rows ->
                received += rows.map { it.videoId }
                release.complete(Unit)
            }
        }
        assertEquals(listOf(listOf("3", "4"), listOf("1", "3", "2", "4")), received)
    }

    @Test
    fun errorsAndTimeoutsAreIsolatedFromValidAnswersAndEmptySearches() = runBlocking {
        val broken = Catalogue("broken") { error("unavailable") }
        val slow = Catalogue("slow") { awaitCancellation() }
        val valid = Catalogue("valid") { listOf(song("ok")) }
        assertTrue(AddonSearch.results(listOf(broken, slow), "x", timeoutMs = 40).toList().isEmpty())
        assertTrue(AddonSearch.results(listOf(broken, Catalogue("empty")), "x").single().isEmpty())
        assertEquals(listOf(song("ok")), AddonSearch.results(listOf(broken, valid), "x").single())
    }

    @Test
    fun cancellingAnOldQueryStopsProvidersWithoutPublishingEmptyResults() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        val server = Catalogue("slow") {
            started.complete(Unit)
            try { awaitCancellation() } finally { stopped.complete(Unit) }
        }
        val job = launch {
            AddonSearch.results(listOf(server), "old").collect { error("Stale results") }
        }
        withTimeout(5_000) { started.await() }
        job.cancelAndJoin()
        assertTrue(stopped.isCompleted)
    }
}
