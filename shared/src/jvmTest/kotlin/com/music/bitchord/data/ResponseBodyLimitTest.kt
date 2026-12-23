package com.music.bitchord.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ResponseBodyLimitTest {

    private fun responseWith(body: ResponseBody): Response = Response.Builder()
        .request(Request.Builder().url("https://music.youtube.com/youtubei/v1/search").build())
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("OK")
        .body(body)
        .build()

    @Test
    fun allowsBodiesAtOrBelowLimit() {
        val payload = "{\"ok\":true}"
        ResponseBodyLimit.wrap(responseWith(payload.toResponseBody("application/json".toMediaType())), payload.length.toLong()).use { res ->
            assertEquals(payload, res.body.string())
        }
    }

    @Test
    fun rejectsDeclaredContentLengthAboveLimitAndClosesOriginal() {
        var closed = false
        val body = object : ResponseBody() {
            override fun contentType() = "application/json".toMediaType()
            override fun contentLength() = 100L
            override fun source(): BufferedSource = Buffer()
            override fun close() {
                closed = true
                super.close()
            }
        }
        assertFailsWith<IOException> {
            ResponseBodyLimit.wrap(responseWith(body), maxBytes = 64L)
        }
        assertTrue(closed)
    }

    @Test
    fun rejectsUnknownLengthStreamOnceItCrossesLimit() {
        val oversized = "a".repeat(128)
        val buffer = Buffer().writeUtf8(oversized)
        val unknownLengthBody = object : ResponseBody() {
            override fun contentType() = "application/json".toMediaType()
            override fun contentLength() = -1L
            override fun source(): BufferedSource = buffer
        }
        ResponseBodyLimit.wrap(responseWith(unknownLengthBody), maxBytes = 64L).use { res ->
            assertFailsWith<IOException> {
                res.body.string()
            }
        }
    }
}
