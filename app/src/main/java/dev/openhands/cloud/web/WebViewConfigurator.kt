package dev.openhands.cloud.web

import android.content.Context
import android.os.Build
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.core.content.ContextCompat
import dev.openhands.cloud.BuildConfig
import dev.openhands.cloud.R

object WebViewConfigurator {
    fun configure(webView: WebView, context: Context) {
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)

        webView.setBackgroundColor(ContextCompat.getColor(context, R.color.background))
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        webView.isHorizontalScrollBarEnabled = false
        webView.isVerticalScrollBarEnabled = true
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            loadsImagesAutomatically = true
            blockNetworkImage = false
            // Games and rich WebGL apps need audio to start without an extra tap.
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            // Respect the server's cache headers. Forcing NO_CACHE would throw
            // away the SPA shell on every cold start; clearing is logout-only.
            cacheMode = WebSettings.LOAD_DEFAULT
            setGeolocationEnabled(false)
            @Suppress("DEPRECATION")
            saveFormData = false
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = false
            textZoom = 100
            // Keep offscreen content rasterized for smoother heavy canvas/WebGL apps.
            setOffscreenPreRaster(true)
            setSafeBrowsingEnabled(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setAlgorithmicDarkeningAllowed(false)
            }
            setNeedInitialFocus(false)
        }

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }
    }

    fun flushCookies() {
        runCatching { CookieManager.getInstance().flush() }
    }
}
