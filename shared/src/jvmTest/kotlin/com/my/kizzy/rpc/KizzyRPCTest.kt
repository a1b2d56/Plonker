package com.my.kizzy.rpc

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KizzyRPCTest {

    @Test
    fun `fetchUserInfo reuses shared client across failures and successes`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setResponseCode(500).setBody("server error"))
            server.enqueue(
                MockResponse().setBody(
                    """{"id":"42","username":"alice","global_name":"Alice","avatar":"hash123"}""",
                ),
            )
            val url = server.url("/api/v9/users/@me").toString()

            val failed = KizzyRPC.fetchUserInfo(url = url, token = "tok")
            assertTrue(failed.isFailure)

            val ok = KizzyRPC.fetchUserInfo(url = url, token = "tok").getOrThrow()
            assertEquals("42", ok.id)
            assertEquals("alice", ok.username)
            assertEquals("Alice", ok.name)
            assertEquals("https://cdn.discordapp.com/avatars/42/hash123.png", ok.avatar)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `fetchExternalAssetAt safely escapes quotes in URLs`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setBody("""[{"external_asset_path":"external/abc"}]"""))
            val url = server.url("/external-assets").toString()

            val result = fetchExternalAssetAt(
                api = url,
                client = KizzyRPC.discordApiClient,
                token = "tok",
                imageUrl = "https://example.com/cover?q=\"quoted\"",
            )

            assertEquals("mp:external/abc", result)
            val req = server.takeRequest()
            assertEquals("""{"urls":["https://example.com/cover?q=\"quoted\""]}""", req.body.readUtf8())
        } finally {
            server.shutdown()
        }
    }
}
