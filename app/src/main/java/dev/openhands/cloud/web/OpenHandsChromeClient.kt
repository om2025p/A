package dev.openhands.cloud.web

import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.webkit.ConsoleMessage
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView

class OpenHandsChromeClient(
    private val callbacks: Callbacks,
) : WebChromeClient() {

    interface Callbacks {
        fun onProgressChanged(progress: Int)
        fun onConsoleMessage(message: String)
        fun onReceivedTitle(title: String?)
        fun onShowFileChooser(
            params: FileChooserParams,
            callback: ValueCallback<Array<Uri>>,
        ): Boolean
        fun onCreateWindow(resultMsg: Message): Boolean
    }

    override fun onProgressChanged(view: WebView, newProgress: Int) {
        callbacks.onProgressChanged(newProgress)
    }

    override fun onReceivedTitle(view: WebView, title: String?) {
        callbacks.onReceivedTitle(title)
    }

    override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
        val message = consoleMessage.message()
        if (!message.isNullOrBlank()) callbacks.onConsoleMessage(message)
        return true
    }

    override fun onShowFileChooser(
        webView: WebView,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: FileChooserParams,
    ): Boolean = callbacks.onShowFileChooser(fileChooserParams, filePathCallback)

    override fun onPermissionRequest(request: PermissionRequest) {
        // Camera and microphone are not part of the core client. Deny instead
        // of silently granting access to the remote page.
        request.deny()
    }

    override fun onGeolocationPermissionsShowPrompt(
        origin: String,
        callback: GeolocationPermissions.Callback,
    ) {
        callback.invoke(origin, false, false)
    }

    override fun onCreateWindow(
        view: WebView,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message,
    ): Boolean = callbacks.onCreateWindow(resultMsg)
}
