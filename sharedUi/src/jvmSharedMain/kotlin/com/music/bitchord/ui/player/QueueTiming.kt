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
import androidx.compose.runtime.structuralEqualityPolicy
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

/** Unknown tracks make the known duration a lower bound. Never estimate their lengths. */
internal data class QueueTiming(val knownMs: Long, val partial: Boolean = false) {
    fun remaining(elapsedMs: Long, currentMs: Long): QueueTiming? {
        if (currentMs <= 0L) return copy(partial = true)
        val currentLeft = currentMs - elapsedMs.coerceIn(0L, currentMs)
        if (Long.MAX_VALUE - knownMs - 999L < currentLeft) return null
        val total = knownMs + currentLeft
        // Round down a lower bound and round up an exact countdown, like the scrubber.
        val shown = if (partial) total / 1000L * 1000L else remainingShownMs(0L, total)
        return copy(knownMs = shown)
    }

    fun label(): String {
        val time = scrubberEndTime(0L, knownMs, showTotal = true)
        return if (partial) "$time+" else time
    }
}

internal fun QueueTracks.timing(): QueueTiming? =
    QueueSection.entries.asSequence().flatMap { this[it] }.timing(upcomingCount)

/** A vanished selection or an overflowing total is invalid, even as a lower bound. */
private fun Sequence<QueueTrack>.timing(expected: Int): QueueTiming? {
    var total = 0L
    var count = 0
    var partial = false
    for (row in this) {
        val duration = row.song.durationMillis()
        if (duration <= 0) partial = true
        else if (Long.MAX_VALUE - total < duration) return null
        else total += duration
        count++
    }
    return if (count == expected && total > 0L) QueueTiming(total, partial) else null
}

internal fun selectedTiming(rows: List<QueueTrack>, keys: Set<String>): QueueTiming? =
    if (keys.isEmpty()) null else rows.asSequence().filter { it.key in keys }.timing(keys.size)

@Composable
internal fun selectedQueueTime(rows: List<QueueTrack>, keys: Set<String>): String? {
    if (keys.isEmpty()) return null
    var duration by remember(rows, keys) { mutableStateOf<QueueTiming?>(null) }
    LaunchedEffect(rows, keys) {
        duration = withContext(Dispatchers.Default) { selectedTiming(rows, keys) }
    }
    return duration?.label()
}

@Composable
internal fun QueueSummary(tracks: QueueTracks, position: PlaybackPosition?, durationMs: Long, repeatMode: Int) {
    if (tracks.upcomingCount == 0) return
    // Show the count immediately. Never carry a previous queue's time across an edit.
    var timing by remember(tracks) { mutableStateOf<QueueTiming?>(null) }
    val showTime = position != null && repeatMode == RepeatModes.OFF
    LaunchedEffect(tracks, showTime) {
        if (showTime && timing == null) {
            timing = withContext(Dispatchers.Default) { tracks.timing() }
        }
    }
    val remaining by remember(tracks, position, durationMs, showTime) {
        derivedStateOf(structuralEqualityPolicy()) {
            if (!showTime) null else timing?.remaining(position.positionMs, durationMs)
        }
    }
    val count = stringResource(Res.string.up_next) + " · " + tracks.upcomingCount
    val timeLeft = remaining?.let { stringResource(Res.string.queue_time_left, it.label()) }
    Text(
        text = if (timeLeft == null) count else "$count · $timeLeft",
        style = MaterialTheme.typography.bodySmall,
        color = Color.White.copy(alpha = 0.68f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
