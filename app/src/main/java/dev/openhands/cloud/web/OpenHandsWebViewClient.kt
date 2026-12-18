package dev.openhands.cloud.web

import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.webkit.ClientCertRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import dev.openhands.cloud.data.SessionError

class OpenHandsWebViewClient(
    private val callbacks: Callbacks,
    private val isOnline: () -> Boolean,
) : WebViewClient() {

    interface Callbacks {
        fun onPageStarted(url: String)
        fun onPageFinished(url: String)
        fun onVisitedHistory(url: String, isReload: Boolean)
        fun onMainFrameError(url: String?, error: SessionError)
        fun onSslError(url: String?)
        fun onHttpError(url: String?, status: Int)
        fun onRendererGone()
        fun onRendererUnresponsive()
        fun onRendererResponsive()
        fun handleNavigation(uri: Uri, hasGesture: Boolean): Boolean
        fun onSafeBrowsingBlocked(url: String?)
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
        callbacks.handleNavigation(request.url, request.hasGesture())

    override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
        super.onPageStarted(view, url, favicon)
        callbacks.onPageStarted(url)
    }

    override fun onPageFinished(view: WebView, url: String) {
        super.onPageFinished(view, url)
        callbacks.onPageFinished(url)
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
        super.doUpdateVisitedHistory(view, url, isReload)
        callbacks.onVisitedHistory(url, isReload)
    }

    override fun onReceivedError(
        view: WebView,
        request: WebResourceRequest,
        error: WebResourceError,
    ) {
        super.onReceivedError(view, request, error)
        if (!request.isForMainFrame) return
        callbacks.onMainFrameError(
            request.url?.toString(),
            ErrorClassifier.classifyWebResourceError(
                error.errorCode,
                error.description?.toString().orEmpty(),
                isOnline(),
            ),
        )
    }

    override fun onReceivedHttpError(
        view: WebView,
        request: WebResourceRequest,
        errorResponse: WebResourceResponse,
    ) {
        super.onReceivedHttpError(view, request, errorResponse)
        if (!request.isForMainFrame) return
        val status = errorResponse.statusCode
        if (status >= 400) callbacks.onHttpError(request.url?.toString(), status)
    }

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        // Never proceed. A certificate error is a hard stop, not a retryable
        // network problem.
        handler.cancel()
        callbacks.onSslError(error.url)
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        callbacks.onRendererGone()
        return true
    }

    @RequiresApi(Build.VERSION_CODES.O_MR1)
    override fun onSafeBrowsingHit(
        view: WebView,
        request: WebResourceRequest,
        threatType: Int,
        callback: SafeBrowsingResponse,
    ) {
        callback.backToSafety(true)
        callbacks.onSafeBrowsingBlocked(request.url?.toString())
    }

    override fun onFormResubmission(view: WebView, dontResend: android.os.Message, resend: android.os.Message) {
        // Reloading must never silently re-submit a chat message or a form.
        dontResend.sendToTarget()
    }

    override fun onReceivedClientCertRequest(view: WebView, request: ClientCertRequest) {
        request.cancel()
    }
}
