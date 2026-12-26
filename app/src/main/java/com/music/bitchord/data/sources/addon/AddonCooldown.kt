package com.music.bitchord.data.sources.addon

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** One monotonic deadline shared by search, stream and manifest requests for this source. */
internal class AddonCooldown(
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private var deadlineMs: Long? = null

    @Synchronized
    fun record(header: String?, attempt: Int) {
        val duration = retryDelayMs(header, attempt)
        val until = nowMs() + duration
        deadlineMs = maxOf(deadlineMs ?: until, until)
    }

    @Synchronized
    fun waitMs(budgetMs: Long): Long {
        val remaining = (deadlineMs ?: return 0L) - nowMs()
        if (remaining > budgetMs) throw AddonUnavailable("HTTP 429")
        return remaining.coerceAtLeast(0L)
    }

    @Synchronized
    fun clear() {
        deadlineMs = null
    }

    companion object {
        const val MAX_WAIT_MS = 8_000L
        private const val MAX_COOLDOWN_MS = 60_000L

        internal fun retryDelayMs(header: String?, attempt: Int, wallMs: Long = System.currentTimeMillis()): Long {
            val value = header?.trim().orEmpty()
            val seconds = value.toDoubleOrNull()
            val stated = when {
                seconds != null && seconds.isFinite() && seconds >= 0 -> (seconds * 1000).toLong()
                value.contains(',') -> try {
                    val date = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME)
                    date.toInstant().toEpochMilli() - wallMs
                } catch (_: DateTimeParseException) {
                    null
                }
                else -> null
            }
            return (stated ?: (500L shl attempt)).coerceIn(500L, MAX_COOLDOWN_MS)
        }
    }
}
