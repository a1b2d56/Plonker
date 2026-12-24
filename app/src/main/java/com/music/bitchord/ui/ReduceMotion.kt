package com.music.bitchord.ui

import android.content.Context
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.motion.SystemMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Combines the in-app "Reduce animation" toggle with the system's animator
 * duration scale (`SystemMotion`) so every frame loop and spring honours both.
 */
object ReduceMotion {
    val enabled: StateFlow<Boolean> =
        combine(AppSettings.reduceAnimation, SystemMotion.reduceMotion) { app, system -> app || system }
            .stateIn(
                CoroutineScope(Dispatchers.Unconfined),
                SharingStarted.Eagerly,
                AppSettings.reduceAnimation.value || SystemMotion.reduceMotion.value,
            )

    fun watch(context: Context) {
        SystemMotion.watch(context)
    }
}
