package com.music.bitchord.auth

import android.webkit.WebSettings
import android.webkit.WebView

/** Apply before loading a sign-in page, also on secondary windows created by the provider. */
@Suppress("DEPRECATION")
internal fun WebView.protectSignInContent() {
    isSaveEnabled = false
    settings.apply {
        allowFileAccess = false
        allowContentAccess = false
        allowFileAccessFromFileURLs = false
        allowUniversalAccessFromFileURLs = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        safeBrowsingEnabled = true
        setGeolocationEnabled(false)
    }
}
