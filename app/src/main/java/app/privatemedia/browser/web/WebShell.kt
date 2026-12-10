package app.privatemedia.browser.web

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.privatemedia.browser.core.AdBlockEngine
import app.privatemedia.browser.core.BlockStats
import app.privatemedia.browser.core.DEFAULT_HOME
import app.privatemedia.browser.core.Net
import app.privatemedia.browser.core.Prefs
import app.privatemedia.browser.core.ScrollStore
import app.privatemedia.browser.core.Sites
import java.io.ByteArrayInputStream
import java.util.LinkedHashMap

class WebState {
    var progress by mutableIntStateOf(0)
    var canBack by mutableStateOf(false)
    var canForward by mutableStateOf(false)
    var title by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
    var currentUrl by mutableStateOf(Sites.active.url)
    var crashToken by mutableIntStateOf(0)

    @Volatile
    var prefs: Prefs = Prefs()

    val scrollMemory = object : LinkedHashMap<String, Int>() {
        init {
            putAll(ScrollStore.all())
        }

        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>?) = size > 200
    }

    fun crash() {
        crashToken++
    }
}

fun Context.findActivity(): Activity? {
    var ctx: Context = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

object FullscreenVideo {
    private var container: FrameLayout? = null
    private var callback: WebChromeClient.CustomViewCallback? = null
    private var host: Activity? = null

    val isShowing: Boolean get() = container != null

    fun show(activity: Activity, view: View, cb: WebChromeClient.CustomViewCallback) {
        dismiss()
        val root = activity.window.decorView as? FrameLayout ?: return
        val frame = FrameLayout(activity)
        frame.setBackgroundColor(Color.BLACK)
        frame.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(frame, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        container = frame
        callback = cb
        host = activity
        @Suppress("DEPRECATION")
        activity.window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }

    fun dismiss() {
        container?.let { (it.parent as? ViewGroup)?.removeView(it) }
        container = null
        callback = null
        host?.let { act ->
            @Suppress("DEPRECATION")
            act.window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        }
        host = null
    }

    fun exit() {
        val cb = callback
        dismiss()
        cb?.onCustomViewHidden()
    }
}

@SuppressLint("SetJavaScriptEnabled")
fun createWebView(context: Context, state: WebState): WebView {
    val web = WebView(context)
    web.setBackgroundColor(Color.BLACK)
    web.isVerticalScrollBarEnabled = false
    web.scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
    web.setLayerType(View.LAYER_TYPE_HARDWARE, null)

    web.settings.apply {
        javaScriptEnabled = true
        javaScriptCanOpenWindowsAutomatically = false
        domStorageEnabled = true
        databaseEnabled = true
        loadsImagesAutomatically = true
        blockNetworkImage = false
        mediaPlaybackRequiresUserGesture = true
        allowFileAccess = false
        allowContentAccess = false
        setSupportMultipleWindows(false)
        setSupportZoom(false)
        builtInZoomControls = false
        displayZoomControls = false
        useWideViewPort = true
        loadWithOverviewMode = true
        cacheMode = WebSettings.LOAD_DEFAULT
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        setGeolocationEnabled(false)
        textZoom = 100
        userAgentString = Net.UA
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            safeBrowsingEnabled = true
            web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        }
    }

    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(web, false)

    web.webViewClient = object : WebViewClient() {

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url.toString()
            if (url == "about:blank") return false
            val scheme = request.url.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") return true
            val kind = AdBlockEngine.classify(url)
            if (kind != null) {
                BlockStats.addPopup()
                return true
            }
            val host = request.url.host?.lowercase() ?: return true
            if (AdBlockEngine.isAllowlisted(host)) return false
            return !state.prefs.externalLinksInApp
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            if (!state.prefs.adblockEnabled) return null
            if (request.isForMainFrame) return null
            val kind = AdBlockEngine.classify(request.url.toString()) ?: return null
            BlockStats.add(kind)
            return WebResourceResponse(
                "text/plain",
                "utf-8",
                ByteArrayInputStream(ByteArray(0)),
            )
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
            state.currentUrl = url ?: state.currentUrl
            state.error = null
            inject(view, state)
        }

        override fun onPageCommitVisible(view: WebView, url: String?) {
            inject(view, state)
        }

        override fun onPageFinished(view: WebView, url: String?) {
            state.canBack = view.canGoBack()
            state.canForward = view.canGoForward()
            state.title = view.title ?: ""
            inject(view, state)
            val key = url ?: return
            if (!state.prefs.saveScroll) return
            val y = state.scrollMemory[key] ?: return
            view.evaluateJavascript(PageScripts.restoreScroll(y), null)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            state.canBack = view.canGoBack()
            state.canForward = view.canGoForward()
            state.currentUrl = url ?: state.currentUrl
            url?.let { visited -> Sites.siteOf(visited)?.let { site -> Sites.setLastUrl(site.id, visited) } }
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) {
                state.error = "خطای شبکه (${error.errorCode}). اتصال اینترنت را بررسی کنید."
            }
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
            if (request.isForMainFrame && errorResponse.statusCode >= 400) {
                state.error = "پاسخ ناموفق از سرور: HTTP ${errorResponse.statusCode}"
            }
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            state.error = "پروسه‌ی نمایش‌گر از کار افتاد و بازسازی شد."
            state.crash()
            return true
        }
    }

    web.webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            state.progress = newProgress
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            state.title = title ?: ""
        }

        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: android.os.Message,
        ): Boolean {
            BlockStats.addPopup()
            return false
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            val activity = view.context.findActivity() ?: return
            FullscreenVideo.show(activity, view, callback)
        }

        override fun onHideCustomView() {
            FullscreenVideo.dismiss()
        }
    }

    web.loadUrl(Sites.lastUrl(Sites.activeId) ?: Sites.active.url)
    return web
}

