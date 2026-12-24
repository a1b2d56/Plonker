package com.music.bitchord.ui.motion

import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

const val STEADY_WAIT_SETTINGS_MS = 200L
const val STEADY_WAIT_POPOVER_MS = 150L
const val STEADY_WAIT_HELD_MENU_MS = 90L
const val STEADY_WAIT_DIALOG_MS = 60L

private const val STEADY_MAX_LATE_FRAMES = 3
private const val STEADY_LATE_THRESHOLD_NS = 28_000_000L

/**
 * Absorbs up to [maxLateFrames] heavy Frame-0 layout/shader spikes and optionally awaits [isReady]
 * within [maxWaitMs], so entrance springs begin from rest cleanly instead of jumping mid-flight.
 */
suspend fun awaitSteadyTransitionStart(
    maxWaitMs: Long,
    reduceMotion: Boolean = false,
    maxLateFrames: Int = STEADY_MAX_LATE_FRAMES,
    isReady: (() -> Boolean)? = null,
) {
    if (reduceMotion || maxWaitMs <= 0L) return
    val deadlineNs = System.nanoTime() + maxWaitMs * 1_000_000L
    withFrameNanos { }
    var lastFrameNs = withFrameNanos { it }
    var lateFrames = 0
    while (lateFrames < maxLateFrames && System.nanoTime() < deadlineNs) {
        val nextFrameNs = withFrameNanos { it }
        val deltaNs = nextFrameNs - lastFrameNs
        lastFrameNs = nextFrameNs
        if (deltaNs > STEADY_LATE_THRESHOLD_NS) {
            lateFrames++
        } else {
            break
        }
    }
    if (isReady != null && !isReady()) {
        val remainingMs = ((deadlineNs - System.nanoTime()) / 1_000_000L).coerceAtLeast(1L)
        if (remainingMs > 0L) {
            withTimeoutOrNull(remainingMs) {
                snapshotFlow { isReady() }.first { it }
            }
        }
    }
}
