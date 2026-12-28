package com.music.bitchord.playback

import kotlin.math.roundToInt

/** Tempo is measured at normal speed. The user taps what is actually playing. */
internal object TrackTempo {
    const val TAP_COUNT = 4
    const val RESET_MS = 2_100L

    fun tapped(previous: List<Long>, now: Long): List<Long> {
        val last = previous.lastOrNull() ?: return listOf(now)
        if (now - last > RESET_MS || now < last) return listOf(now)
        if (now - last < 150L) return previous
        return (previous + now).takeLast(TAP_COUNT)
    }

    fun estimate(taps: List<Long>, speed: Float): Double? {
        if (taps.size != TAP_COUNT || speed !in 0.5f..2f) return null
        // The median ignores one uneven beat without making the user start over.
        val interval = taps.zipWithNext { a, b -> b - a }.sorted()[1]
        if (interval !in 150..RESET_MS) return null
        return (60_000.0 / interval / speed).takeIf { it in 20.0..400.0 }
    }

    fun step(originalBpm: Double, speed: Float, direction: Int): Float? {
        if (originalBpm !in 20.0..400.0 || speed !in 0.5f..2f || (direction != -1 && direction != 1)) return null
        val next = (originalBpm * speed).roundToInt() + direction
        return (next / originalBpm).toFloat().takeIf { it in 0.5f..2f }
    }
}
