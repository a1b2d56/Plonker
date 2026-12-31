package com.music.bitchord.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.playback.SleepTimer
import kotlinx.coroutines.delay
import java.util.Locale

/** A replacement timer gets a fresh value immediately. Paused timers never tick. */
@Composable
internal fun remainingSleepMs(timer: SleepTimer.Countdown): Long {
    if (timer is SleepTimer.Paused) return timer.remainingMs()
    return key(timer) {
        val left by produceState(timer.remainingMs()) {
            while (value > 0) {
                delay((value - 1) % 1_000 + 1)
                value = timer.remainingMs()
            }
        }
        left
    }
}

internal fun sleepTimerClock(ms: Long): String {
    val seconds = (ms.coerceAtLeast(0L) + 999L) / 1_000L
    return if (seconds >= 3_600L) {
        "%d:%02d:%02d".format(Locale.ROOT, seconds / 3_600, seconds / 60 % 60, seconds % 60)
    } else {
        "%d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)
    }
}

/** The menu, TV and bedside clock all show the same status. */
@Composable
internal fun sleepTimerStatus(): String? {
    val state by SleepTimer.state.collectAsStateWithLifecycle()
    return when (val timer = state) {
        SleepTimer.Off -> null
        is SleepTimer.Songs -> if (timer.songsRemaining == 1) stringResource(R.string.after_this_song)
            else pluralStringResource(R.plurals.song_count_plural, timer.songsRemaining, timer.songsRemaining)
        is SleepTimer.Paused -> stringResource(R.string.sleep_timer_paused, sleepTimerClock(timer.remainingMs()))
        is SleepTimer.Running -> sleepTimerClock(remainingSleepMs(timer))
    }
}

@Composable
internal fun SleepTimerHeader(timer: SleepTimer.State, onBack: () -> Unit) {
    val left = if (timer is SleepTimer.Countdown) remainingSleepMs(timer) else 0L
    SongMenuHeader(
        title = stringResource(R.string.sleep_timer),
        subtitle = when (timer) {
            is SleepTimer.Running -> stringResource(R.string.pause_countdown, sleepTimerClock(left))
            is SleepTimer.Paused -> stringResource(R.string.sleep_timer_paused, sleepTimerClock(left))
            is SleepTimer.Songs -> if (timer.songsRemaining == 1) stringResource(R.string.pause_after_song)
                else pluralStringResource(R.plurals.song_count_plural, timer.songsRemaining, timer.songsRemaining)
            SleepTimer.Off -> null
        },
        onBack = onBack,
    )
    if (timer !is SleepTimer.Countdown) return

    val colors = iosMenuColors()
    val paused = timer is SleepTimer.Paused
    val step = SleepTimer.STEP_MINUTES
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TimerStepButton(-step, enabled = timer.canAdjust(-step, left))
        IconButton(onClick = { if (paused) SleepTimer.resume() else SleepTimer.pause() }) {
            Icon(
                imageVector = if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = stringResource(if (paused) R.string.resume_sleep_timer else R.string.pause_sleep_timer),
                tint = colors.label,
            )
        }
        TimerStepButton(step, enabled = timer.canAdjust(step, left))
    }
}

@Composable
private fun TimerStepButton(delta: Int, enabled: Boolean) {
    val colors = iosMenuColors()
    TextButton(onClick = { SleepTimer.adjust(delta) }, enabled = enabled) {
        val label = if (delta < 0) R.string.sleep_timer_less else R.string.sleep_timer_more
        Text(stringResource(label, SleepTimer.STEP_MINUTES), color = if (enabled) colors.label else colors.secondaryLabel)
    }
}
