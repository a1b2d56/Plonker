package com.music.bitchord

import com.music.bitchord.data.sources.SourceConfig
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.data.tidal.TidalInstances
import com.music.bitchord.data.tidal.TidalServerList
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TidalServerListTest {
    private val tidal = SourceConfig(kind = SourceKind.TIDAL, enabled = true)
    private val other = SourceConfig(kind = SourceKind.HIRES, enabled = true)
    private val directory = """{"instances":[{"url":"https://music.example/"},{"url":"https://MUSIC.example"}]}"""

    @Test
    fun repositoryDirectoryAndSavedListUseTheSameFormat() {
        val name = TidalServerList.URL.substringAfterLast('/')
        val source = listOf(File(name), File("../$name")).first { it.isFile }
        val servers = requireNotNull(TidalServerList.decode(source.readText()))
        assertTrue(servers.isNotEmpty())
        assertEquals(servers, TidalServerList.decode(TidalServerList.encode(servers)))
        assertEquals(TidalInstances.BUNDLED, TidalServerList.decode(TidalServerList.encode(TidalInstances.BUNDLED)))
        assertEquals(listOf("https://music.example"), TidalServerList.decode(directory)?.map { it.url })
    }

    @Test
    fun malformedOrUnusableResponsesNeverReplaceTheWorkingList() {
        for (raw in listOf("{}", """{"instances":[]}""", "oops", "[1]", " ".repeat(33_000))) {
            assertNull(TidalServerList.decode(raw))
        }
        for (bad in listOf("http://music.example", "https://127.0.0.1", "https://[::1]", "https://media.local",
            "https://user:pass@music.example", "https://example.com?key=a", "https://music.example/track")) {
            assertNull(bad, TidalServerList.decode(directory.replace("https://music.example/", bad)))
        }
        val entries = List(17) { TidalInstances.Entry("https://host$it.example") }
        assertNull(TidalServerList.decode(TidalServerList.encode(entries)))
    }

    @Test
    fun fetchReadsBoundedJsonAndRejectsErrors() = runBlocking {
        MockWebServer().use { server ->
            val http = OkHttpClient()
            val url = server.url("/servers.json").toString()
            server.enqueue(MockResponse().setBody(directory))
            assertEquals(TidalServerList.decode(directory), TidalServerList.fetch(url, http))
            server.enqueue(MockResponse().setBody("bad JSON"))
            assertNull(TidalServerList.fetch(url, http))
            for (bad in listOf(MockResponse().setResponseCode(404), MockResponse().setBody("a".repeat(40_000)))) {
                server.enqueue(bad)
                val error = runCatching { TidalServerList.fetch(url, http) }.exceptionOrNull()
                assertTrue(error is IOException)
            }
        }
    }

    @Test
    fun freshListsWaitAndStaleOrInvalidClocksAreDue() {
        val day = TidalServerList.DAY_MS
        assertEquals(0L, TidalServerList.remaining(0, 1234))
        assertEquals(0L, TidalServerList.remaining(1234, 1234 + day))
        assertEquals(0L, TidalServerList.remaining(1234, 1000))
        assertEquals(day - 500, TidalServerList.remaining(1000, 1500))
    }

    @Test
    fun enabledProviderAndConnectionAreRequired() {
        assertFalse(TidalServerList.enabled(false, true, listOf(tidal)))
        assertFalse(TidalServerList.enabled(true, false, listOf(tidal)))
        assertFalse(TidalServerList.enabled(true, true, listOf(other, tidal.copy(enabled = false))))
        assertTrue(TidalServerList.enabled(true, true, listOf(tidal)))
    }

    @Test
    fun turningOffCancelsAnInFlightUpdateAndReenablingRetriesIt() = runBlocking {
        val auto = MutableStateFlow(false)
        val online = MutableStateFlow(true)
        val sources = MutableStateFlow(listOf(tidal))
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()
        var calls = 0
        val job = launch {
            TidalServerList.watch(auto, online, sources, { 0L }) {
                if (++calls == 1) {
                    started.complete(Unit)
                    try { awaitCancellation() } finally { cancelled.complete(Unit) }
                }
                finished.complete(Unit)
                true
            }
        }
        try {
            withTimeout(5_000) {
                auto.value = true
                started.await()
                auto.value = false
                cancelled.await()
                auto.value = true
                finished.await()
            }
            assertEquals(2, calls)
        } finally {
            job.cancelAndJoin()
        }
    }
}