private fun inject(view: WebView, state: WebState) {
    val prefs = state.prefs
    val width = if (prefs.memorySaver) minOf(prefs.thumbWidth, 240) else prefs.thumbWidth
    view.evaluateJavascript(PageScripts.init(width, prefs.memorySaver), null)
}

fun restoreScrollNow(web: WebView, state: WebState) {
    if (!state.prefs.saveScroll) return
    val url = web.url ?: return
    val y = state.scrollMemory[url] ?: return
    if (y <= 0) return
    web.evaluateJavascript(PageScripts.restoreScroll(y), null)
}

fun saveScrollNow(web: WebView, state: WebState) {
    if (!state.prefs.saveScroll) return
    val url = web.url ?: return
    web.evaluateJavascript(PageScripts.saveScroll()) { value ->
        val y = value?.trim('"')?.toIntOrNull() ?: 0
        state.scrollMemory[url] = y
        ScrollStore.put(url, y)
    }
}

@Composable
fun WebScreen(
    webView: WebView,
    state: WebState,
    prefs: Prefs,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(prefs) {
        state.prefs = prefs
        inject(webView, state)
    }

    val ads by BlockStats.ads.collectAsStateWithLifecycle()

    Column(modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        saveScrollNow(webView, state)
                        if (webView.canGoBack()) webView.goBack()
                    }, enabled = state.canBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "بازگشت")
                    }
                    IconButton(onClick = {
                        if (webView.canGoForward()) webView.goForward()
                    }, enabled = state.canForward) {
                        Icon(Icons.Default.ArrowForward, contentDescription = "جلو")
                    }
                    IconButton(onClick = { webView.reload() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "تازه‌سازی")
                    }
                    IconButton(onClick = { webView.loadUrl(Sites.active.url) }) {
                        Icon(Icons.Default.Home, contentDescription = "خانه")
                    }
                    Text(
                        text = state.title.ifBlank { state.currentUrl.substringAfter("://").substringBefore("/") },
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            Icons.Default.Block,
                            contentDescription = "مسدودشده",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(text = ads.toString(), style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "تنظیمات")
                    }
                }
                if (state.progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { state.progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        Box(Modifier.weight(1f)) {
            AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
            state.error?.let { message ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Text(message, style = MaterialTheme.typography.bodyLarge)
                        Button(onClick = {
                            state.error = null
                            webView.reload()
                        }) { Text("تلاش مجدد") }
                    }
                }
            }
        }
    }
}
