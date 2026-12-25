package com.music.bitchord.ui.components

import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf

/** One owner for the activity flag. An alert may still be fading out as another opens. */
internal class ScreenPrivacy(private val window: Window) {
    private var sensitiveScreens = 0
    private var blockAll = false
    private var originalTouchFilter = false
    private var originalCaptureMode = View.IMPORTANT_FOR_CONTENT_CAPTURE_AUTO

    fun setBlockAll(block: Boolean) {
        blockAll = block
        update()
    }

    fun enter() {
        if (++sensitiveScreens != 1) return
        update()
        val root = window.decorView
        originalTouchFilter = root.filterTouchesWhenObscured
        originalCaptureMode = root.importantForContentCapture
        root.filterTouchesWhenObscured = true
        root.importantForContentCapture = View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS
        hideOverlays(true)
    }

    fun leave() {
        if (--sensitiveScreens != 0) return
        window.decorView.filterTouchesWhenObscured = originalTouchFilter
        window.decorView.importantForContentCapture = originalCaptureMode
        hideOverlays(false)
        update()
    }

    private fun hideOverlays(hide: Boolean) {
        try {
            window.setHideOverlayWindows(hide)
        } catch (_: SecurityException) {
            // Retain the touch filter and secure flag on builds that deny this permission.
        }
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
