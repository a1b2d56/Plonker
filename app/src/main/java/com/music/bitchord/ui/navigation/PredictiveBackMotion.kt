package com.music.bitchord.ui.navigation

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
