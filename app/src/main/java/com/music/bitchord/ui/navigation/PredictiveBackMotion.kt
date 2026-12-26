package com.music.bitchord.ui.navigation

import androidx.activity.BackEventCompat
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// A finger held still sends no further progress. Keep only its latest position during
// entry and apply it when the surface settles, even if the user never moves again.
// A quick release (including button Back) must never wait for entry to finish.
internal suspend fun Flow<BackEventCompat>.collectBackPreview(
    ready: () -> Boolean,
    preview: (BackEventCompat) -> Unit,
) = coroutineScope {
    var held: BackEventCompat? = null
    var waiting: Job? = null
    try {
        collect { event ->
            if (ready()) {
                held = null
                preview(event)
            } else {
                held = event
                if (waiting?.isActive != true) {
                    waiting = launch(start = CoroutineStart.UNDISPATCHED) {
                        snapshotFlow(ready).first { it }
                        held?.let(preview)
                        held = null
                    }
                }
            }
        }
    } finally {
        waiting?.cancel()
    }
}

// The Android gesture previews only part of the trip. At commit the dock's
// open fraction carries the whole preview (including the cover) back to zero.
internal fun playerBackDropPx(progress: Float, heightPx: Float, openFraction: Float): Float =
    heightPx.coerceAtLeast(0f) * 0.28f * progress.coerceIn(0f, 1f) * openFraction.coerceIn(0f, 1f)

internal fun playerBackCornerPx(progress: Float, maxCornerPx: Float): Float =
    maxCornerPx * (progress * 3f).coerceIn(0f, 1f)

internal fun playerBackScrim(openFraction: Float, progress: Float): Float =
    openFraction.coerceIn(0f, 1f) * (1f - 0.55f * progress.coerceIn(0f, 1f))

// Horizontal preview exposes at most 85% of the previous page. Use the same
// displacement during the committed slide so the corners don't jump at release.
internal const val CUPERTINO_HORIZONTAL_PREDICTIVE_MAX = 0.85f

internal fun horizontalBackCornerFraction(displacement: Float): Float =
    (4f * displacement / CUPERTINO_HORIZONTAL_PREDICTIVE_MAX).coerceIn(0f, 1f)
