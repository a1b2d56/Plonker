package com.music.bitchord.data

import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import java.io.IOException

/**
 * Caps HTTP response bodies on a specific OkHttp client without touching the
 * shared [Http.baseClient] used for audio and media downloads.
 */
object ResponseBodyLimit {
    const val DEFAULT_MAX_BYTES: Long = 16L * 1024L * 1024L

    fun interceptor(maxBytes: Long = DEFAULT_MAX_BYTES): Interceptor = Interceptor { chain ->
        wrap(chain.proceed(chain.request()), maxBytes)
    }

    internal fun wrap(response: Response, maxBytes: Long = DEFAULT_MAX_BYTES): Response {
        val body = response.body
        val length = body.contentLength()
        if (length > maxBytes) {
            response.close()
            throw IOException("Response body too large: $length bytes (limit $maxBytes)")
        }
        return response.newBuilder()
            .body(BoundedResponseBody(body, maxBytes))
            .build()
    }

    private class BoundedResponseBody(
        private val delegate: ResponseBody,
        private val maxBytes: Long,
    ) : ResponseBody() {
        private val boundedSource: BufferedSource = object : ForwardingSource(delegate.source()) {
            private var totalRead = 0L

            override fun read(sink: Buffer, byteCount: Long): Long {
                val read = super.read(sink, byteCount)
                if (read > 0L) {
                    totalRead += read
                    if (totalRead > maxBytes) {
                        throw IOException("Response body exceeded $maxBytes bytes")
                    }
                }
                return read
            }
        }.buffer()

        override fun contentType(): MediaType? = delegate.contentType()

        override fun contentLength(): Long = delegate.contentLength()

        override fun source(): BufferedSource = boundedSource
    }
}
