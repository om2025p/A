package dev.openhands.cloud.web

import android.app.Activity
import android.graphics.Bitmap
import android.content.ComponentCallbacks2
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Message
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebStorage
import android.webkit.WebViewClient
import androidx.core.content.ContextCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewRenderProcessClient
import dev.openhands.cloud.AppGraph
import dev.openhands.cloud.R
import dev.openhands.cloud.data.NetworkStatus
import dev.openhands.cloud.data.PageStatus
import dev.openhands.cloud.data.SandboxStatus
import dev.openhands.cloud.data.ScrollPosition
import dev.openhands.cloud.data.SessionError
import dev.openhands.cloud.data.SessionSnapshot
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

class WebSession(
    private val activity: Activity,
    private val container: ViewGroup,
    private val listener: Listener,
) {
    interface Listener {
        fun onFileChooserRequested(
            params: WebChromeClient.FileChooserParams,
            callback: android.webkit.ValueCallback<Array<Uri>>,
        )
        fun onDownloadRequested(request: DownloadRequest)
        fun onExternalUrl(uri: Uri)
        fun onSandboxLost(status: SandboxStatus.Lost)
        fun onRendererLost()
        fun onRestoreBanner(snapshot: SessionSnapshot)
        fun onMessage(message: String)
    }

    sealed interface RecoveryResult {
        data object Healthy : RecoveryResult
        data object Reloaded : RecoveryResult
        data object RendererRecreated : RecoveryResult
        data object SandboxLost : RecoveryResult
        data object Offline : RecoveryResult
        data object Throttled : RecoveryResult
        data class Failed(val error: SessionError) : RecoveryResult
    }

    private val settings get() = AppGraph.settings
    private val repository get() = AppGraph.sessions
    private val appState get() = AppGraph.appState
    private val mainHandler = Handler(Looper.getMainLooper())
    private val reloadGuard = ReloadGuard()
    private val consoleBuffer = ArrayDeque<String>()
    private val rendererRecoveries = ArrayDeque<Long>()

    private var webView: WebView? = null
    private var currentUrl: String? = null
    private var lastTitle: String? = null
    private var lastScroll: List<ScrollPosition> = emptyList()
    private var pendingScroll: List<ScrollPosition> = emptyList()
    private var sandboxLost: SandboxStatus.Lost? = null
    private var suspicionCount = 0
    private var suspicionAt = 0L
    private var hadMainFrameError = false
    private var pageReady = false
    private var inspecting = false
    private var resumed = false
    private var destroyed = false
    private var rendererDead = false
    private var pausedByUs = false
    private var pendingAutoRetry: Runnable? = null
    private var lastSnapshotSaveAt = 0L
    private var trackerInstalledUrl: String? = null
    private var restoreBannerShown = false

    private val inspectionRunnable = Runnable { inspectNow() }

    fun start(savedState: Bundle?, coldSnapshot: SessionSnapshot?) {
        val view = createWebView()
        if (savedState != null) {
            currentUrl = savedState.getString(KEY_URL)
            lastTitle = savedState.getString(KEY_TITLE)
            lastScroll = SessionSnapshot.parseScroll(savedState.getString(KEY_SCROLL))
            pendingScroll = lastScroll
            restoreSandboxFromBundle(savedState)
            val restored = runCatching { view.restoreState(savedState) }.getOrNull()
            val restoredUrl = view.url
            if (restored == null || restoredUrl == null || restoredUrl == "about:blank") {
                loadUrl(currentUrl ?: OpenHandsUrls.BASE_URL)
            } else {
                currentUrl = restoredUrl
                appState.currentUrl.value = restoredUrl
                pageReady = true
                appState.page.value = PageStatus.Ready(restoredUrl)
                scheduleInspection(1_500L)
                restoreScrollIfNeeded()
            }
        } else {
            val shouldRestore = coldSnapshot != null &&
                settings.current.value.autoRestoreLastConversation &&
                OpenHandsUrls.isRestorable(coldSnapshot.url)
            if (shouldRestore && coldSnapshot != null) {
                currentUrl = coldSnapshot.url
                lastTitle = coldSnapshot.title
                lastScroll = coldSnapshot.scroll
                pendingScroll = coldSnapshot.scroll
                if (coldSnapshot.sandboxLostAt != null) {
                    sandboxLost = SandboxStatus.Lost(
                        url = coldSnapshot.url,
                        evidence = coldSnapshot.sandboxEvidence.orEmpty(),
                        detectedAt = coldSnapshot.sandboxLostAt,
                        source = "saved",
                    )
                    appState.sandbox.value = sandboxLost!!
                }
                if (!restoreBannerShown) {
                    restoreBannerShown = true
                    listener.onRestoreBanner(coldSnapshot)
                }
                loadUrl(coldSnapshot.url)
            } else {
                loadUrl(OpenHandsUrls.BASE_URL)
            }
        }
    }

    fun onResume() {
        if (destroyed) return
        resumed = true
        if (pausedByUs) {
            webView?.onResume()
            pausedByUs = false
        }
        webView?.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        if (settings.current.value.sandboxDetection && sandboxLost == null) scheduleInspection(900L)
        val page = appState.page.value
        if (page is PageStatus.Failed && page.error.retryable && AppGraph.network.isUsable()) {
            scheduleAutoRetry()
        }
    }

    fun onPause() {
        if (destroyed) return
        resumed = false
        mainHandler.removeCallbacks(inspectionRunnable)
        cancelAutoRetry()
        captureScroll { saveSnapshotNow() }
        saveSnapshotNow()
        WebViewConfigurator.flushCookies()
        if (settings.current.value.pauseTimersInBackground) {
            webView?.onPause()
            pausedByUs = true
        }
    }

    fun onTrimMemory(level: Int) {
        if (destroyed) return
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            saveSnapshotNow()
            WebViewConfigurator.flushCookies()
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
            captureScroll { saveSnapshotNow() }
        }
    }

    fun onSaveInstanceState(outState: Bundle) {
        runCatching { webView?.saveState(outState) }
        outState.putString(KEY_URL, currentUrl)
        outState.putString(KEY_TITLE, lastTitle)
        outState.putString(KEY_SCROLL, SessionSnapshot.scrollToJsonString(lastScroll))
        sandboxLost?.let {
            outState.putLong(KEY_SANDBOX_AT, it.detectedAt)
            outState.putString(KEY_SANDBOX_EVIDENCE, it.evidence)
            outState.putString(KEY_SANDBOX_SOURCE, it.source)
        }
    }

    fun saveSnapshotNow(): Boolean {
        val url = currentUrl ?: webView?.url ?: return false
        if (!OpenHandsUrls.isRestorable(url)) return false
        val snapshot = SessionSnapshot(
            url = url,
            title = lastTitle,
            scroll = lastScroll,
            savedAt = System.currentTimeMillis(),
            sandboxLostAt = sandboxLost?.detectedAt,
            sandboxEvidence = sandboxLost?.evidence,
        )
        lastSnapshotSaveAt = snapshot.savedAt
        repository.saveAsync(snapshot)
        appState.lastSavedAt.value = snapshot.savedAt
        return true
    }

    fun saveSnapshotDebounced(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSnapshotSaveAt < 4_000L) return
        saveSnapshotNow()
    }

    fun recoverSession(): RecoveryResult {
        if (sandboxLost != null) return RecoveryResult.SandboxLost
        if (!AppGraph.network.isUsable()) return RecoveryResult.Offline
        val view = webView
        if (view == null || rendererDead || appState.page.value == PageStatus.RendererUnresponsive) {
            rendererRecoveries.clear()
            recreateAndLoad(currentUrl ?: OpenHandsUrls.BASE_URL, lastScroll)
            return RecoveryResult.RendererRecreated
        }
        if (appState.page.value is PageStatus.Failed) {
            if (reloadGuard.isManualLooping()) return RecoveryResult.Throttled
            reloadGuard.recordManualAttempt()
            view.reload()
            return RecoveryResult.Reloaded
        }
        captureScroll { saveSnapshotNow() }
        WebViewConfigurator.flushCookies()
        scheduleInspection(250L)
        return RecoveryResult.Healthy
    }

    fun reloadManually() {
        val view = webView
        if (view == null || rendererDead) {
            recreateAndLoad(currentUrl ?: OpenHandsUrls.BASE_URL, lastScroll)
            return
        }
        reloadGuard.recordManualAttempt()
        view.reload()
    }

    fun shouldConfirmManualReload(): Boolean = reloadGuard.isManualLooping()

    fun canGoBack(): Boolean = webView?.canGoBack() == true

    fun goBack(): Boolean {
        val view = webView ?: return false
        return if (view.canGoBack()) {
            view.goBack()
            true
        } else {
            false
        }
    }

    fun captureAndSaveSnapshot(onDone: (Boolean) -> Unit) {
        captureScroll {
            onDone(saveSnapshotNow())
        }
    }

    fun goToConversations() {
        clearSandbox()
        loadUrl(OpenHandsUrls.conversationListUrl())
        saveSnapshotNow()
    }

    fun resetSession() {
        clearSandbox()
        consoleBuffer.clear()
        lastTitle = null
        lastScroll = emptyList()
        pendingScroll = emptyList()
        CookieManager.getInstance().removeAllCookies(null)
        WebViewConfigurator.flushCookies()
        WebStorage.getInstance().deleteAllData()
        webView?.clearCache(true)
        webView?.clearHistory()
        @Suppress("DEPRECATION")
        webView?.clearFormData()
        loadUrl(OpenHandsUrls.BASE_URL)
    }

    fun navigateTo(rawUrl: String): Boolean {
        val safe = OpenHandsUrls.sanitize(rawUrl) ?: return false
        clearSandbox()
        loadUrl(safe)
        return true
    }

    fun dismissSandboxBanner() {
        val lost = sandboxLost ?: return
        appState.sandbox.value = SandboxStatus.Dismissed(lost.url, lost.detectedAt)
        mainHandler.removeCallbacks(inspectionRunnable)
    }

    fun recheckSandbox() {
        sandboxLost = null
        suspicionCount = 0
        appState.sandbox.value = SandboxStatus.Unknown
        scheduleInspection(250L)
    }

    fun onConnectivityChanged(status: NetworkStatus) {
        if (destroyed || !status.isUsable) return
        val page = appState.page.value
        if (page is PageStatus.Failed &&
            page.error.retryable &&
            settings.current.value.autoRetryNetworkErrors &&
            sandboxLost == null &&
            resumed
        ) {
            scheduleAutoRetry()
        }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        mainHandler.removeCallbacksAndMessages(null)
        cancelAutoRetry()
        saveSnapshotNow()
        WebViewConfigurator.flushCookies()
        destroyWebView()
    }

    private fun createWebView(): WebView {
        destroyWebView()
        val view = WebView(activity).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        WebViewConfigurator.configure(view, activity)
        view.webViewClient = OpenHandsWebViewClient(clientCallbacks) { AppGraph.network.isUsable() }
        view.webChromeClient = OpenHandsChromeClient(chromeCallbacks)
        view.setDownloadListener(
            DownloadListener { url, userAgent, contentDisposition, mimeType, contentLength ->
                if (url.isNullOrBlank() || !OpenHandsUrls.isHttps(url)) {
                    listener.onMessage(activity.getString(R.string.main_download_failed))
                } else {
                    listener.onDownloadRequested(
                        DownloadRequest(url, userAgent, contentDisposition, mimeType, contentLength),
                    )
                }
            },
        )
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_VIEW_RENDERER_CLIENT_BASIC_USAGE)) {
            WebViewCompat.setWebViewRenderProcessClient(
                view,
                ContextCompat.getMainExecutor(activity),
                object : WebViewRenderProcessClient() {
                    override fun onRenderProcessUnresponsive(
                        webView: WebView,
                        renderProcess: androidx.webkit.WebViewRenderProcess?,
                    ) {
                        handleRendererUnresponsive()
                    }

                    override fun onRenderProcessResponsive(
                        webView: WebView,
                        renderProcess: androidx.webkit.WebViewRenderProcess?,
                    ) {
                        handleRendererResponsive()
                    }
                },
            )
        }
        view.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        container.removeAllViews()
        container.addView(view, 0)
        webView = view
        rendererDead = false
        return view
    }

    private fun destroyWebView() {
        val view = webView ?: return
        webView = null
        container.removeView(view)
        view.webViewClient = WebViewClient()
        view.webChromeClient = WebChromeClient()
        view.setDownloadListener(null)
        runCatching { view.stopLoading() }
        runCatching { view.destroy() }
    }

    private fun loadUrl(rawUrl: String) {
        val safe = OpenHandsUrls.sanitize(rawUrl) ?: OpenHandsUrls.BASE_URL
        currentUrl = safe
        appState.currentUrl.value = safe
        webView?.loadUrl(safe)
    }

    private fun handleNavigation(uri: Uri, hasGesture: Boolean): Boolean {
        val raw = uri.toString()
        return when (uri.scheme?.lowercase()) {
            "https" -> {
                val currentSettings = settings.current.value
                val forcePreviewTab = OpenHandsUrls.isRuntimePreviewHost(uri.host)
                if ((hasGesture || forcePreviewTab) && OpenHandsUrls.shouldOpenExternally(
                        raw,
                        forcePreviewTab ||
                            currentSettings.openExternalLinksExternally ||
                            currentSettings.useChromeCustomTabs,
                    )
                ) {
                    listener.onExternalUrl(uri)
                    true
                } else {
                    false
                }
            }
            "http" -> {
                val upgraded = OpenHandsUrls.upgradeOpenHandsToHttps(raw)
                if (upgraded != null) {
                    loadUrl(upgraded)
                } else {
                    listener.onMessage(activity.getString(R.string.main_http_blocked))
                }
                true
            }
            "about" -> false
            "javascript", "file", "content", "data", "blob" -> true
            else -> {
                listener.onExternalUrl(uri)
                true
            }
        }
    }

    fun enableTextSelection() {
        webView?.let { TextSelectionSupport.enable(it) }
    }

    fun openNewWindow(uri: Uri) {
        val raw = uri.toString()
        val keepInMain = OpenHandsUrls.isHttps(raw) &&
            !OpenHandsUrls.shouldOpenExternally(raw, openExternalLinks = true)
        if (keepInMain) {
            loadUrl(raw)
        } else {
            listener.onExternalUrl(uri)
        }
    }

    private fun handlePageStarted(url: String) {
        if (destroyed || url.startsWith("about:")) return
        currentUrl = url
        appState.currentUrl.value = url
        appState.page.value = PageStatus.Loading(url)
        hadMainFrameError = false
        pageReady = false
        inspecting = false
        trackerInstalledUrl = null
        consoleBuffer.clear()
        suspicionCount = 0
        mainHandler.removeCallbacks(inspectionRunnable)
        cancelAutoRetry()
        if (sandboxLost != null && !sameConversation(url, sandboxLost?.url)) clearSandbox()
    }

    private fun handlePageFinished(url: String) {
        if (destroyed || url.startsWith("about:")) return
        webView?.let { TextSelectionSupport.enable(it) }
        currentUrl = url
        if (hadMainFrameError) {
            pageReady = false
            return
        }
        pageReady = true
        lastTitle = webView?.title ?: lastTitle
        appState.currentTitle.value = lastTitle
        appState.page.value = PageStatus.Ready(url)
        reloadGuard.reset()
        cancelAutoRetry()
        WebViewConfigurator.flushCookies()
        installScrollTracker()
        scheduleInspection(1_200L)
        scheduleInspection(4_000L)
        restoreScrollIfNeeded()
        saveSnapshotDebounced(force = true)
    }

    private fun handleVisitedHistory(url: String, isReload: Boolean) {
        if (destroyed || url.startsWith("about:")) return
        if (url != currentUrl) {
            currentUrl = url
            appState.currentUrl.value = url
            consoleBuffer.clear()
            if (sandboxLost != null && !sameConversation(url, sandboxLost?.url)) clearSandbox()
        }
        lastTitle = webView?.title ?: lastTitle
        appState.currentTitle.value = lastTitle
        if (!isReload) scheduleInspection(900L)
        saveSnapshotDebounced()
    }

    private fun handleMainFrameError(url: String?, error: SessionError) {
        if (destroyed) return
        hadMainFrameError = true
        pageReady = false
        mainHandler.removeCallbacks(inspectionRunnable)
        if (url != null) {
            currentUrl = url
            appState.currentUrl.value = url
        }
        appState.page.value = PageStatus.Failed(currentUrl, error)
        saveSnapshotNow()
        if (error.retryable) scheduleAutoRetry()
    }

    private fun handleHttpError(url: String?, status: Int) {
        if (destroyed) return
        if (status == 401 || status == 403) {
            // Let the SPA render its own login/authorization flow.
            return
        }
        hadMainFrameError = true
        pageReady = false
        mainHandler.removeCallbacks(inspectionRunnable)
        val error = SessionError.Http(status)
        appState.page.value = PageStatus.Failed(url ?: currentUrl, error)
        saveSnapshotNow()
        if (error.retryable) scheduleAutoRetry()
    }

    private fun handleSslError(url: String?) {
        hadMainFrameError = true
        pageReady = false
        mainHandler.removeCallbacks(inspectionRunnable)
        appState.page.value = PageStatus.Failed(url ?: currentUrl, SessionError.Ssl)
        saveSnapshotNow()
    }

    private fun handleSafeBrowsingBlocked(url: String?) {
        hadMainFrameError = true
        pageReady = false
        mainHandler.removeCallbacks(inspectionRunnable)
        appState.page.value = PageStatus.Failed(url ?: currentUrl, SessionError.BlockedBySafeBrowsing)
        saveSnapshotNow()
    }

    private fun handleRendererGone() {
        if (destroyed) return
        rendererDead = true
        pageReady = false
        mainHandler.removeCallbacks(inspectionRunnable)
        appState.page.value = PageStatus.RendererLost
        saveSnapshotNow()
        listener.onRendererLost()
        mainHandler.postDelayed({ recreateAfterRendererLoss() }, 400L)
    }

    private fun recreateAfterRendererLoss() {
        if (destroyed || !rendererDead) return
        val now = System.currentTimeMillis()
        while (rendererRecoveries.isNotEmpty() && rendererRecoveries.first() < now - 120_000L) {
            rendererRecoveries.removeFirst()
        }
        if (rendererRecoveries.size >= 3) {
            appState.page.value = PageStatus.Failed(currentUrl, SessionError.Renderer)
            return
        }
        rendererRecoveries.addLast(now)
        recreateAndLoad(currentUrl ?: OpenHandsUrls.BASE_URL, lastScroll)
    }

    private fun recreateAndLoad(url: String, scroll: List<ScrollPosition>) {
        if (destroyed) return
        val safe = OpenHandsUrls.sanitize(url) ?: OpenHandsUrls.BASE_URL
        pendingScroll = scroll
        createWebView()
        loadUrl(safe)
    }

    private fun handleRendererUnresponsive() {
        if (destroyed) return
        appState.page.value = PageStatus.RendererUnresponsive
        listener.onMessage(activity.getString(R.string.banner_unresponsive_title))
    }

    private fun handleRendererResponsive() {
        if (destroyed) return
        if (appState.page.value == PageStatus.RendererUnresponsive) {
            appState.page.value = if (currentUrl != null) {
                PageStatus.Ready(currentUrl!!)
            } else {
                PageStatus.Idle
            }
        }
    }

    private fun inspectNow() {
        if (destroyed || !resumed || !pageReady || inspecting) return
        if (!settings.current.value.sandboxDetection || sandboxLost != null) return
        val view = webView ?: return
        inspecting = true
        view.evaluateJavascript(PageScripts.INSPECT) { raw ->
            inspecting = false
            if (destroyed) return@evaluateJavascript
            val probe = parseProbe(raw) ?: run {
                scheduleNextInspection()
                return@evaluateJavascript
            }
            if (OpenHandsUrls.isHttps(probe.url) && probe.url != currentUrl) {
                currentUrl = probe.url
                appState.currentUrl.value = probe.url
            }
            val signal = SandboxDetector.detect(probe.copy(consoleLines = consoleBuffer.toList()))
            if (signal != null) {
                handleSandboxSignal(signal)
            } else {
                suspicionCount = 0
                if (appState.sandbox.value == SandboxStatus.Unknown && currentUrl != null) {
                    appState.sandbox.value = SandboxStatus.Healthy
                }
            }
            if (sandboxLost == null) {
                if (suspicionCount == 1) scheduleInspection(2_500L) else scheduleNextInspection()
            }
        }
    }

    private fun scheduleNextInspection() {
        if (destroyed || !resumed || !pageReady || sandboxLost != null) return
        if (!settings.current.value.sandboxDetection) return
        val interval = settings.current.value.inspectionIntervalSeconds.coerceIn(3, 30) * 1_000L
        scheduleInspection(interval)
    }

    private fun scheduleInspection(delayMs: Long) {
        if (destroyed || !resumed || !pageReady) return
        if (!settings.current.value.sandboxDetection) return
        mainHandler.removeCallbacks(inspectionRunnable)
        mainHandler.postDelayed(inspectionRunnable, delayMs)
    }

    private fun handleSandboxSignal(signal: SandboxSignal) {
        if (sandboxLost != null) return
        when (signal.confidence) {
            SignalConfidence.HIGH -> loseSandbox(signal)
            SignalConfidence.MEDIUM -> {
                val now = System.currentTimeMillis()
                if (now - suspicionAt > 45_000L) {
                    suspicionCount = 0
                    suspicionAt = now
                }
                suspicionCount++
                if (suspicionCount >= 2) loseSandbox(signal)
            }
            SignalConfidence.LOW -> Unit
        }
    }

    private fun loseSandbox(signal: SandboxSignal) {
        val url = currentUrl ?: return
        val status = SandboxStatus.Lost(
            url = url,
            evidence = signal.evidence,
            detectedAt = System.currentTimeMillis(),
            source = signal.source,
        )
        sandboxLost = status
        appState.sandbox.value = status
        if (appState.page.value is PageStatus.Failed) {
            appState.page.value = PageStatus.Ready(url)
        }
        cancelAutoRetry()
        saveSnapshotNow()
        listener.onSandboxLost(status)
    }

    private fun clearSandbox() {
        sandboxLost = null
        suspicionCount = 0
        appState.sandbox.value = SandboxStatus.Unknown
    }

    private fun onConsoleMessage(message: String) {
        consoleBuffer.addLast(message)
        while (consoleBuffer.size > 30) consoleBuffer.removeFirst()
        if (sandboxLost != null || !pageReady) return
        val evidence = SandboxDetector.matchConsole(message) ?: return
        loseSandbox(SandboxSignal(SignalConfidence.HIGH, "console", evidence))
    }

    private fun installScrollTracker() {
        val url = currentUrl ?: return
        if (trackerInstalledUrl == url) return
        trackerInstalledUrl = url
        webView?.evaluateJavascript(PageScripts.INSTALL_SCROLL_TRACKER, null)
    }

    private fun captureScroll(callback: (List<ScrollPosition>) -> Unit) {
        val view = webView
        if (view == null || destroyed) {
            callback(lastScroll)
            return
        }
        view.evaluateJavascript(PageScripts.CAPTURE_SCROLL) { raw ->
            if (raw != null && raw != "null") {
                lastScroll = parseScrollResult(raw)
            }
            callback(lastScroll)
        }
    }

    private fun parseScrollResult(raw: String?): List<ScrollPosition> {
        val unwrapped = unwrapJsString(raw) ?: return emptyList()
        return SessionSnapshot.parseScroll(unwrapped)
    }

    private fun restoreScrollIfNeeded() {
        if (pendingScroll.isEmpty()) return
        val scroll = pendingScroll
        val json = SessionSnapshot.scrollToJsonString(scroll)
        fun attempt(number: Int) {
            if (destroyed || !pageReady) return
            webView?.evaluateJavascript(PageScripts.restoreScroll(json)) { raw ->
                val applied = raw?.trim()?.toIntOrNull() ?: 0
                if (applied <= 0 && number < 3) {
                    mainHandler.postDelayed({ attempt(number + 1) }, 1_500L * (number + 1))
                }
            }
        }
        pendingScroll = emptyList()
        attempt(0)
    }

    private fun scheduleAutoRetry() {
        if (pendingAutoRetry != null) return
        if (!reloadGuard.canAutoRetry()) return
        reloadGuard.recordAutoAttempt()
        val delay = reloadGuard.nextAutoDelayMs()
        val runnable = Runnable {
            pendingAutoRetry = null
            if (destroyed || !resumed || sandboxLost != null) return@Runnable
            if (!AppGraph.network.isUsable()) return@Runnable
            val page = appState.page.value
            if (page !is PageStatus.Failed || !page.error.retryable) return@Runnable
            webView?.reload() ?: recreateAndLoad(currentUrl ?: OpenHandsUrls.BASE_URL, lastScroll)
        }
        pendingAutoRetry = runnable
        mainHandler.postDelayed(runnable, delay)
    }

    private fun cancelAutoRetry() {
        pendingAutoRetry?.let { mainHandler.removeCallbacks(it) }
        pendingAutoRetry = null
    }

    private fun parseProbe(raw: String?): PageProbe? {
        val jsonText = unwrapJsString(raw) ?: return null
        return try {
            val json = JSONObject(jsonText)
            if (json.has("error")) return null
            val candidatesJson = json.optJSONArray("candidates") ?: JSONArray()
            val candidates = ArrayList<TextCandidate>(candidatesJson.length())
            for (index in 0 until candidatesJson.length()) {
                val item = candidatesJson.optJSONObject(index) ?: continue
                val text = item.optString("text")
                if (text.isBlank()) continue
                candidates += TextCandidate(item.optString("source", "unknown"), text)
            }
            PageProbe(
                url = json.optString("url", currentUrl.orEmpty()),
                title = json.optString("title"),
                bodyLength = json.optInt("bodyLength", 0),
                candidates = candidates,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun unwrapJsString(raw: String?): String? {
        if (raw.isNullOrBlank() || raw == "null") return null
        val trimmed = raw.trim()
        if (!trimmed.startsWith("\"")) return trimmed
        return try {
            JSONTokener(trimmed).nextValue() as? String
        } catch (_: Exception) {
            null
        }
    }

    private fun sameConversation(first: String?, second: String?): Boolean {
        val a = OpenHandsUrls.parse(first) ?: return false
        val b = OpenHandsUrls.parse(second) ?: return false
        return a.host.equals(b.host, ignoreCase = true) && a.path == b.path
    }

    private fun restoreSandboxFromBundle(bundle: Bundle) {
        val detectedAt = bundle.getLong(KEY_SANDBOX_AT, 0L)
        val evidence = bundle.getString(KEY_SANDBOX_EVIDENCE)
        if (detectedAt > 0L) {
            sandboxLost = SandboxStatus.Lost(
                url = currentUrl.orEmpty(),
                evidence = evidence.orEmpty(),
                detectedAt = detectedAt,
                source = bundle.getString(KEY_SANDBOX_SOURCE) ?: "saved",
            )
            appState.sandbox.value = sandboxLost!!
        }
    }

    private val clientCallbacks = object : OpenHandsWebViewClient.Callbacks {
        override fun onPageStarted(url: String) = handlePageStarted(url)
        override fun onPageFinished(url: String) = handlePageFinished(url)
        override fun onVisitedHistory(url: String, isReload: Boolean) = handleVisitedHistory(url, isReload)
        override fun onMainFrameError(url: String?, error: SessionError) = handleMainFrameError(url, error)
        override fun onSslError(url: String?) = handleSslError(url)
        override fun onHttpError(url: String?, status: Int) = handleHttpError(url, status)
        override fun onRendererGone() = handleRendererGone()
        override fun onRendererUnresponsive() = handleRendererUnresponsive()
        override fun onRendererResponsive() = handleRendererResponsive()
        override fun handleNavigation(uri: Uri, hasGesture: Boolean): Boolean =
            this@WebSession.handleNavigation(uri, hasGesture)
        override fun onSafeBrowsingBlocked(url: String?) = handleSafeBrowsingBlocked(url)
    }

    private val chromeCallbacks = object : OpenHandsChromeClient.Callbacks {
        override fun onProgressChanged(progress: Int) {
            val url = currentUrl ?: return
            if (progress < 100) {
                appState.page.value = PageStatus.Loading(url, progress)
            }
        }

        override fun onConsoleMessage(message: String) {
            this@WebSession.onConsoleMessage(message)
        }

        override fun onReceivedTitle(title: String?) {
            if (!title.isNullOrBlank()) {
                lastTitle = title
                appState.currentTitle.value = title
                saveSnapshotDebounced()
            }
        }

        override fun onShowFileChooser(
            params: WebChromeClient.FileChooserParams,
            callback: android.webkit.ValueCallback<Array<Uri>>,
        ): Boolean {
            listener.onFileChooserRequested(params, callback)
            return true
        }

        override fun onCreateWindow(resultMsg: Message): Boolean {
            val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
            val probe = WebView(activity)
            WebViewConfigurator.configure(probe, activity)
            var handled = false

            fun route(uri: Uri) {
                if (handled) return
                handled = true
                probe.stopLoading()
                mainHandler.post { runCatching { probe.destroy() } }
                openNewWindow(uri)
            }

            probe.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest,
                ): Boolean {
                    route(request.url)
                    return true
                }

                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    if (!url.isNullOrBlank() && url != "about:blank") route(Uri.parse(url))
                }
            }
            transport.webView = probe
            resultMsg.sendToTarget()
            mainHandler.postDelayed({ if (!handled) runCatching { probe.destroy() } }, 5_000L)
            return true
        }
    }

    private companion object {
        const val KEY_URL = "dev.openhands.cloud.state.URL"
        const val KEY_TITLE = "dev.openhands.cloud.state.TITLE"
        const val KEY_SCROLL = "dev.openhands.cloud.state.SCROLL"
        const val KEY_SANDBOX_AT = "dev.openhands.cloud.state.SANDBOX_AT"
        const val KEY_SANDBOX_EVIDENCE = "dev.openhands.cloud.state.SANDBOX_EVIDENCE"
        const val KEY_SANDBOX_SOURCE = "dev.openhands.cloud.state.SANDBOX_SOURCE"
    }
}
