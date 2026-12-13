package ru.theairblow.turnable.platform

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

actual val vkWebLogin: Boolean = true

private const val LOGIN_URL = "https://vk.ru"
private const val COOKIE_URL = "https://login.vk.ru"
private const val POLL_MS = 700L

/** The `p` cookie out of a CookieManager header, or null until the user has signed in. */
internal fun pCookieFrom(header: String?): String? =
    header?.split(";")?.map { it.trim() }?.firstOrNull { it.startsWith("p=") }
        ?.removePrefix("p=")?.trim('"')?.takeIf { it.isNotBlank() }

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun VkLoginWebView(onCookie: (String) -> Unit, modifier: Modifier) {
    var progress by remember { mutableIntStateOf(0) }
    var lastCookie by remember { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val deliver by rememberUpdatedState(onCookie)

    DisposableEffect(Unit) {
        val handler = Handler(Looper.getMainLooper())
        val poll = object : Runnable {
            override fun run() {
                // The cookie is HttpOnly, so only the CookieManager can read it
                val cookie = pCookieFrom(CookieManager.getInstance().getCookie(COOKIE_URL))
                if (cookie != null && cookie != lastCookie) {
                    lastCookie = cookie
                    deliver(cookie)
                }
                handler.postDelayed(this, POLL_MS)
            }
        }
        handler.postDelayed(poll, POLL_MS)
        onDispose {
            handler.removeCallbacks(poll)
            webView?.let {
                it.stopLoading()
                CookieManager.getInstance().removeAllCookies(null)
                it.destroy()
            }
        }
    }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    // A fresh session, so the login form asks for credentials instead of reusing an old account
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    WebStorage.getInstance().deleteAllData()
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        setSupportZoom(true)
                        builtInZoomControls = true
                        displayZoomControls = false
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean =
                            // Keep the page out of the VK app and any other deep link
                            req.url.scheme.let { it != "http" && it != "https" }
                    }
                    webChromeClient = object : android.webkit.WebChromeClient() {
                        override fun onProgressChanged(view: WebView, newProgress: Int) {
                            progress = newProgress
                        }
                    }
                    webView = this
                    loadUrl(LOGIN_URL)
                }
            },
        )
        if (progress in 1..99) LinearProgressIndicator(
            progress = { progress / 100f }, modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
        )
        if (progress == 0) CircularProgressIndicator(Modifier.align(Alignment.Center))
    }
}
