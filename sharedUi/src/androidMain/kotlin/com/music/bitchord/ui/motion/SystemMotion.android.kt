package com.music.bitchord.ui.motion

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

actual object SystemMotion {
    private val _reduceMotion = MutableStateFlow(false)
    actual val reduceMotion: StateFlow<Boolean> = _reduceMotion.asStateFlow()

    @Volatile
    private var watching = false

    /** Starts observing OS animator scale changes from Application startup. */
    fun watch(context: Context) {
        val resolver = context.applicationContext.contentResolver
        val refresh = {
            _reduceMotion.value = runCatching {
                Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            }.getOrDefault(false)
        }
        refresh()
        if (watching) return
        watching = true
        runCatching {
            resolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                false,
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) = refresh()
                },
            )
        }
    }
}
