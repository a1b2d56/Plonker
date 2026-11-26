package com.music.bitchord.auth

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.music.bitchord.data.tidal.TidalLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

private const val LOGIN_URL = "https://listen.tidal.com/login"
private val PLAYER_ORIGINS = setOf("https://listen.tidal.com")

private val TIDAL_COOKIE_URLS = listOf(
    "https://listen.tidal.com",
    "https://login.tidal.com",
    "https://tidal.com",
)

private val LOGIN_HOST_SUFFIXES = listOf(
    "tidal.com", "google.com", "gstatic.com", "facebook.com", "apple.com", "twitter.com",
)

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

private fun hostMatches(uri: Uri?, suffixes: List<String>): Boolean {
    if (uri?.scheme != "https") return false
    val host = uri.host?.lowercase() ?: return false
    return suffixes.any { host == it || host.endsWith(".$it") }
}

private fun isLoginHost(uri: Uri?) = hostMatches(uri, LOGIN_HOST_SUFFIXES)

private fun isPlayerPage(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    return uri.scheme == "https" && uri.host?.equals("listen.tidal.com", ignoreCase = true) == true
}

@SuppressLint("RequiresFeature")
private fun WebView.hideAppIdentity() {
    if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
        WebSettingsCompat.setRequestedWithHeaderOriginAllowList(settings, emptySet())
    }
}

@SuppressLint("RequiresFeature")
private fun WebView.disableForcedDarkening() {
    if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
        WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, false)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        isForceDarkAllowed = false
    }
}

private fun destroyLater(webView: WebView) {
    Handler(Looper.getMainLooper()).postDelayed({
        runCatching { webView.destroy() }
    }, 500)
}

