package com.music.bitchord.ui.motion

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

actual object SystemMotion {
    private val _reduceMotion = MutableStateFlow(false)
    actual val reduceMotion: StateFlow<Boolean> = _reduceMotion.asStateFlow()
}
