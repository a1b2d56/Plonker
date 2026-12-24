package com.music.bitchord.ui.motion

import kotlinx.coroutines.flow.StateFlow

/**
 * Exposes platform-level reduced-motion accessibility state (for instance
 * Android's animator duration scale set to 0).
 */
expect object SystemMotion {
    val reduceMotion: StateFlow<Boolean>
}
