package com.music.bitchord.ui.player

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.queue_time_left
import com.music.bitchord.sharedui.resources.up_next
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** Duration of the loaded music, excluding history and any future AutoPlay additions. */
internal data class QueueTiming(val count: Int, val upcomingMs: Long?) {
    fun remainingMs(elapsedMs: Long, currentMs: Long): Long? {
        if (upcomingMs == null || currentMs <= 0L) return null
        val currentLeft = currentMs - elapsedMs.coerceIn(0L, currentMs)
        if (Long.MAX_VALUE - upcomingMs - 999L < currentLeft) return null
        return upcomingMs + currentLeft
    }
}

internal fun QueueTracks.timing(): QueueTiming {
    val upcoming = QueueSection.entries.asSequence().flatMap { this[it] }
    return QueueTiming(upcomingCount, upcoming.totalDurationMs(upcomingCount))
}

/** A radio row with no duration or a removed selection must not produce a partial total. */
private fun Sequence<QueueTrack>.totalDurationMs(expected: Int): Long? {
    var total = 0L
    var count = 0
    for (row in this) {
        val duration = row.song.durationMillis()
        if (duration <= 0 || Long.MAX_VALUE - total < duration) return null
        total += duration
        count++
    }
    return total.takeIf { count == expected }
}

internal fun selectedDurationMs(rows: List<QueueTrack>, keys: Set<String>): Long? {
    if (keys.isEmpty()) return null
    return rows.asSequence().filter { it.key in keys }.totalDurationMs(keys.size)
}

@Composable
internal fun selectedQueueTime(rows: List<QueueTrack>, keys: Set<String>): String? {
    if (keys.isEmpty()) return null
    var duration by remember(rows, keys) { mutableStateOf<Long?>(null) }
    LaunchedEffect(rows, keys) {
        duration = withContext(Dispatchers.Default) { selectedDurationMs(rows, keys) }
    }
    return duration?.let { scrubberEndTime(0L, it, showTotal = true) }
}

@Composable
internal fun QueueSummary(tracks: QueueTracks, position: PlaybackPosition?, durationMs: Long, repeatMode: Int) {
    if (tracks.upcomingCount == 0) return
    // Show the count immediately. Never carry a previous queue's time across an edit.
    var timing by remember(tracks) { mutableStateOf<QueueTiming?>(null) }
    val showTime = position != null && durationMs > 0L && repeatMode == RepeatModes.OFF
    LaunchedEffect(tracks, showTime) {
        if (showTime && timing == null) {
            timing = withContext(Dispatchers.Default) { tracks.timing() }
        }
    }
    val remaining by remember(tracks, position, durationMs, showTime) {
        derivedStateOf {
            val total = timing
            if (!showTime || total?.upcomingMs == null) null
            else total.remainingMs(position.positionMs, durationMs)?.let { ms ->
                // Only invalidate this label once per second, even on a fast playhead.
                remainingShownMs(0L, ms)
            }
        }
    }
    val count = stringResource(Res.string.up_next) + " · " + tracks.upcomingCount
    val timeLeft = remaining?.let { ms ->
        val time = scrubberEndTime(0L, ms, showTotal = true)
        stringResource(Res.string.queue_time_left, time)
    }
    Text(
        text = if (timeLeft == null) count else "$count · $timeLeft",
        style = MaterialTheme.typography.bodySmall,
        color = Color.White.copy(alpha = 0.68f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
