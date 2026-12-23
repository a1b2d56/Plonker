package com.music.bitchord.data.sources.module

import okhttp3.HttpUrl
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object ModuleTrafficGuard {
    private const val DEFAULT_COOLDOWN_MS = 60_000L
    private const val MIN_COOLDOWN_MS = 1_000L
    private const val MAX_COOLDOWN_MS = 86_400_000L
    private const val MAX_COOLDOWN_SECONDS = 86_400L
    private const val MAX_ENTRIES = 256

    private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

    private val deadlines = LinkedHashMap<Pair<String, String>, Long>()

    @Synchronized
    fun isCooling(moduleId: String, host: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val key = moduleId to host.lowercase(Locale.ROOT)
        val until = deadlines[key] ?: return false
        if (until > nowMs) return true
        deadlines.remove(key)
        return false
    }

    @Synchronized
    fun recordResponse(
        moduleId: String,
        host: String,
        code: Int,
        retryAfterHeader: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (code != 429) return
        val key = moduleId to host.lowercase(Locale.ROOT)
        val delayMs = parseRetryAfterMs(retryAfterHeader, nowMs)
        deadlines[key] = maxOf(deadlines[key] ?: 0L, nowMs + delayMs)
        if (deadlines.size > MAX_ENTRIES) {
            val iterator = deadlines.entries.iterator()
            while (iterator.hasNext()) {
                if (iterator.next().value <= nowMs) iterator.remove()
            }
            while (deadlines.size > MAX_ENTRIES) {
                val oldest = deadlines.keys.firstOrNull() ?: break
                deadlines.remove(oldest)
            }
        }
    }

    @Synchronized
    fun clear() {
        deadlines.clear()
    }

    fun parseRetryAfterMs(header: String?, nowMs: Long = System.currentTimeMillis()): Long {
        val trimmed = header?.trim().orEmpty()
        if (trimmed.isEmpty()) return DEFAULT_COOLDOWN_MS
        trimmed.toLongOrNull()?.let { seconds ->
            return seconds.coerceIn(1L, MAX_COOLDOWN_SECONDS) * 1_000L
        }
        val deltaMs = runCatching {
            ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME)
                .toInstant()
                .toEpochMilli() - nowMs
        }.getOrNull() ?: return DEFAULT_COOLDOWN_MS
        return deltaMs.coerceIn(MIN_COOLDOWN_MS, MAX_COOLDOWN_MS)
    }

    fun isHttpsDowngradeRedirect(from: HttpUrl, statusCode: Int, location: String?): Boolean {
        if (!from.isHttps || statusCode !in REDIRECT_CODES || location.isNullOrBlank()) return false
        val next = from.resolve(location) ?: return false
        return !next.isHttps
    }
}
