package dev.openhands.cloud.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.google.android.material.appbar.MaterialToolbar
import dev.openhands.cloud.AppGraph
import dev.openhands.cloud.R
import dev.openhands.cloud.web.ExternalLinkHandler
import dev.openhands.cloud.web.OpenHandsUrls
import dev.openhands.cloud.web.TextSelectionSupport
import dev.openhands.cloud.web.WebViewConfigurator

/**
 * In-app fallback for links that cannot be handed to Chrome Custom Tabs.
 * It uses the same WebView data directory, so cookies and login state are
 * shared with the main conversation WebView.
 */
class TemporaryWebActivity : AppCompatActivity() {
    private lateinit var toolbar: MaterialToolbar
    private lateinit var progressBar: ProgressBar
    private lateinit var webView: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_temporary_web)
        val root = findViewById<View>(R.id.root)
        toolbar = findViewById(R.id.toolbar)
        progressBar = findViewById(R.id.progressBar)
        val host = findViewById<FrameLayout>(R.id.webHost)
        applyInsets(root)

        val url = intent.getStringExtra(EXTRA_URL)?.takeIf(OpenHandsUrls::isHttps)
        if (url == null) {
            finish()
            return
        }
        if (AppGraph.settings.current.value.blockScreenshots) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }

        toolbar.setNavigationOnClickListener { handleBack() }
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = handleBack()
            },
        )

        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        }
        WebViewConfigurator.configure(webView, this)
        host.addView(webView)
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val target = request.url
                if (target.scheme.equals("https", ignoreCase = true) ||
                    target.scheme.equals("http", ignoreCase = true)
                ) {
                    return false
                }
                ExternalLinkHandler.open(this@TemporaryWebActivity, target, false)
                return true
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                progressBar.isVisible = true
            }

            override fun onPageFinished(view: WebView, url: String) {
                progressBar.isVisible = false
                TextSelectionSupport.enable(view)
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                handler.cancel()
                Toast.makeText(
                    this@TemporaryWebActivity,
                    R.string.temporary_tab_ssl_error,
                    Toast.LENGTH_LONG,
                ).show()
                finish()
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                finish()
                return true
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progressBar.progress = newProgress
                progressBar.isVisible = newProgress < 100
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                if (!title.isNullOrBlank()) toolbar.title = title
            }

            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message,
            ): Boolean {
                val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                val probe = WebView(this@TemporaryWebActivity)
                WebViewConfigurator.configure(probe, this@TemporaryWebActivity)
                var handled = false

                fun route(uri: Uri) {
                    if (handled) return
                    handled = true
                    probe.stopLoading()
                    webView.post { runCatching { probe.destroy() } }
                    if (uri.scheme.equals("https", ignoreCase = true) ||
                        uri.scheme.equals("http", ignoreCase = true)
                    ) {
                        webView.loadUrl(uri.toString())
                    } else {
                        ExternalLinkHandler.open(this@TemporaryWebActivity, uri, false)
                    }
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
                return true
            }
        }
        webView.loadUrl(url)
    }

    private fun handleBack() {
        if (this::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            finish()
        }
    }

    private fun applyInsets(root: View) {
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    override fun onResume() {
        super.onResume()
        if (this::webView.isInitialized) webView.onResume()
    }

    override fun onPause() {
        if (this::webView.isInitialized) webView.onPause()
        WebViewConfigurator.flushCookies()
        super.onPause()
    }

    override fun onDestroy() {
        if (this::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_URL = "dev.openhands.cloud.temp.URL"

        fun start(context: Context, uri: Uri): Boolean {
            if (!OpenHandsUrls.isHttps(uri.toString())) return false
            val intent = Intent(context, TemporaryWebActivity::class.java)
                .putExtra(EXTRA_URL, uri.toString())
            if (context !is android.app.Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return true
        }
    }
}
