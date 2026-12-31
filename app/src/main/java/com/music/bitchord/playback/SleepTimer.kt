package com.music.bitchord.playback

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

/** One active timer shared by the player, service and bedside clock. */
object SleepTimer {
    sealed interface State {
        val songsRemaining: Int get() = 0
    }

    data object Off : State
    class Songs internal constructor(override val songsRemaining: Int) : State

    sealed interface Countdown : State {
        val minutes: Int
        fun remainingMs(nowMs: Long = SystemClock.elapsedRealtime()): Long

        fun canAdjust(delta: Int, leftMs: Long): Boolean =
            (delta == STEP_MINUTES || delta == -STEP_MINUTES) &&
                minutes + delta in 1..MAX_MINUTES && leftMs > 0 && leftMs + delta * MINUTE_MS > 0
    }

    // Each start has its own identity, even when the new deadline happens to
    // match an old one. Only that exact countdown may fire its pause action.
    class Running internal constructor(override val minutes: Int, val deadlineMs: Long) : Countdown {
        override fun remainingMs(nowMs: Long) = (deadlineMs - nowMs).coerceAtLeast(0L)
    }

    class Paused internal constructor(override val minutes: Int, private val leftMs: Long) : Countdown {
        override fun remainingMs(nowMs: Long) = leftMs
    }

    private val current = MutableStateFlow<State>(Off)
    val state = current.asStateFlow()
    val onFinalSong: Boolean get() = current.value.songsRemaining == 1
    private const val MINUTE_MS = 60_000L
    const val MAX_SONGS = 20

    /** Durations offered in the picker. */
    val PRESETS = listOf(15, 30, 45, 60)

    /** The custom picker moves in steps this size, from one step up to [MAX_MINUTES]. */
    const val STEP_MINUTES = 5

    /** Longest custom duration: twelve hours. */
    const val MAX_MINUTES = 720

    /** The custom duration a slider at [fraction] (0..1) of its travel stands for. */
    fun minutesAt(fraction: Float): Int {
        val raw = STEP_MINUTES + fraction.coerceIn(0f, 1f) * (MAX_MINUTES - STEP_MINUTES)
        return (raw / STEP_MINUTES).roundToInt() * STEP_MINUTES
    }

    /** Where [minutes] sits along the custom slider, the inverse of [minutesAt]. */
    fun fractionOf(minutes: Int): Float =
        (minutes - STEP_MINUTES).toFloat() / (MAX_MINUTES - STEP_MINUTES)

    val isRunning: Boolean
        get() = when (current.value) {
            is Running, is Songs -> true
            is Paused, Off -> false
        }

    fun start(minutes: Int, nowMs: Long = SystemClock.elapsedRealtime()) {
        require(minutes in 1..MAX_MINUTES)
        current.value = Running(minutes, nowMs + minutes * MINUTE_MS)
    }

    /** Freeze only the timer. Audio keeps playing. */
    fun pause(nowMs: Long = SystemClock.elapsedRealtime()) {
        current.update { timer ->
            if (timer !is Running) return@update timer
            val left = timer.remainingMs(nowMs)
            if (left > 0) Paused(timer.minutes, left) else timer
        }
    }

    fun resume(nowMs: Long = SystemClock.elapsedRealtime()) {
        current.update { timer ->
            if (timer is Paused) Running(timer.minutes, nowMs + timer.remainingMs(nowMs)) else timer
        }
    }

    fun adjust(deltaMinutes: Int, nowMs: Long = SystemClock.elapsedRealtime()) {
        current.update { timer ->
            if (timer !is Countdown) return@update timer
            val left = timer.remainingMs(nowMs)
            if (!timer.canAdjust(deltaMinutes, left)) return@update timer
            val minutes = timer.minutes + deltaMinutes
            val adjusted = left + deltaMinutes * MINUTE_MS
            when (timer) {
                is Running -> Running(minutes, nowMs + adjusted)
                is Paused -> Paused(minutes, adjusted)
            }
        }
    }

    internal fun expire(timer: Running): Boolean = current.compareAndSet(timer, Off)

    /** Pause once the track playing right now finishes. */
    fun startAfterTrack() = startAfterSongs(1)

    fun startAfterSongs(count: Int) {
        require(count in 1..MAX_SONGS)
        // A section loop never reaches the natural end this timer counts.
        SectionRepeat.clear()
        current.value = Songs(count)
    }

    /** Consume one natural end, repeat or crossfade handoff. A skip never counts. */
    internal fun onSongFinished(): Boolean = current.getAndUpdate { timer ->
        when (timer.songsRemaining) {
            0 -> timer
            1 -> Off
            else -> Songs(timer.songsRemaining - 1)
        }
    }.songsRemaining == 1

    /** A paused countdown is on hold until resumed. A final-song stop also blocks AutoPlay. */
    internal fun onQueueEnded(): Boolean = current.getAndUpdate { timer ->
        if (timer is Paused) timer else Off
    }.songsRemaining == 1

    fun cancel() {
        current.value = Off
    }
}