/** Clears stored Tidal session cookies and cached web storage. */
fun clearTidalWebSession() {
    val cookies = CookieManager.getInstance()
    for (url in TIDAL_COOKIE_URLS) {
        val names = cookies.getCookie(url)?.split(";")
            ?.map { it.substringBefore("=").trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        for (name in names) {
            val expired = "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/"
            cookies.setCookie(url, expired)
            cookies.setCookie(url, "$expired; Domain=.tidal.com")
        }
        runCatching { WebStorage.getInstance().deleteOrigin(url) }
    }
    cookies.flush()
}

/**
 * Hook script injected ONLY on listen.tidal.com (never on login.tidal.com),
 * ensuring bot-detection integrity checks on sign-in pages are not tripped.
 */
private const val HOOK_JS = """
(function() {
  if (window.__plonkerHooked) return;
  window.__plonkerHooked = true;
  function send(token) {
    var bridge = window.PlonkerCapture;
    if (!bridge) return;
    if (typeof bridge.postMessage === 'function') bridge.postMessage(token);
    else bridge.onToken(token);
  }
  function checkHeader(name, value) {
    try {
      if (name && String(name).toLowerCase() === 'authorization' && value && String(value).indexOf('Bearer ') === 0) {
        send(String(value).substring(7).trim());
      }
    } catch(e) {}
  }
  var origSet = XMLHttpRequest.prototype.setRequestHeader;
  XMLHttpRequest.prototype.setRequestHeader = function(name, value) {
    checkHeader(name, value);
    return origSet.apply(this, arguments);
  };
  var origFetch = window.fetch;
  window.fetch = function(url, init) {
    try {
      if (init && init.headers) {
        if (init.headers instanceof Headers) {
          checkHeader('authorization', init.headers.get('authorization'));
        } else if (typeof init.headers === 'object') {
          for (var k in init.headers) checkHeader(k, init.headers[k]);
        }
      }
    } catch(e) {}
    return origFetch.apply(this, arguments);
  };
})();
"""

/** How long a token that failed its check waits before it is checked again. */
private const val TOKEN_RETRY_MS = 5_000L

/**
 * In-app Tidal sign-in using the desktop web player.
 * Intercepts Bearer tokens when the web app authenticates on listen.tidal.com,
 * verifies them, and calls [onConnected].
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TidalLoginScreen(
    onConnected: (token: String, userId: String, countryCode: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var mainWebView by remember { mutableStateOf<WebView?>(null) }
    var popupWebView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // The bridge and the WebView client outlive this composition's lambdas.
    val currentOnConnected by rememberUpdatedState(onConnected)
    // Tokens arrive on two background threads at once: the page's bridge, and
    // the request interceptor, which sees one on every call the player makes.
    // Whichever claims [verifying] first checks its token and the rest are
    // dropped until it's done. A token that failed waits a few seconds before
    // it is checked again; otherwise every request after it starts a check.
    val verifying = remember { AtomicBoolean(false) }
    val connected = remember { AtomicBoolean(false) }
    val failedAt = remember { ConcurrentHashMap<String, Long>() }

    fun handleToken(token: String, view: WebView) {
        if (token.isBlank() || connected.get()) return
        val failed = failedAt[token]
        if (failed != null && SystemClock.elapsedRealtime() - failed < TOKEN_RETRY_MS) return
        if (!verifying.compareAndSet(false, true)) return
        scope.launch {
            try {
                val session = TidalLibrary.verifySession(token)
                if (session != null) {
                    connected.set(true)
                    withContext(Dispatchers.Main) {
                        view.visibility = View.GONE
                        popupWebView?.visibility = View.GONE
                        currentOnConnected(token, session.userId, session.countryCode)
                    }
                } else {
                    failedAt[token] = SystemClock.elapsedRealtime()
                }
            } finally {
                verifying.set(false)
            }
        }
    }

    class Bridge(private val viewRef: () -> WebView?) {
        @JavascriptInterface
        fun onToken(token: String) {
            val v = viewRef() ?: return
            handleToken(token, v)
        }
    }

    val bridge = remember { Bridge { mainWebView } }
    val documentStartSupported = remember {
        WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
    }

    fun WebView.configure(isPopup: Boolean) {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        @Suppress("DEPRECATION")
        settings.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        settings.allowUniversalAccessFromFileURLs = false
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.setSupportMultipleWindows(true)
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.userAgentString = DESKTOP_USER_AGENT
        setBackgroundColor(0xFF121212.toInt())

        hideAppIdentity()
        disableForcedDarkening()

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

        if (!isPopup) {
            // A JavascriptInterface answers every frame of every page, the Google,
            // Facebook and Apple sign-in pages and their iframes included. A web
            // message listener is injected only into frames from listen.tidal.com.
            // The interface stays as the fallback for a WebView too old for it.
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                WebViewCompat.addWebMessageListener(this, "PlonkerCapture", PLAYER_ORIGINS) { view, message, _, _, _ ->
                    message.data?.let { handleToken(it, view) }
                }
            } else {
                addJavascriptInterface(bridge, "PlonkerCapture")
            }
            // Document-start injection restricted exclusively to listen.tidal.com
            if (documentStartSupported) {
                runCatching {
                    WebViewCompat.addDocumentStartJavaScript(this, HOOK_JS, PLAYER_ORIGINS)
                }
            }
        }

        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean = !isLoginHost(request.url)

            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                val authHeader = request.requestHeaders?.let {
                    it["authorization"] ?: it["Authorization"]
                }
                if (authHeader?.startsWith("Bearer ", ignoreCase = true) == true) {
                    val token = authHeader.substring(7).trim()
                    mainWebView?.let { handleToken(token, it) }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (!isPopup) {
                    canGoBack = view.canGoBack()
                }
                // Only inject on listen.tidal.com — sign-in pages (login.tidal.com) remain completely clean
                if (isPlayerPage(url)) {
                    view.evaluateJavascript(HOOK_JS, null)
                }
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message,
            ): Boolean {
                if (!isUserGesture) return false
                val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                popupWebView?.let(::destroyLater)
                val popup = WebView(view.context).apply { configure(isPopup = true) }
                popupWebView = popup
                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                val protectedMedia = arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)
                if (request.resources.any { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }) {
                    request.grant(protectedMedia)
                } else {
                    request.deny()
                }
            }

            override fun onCloseWindow(window: WebView) {
                if (window == popupWebView) {
                    popupWebView = null
                    destroyLater(window)
                }
            }
        }
    }

    BackHandler(enabled = popupWebView != null || canGoBack) {
        val popup = popupWebView
        val main = mainWebView
        when {
            popup != null && popup.canGoBack() -> popup.goBack()
            popup != null -> {
                popupWebView = null
                destroyLater(popup)
            }
            main != null && main.canGoBack() -> main.goBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            popupWebView?.let(::destroyLater)
            popupWebView = null
            mainWebView?.let {
                it.stopLoading()
                destroyLater(it)
            }
            mainWebView = null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    configure(isPopup = false)
                    loadUrl(LOGIN_URL)
                    mainWebView = this
                }
            },
        )
        popupWebView?.let { popup ->
            key(popup) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF121212)),
                    factory = { popup },
                )
            }
        }
    }
}
