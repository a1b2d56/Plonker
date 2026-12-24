package com.music.bitchord.ui.components

import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf

/** One owner for the activity flag. An alert may still be fading out as another opens. */
internal class ScreenPrivacy(private val window: Window) {
    private var sensitiveScreens = 0
    private var blockAll = false

    fun setBlockAll(block: Boolean) {
        blockAll = block
        update()
    }

    fun enter() {
        sensitiveScreens++
        update()
    }

    fun leave() {
        sensitiveScreens--
        update()
    }

    private fun update() {
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        if (blockAll || sensitiveScreens > 0) window.addFlags(flag) else window.clearFlags(flag)
    }
}

internal val LocalScreenPrivacy = staticCompositionLocalOf<ScreenPrivacy?> { null }

/** Keep the window secure for the full lifetime of the form, including its exit animation. */
@Composable
internal fun ProtectCredentialScreen() {
    val privacy = LocalScreenPrivacy.current ?: return
    DisposableEffect(privacy) {
        privacy.enter()
        onDispose { privacy.leave() }
    }
}
