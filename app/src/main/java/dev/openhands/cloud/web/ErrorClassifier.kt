package dev.openhands.cloud.web

import dev.openhands.cloud.data.SessionError

object ErrorClassifier {
    // Values mirror android.webkit.WebViewClient so the classifier stays unit-testable.
    const val ERROR_UNKNOWN = -1
    const val ERROR_HOST_LOOKUP = -2
    const val ERROR_CONNECT = -6
    const val ERROR_TIMEOUT = -8
    const val ERROR_IO = -7
    const val ERROR_REDIRECT_LOOP = -9
    const val ERROR_UNSUPPORTED_SCHEME = -10
    const val ERROR_FAILED_SSL_HANDSHAKE = -11
    const val ERROR_BAD_URL = -12
    const val ERROR_FILE_NOT_FOUND = -13
    const val ERROR_FILE_ACCESS_DENIED = -14
    const val ERROR_TOO_MANY_REQUESTS = -15
    const val ERROR_UNSAFE_RESOURCE = -16

    fun classifyWebResourceError(
        code: Int,
        description: String,
        online: Boolean,
    ): SessionError {
        if (!online) return SessionError.Offline
        return when (code) {
            ERROR_HOST_LOOKUP -> SessionError.Dns
            ERROR_TIMEOUT -> SessionError.Timeout
            ERROR_CONNECT, ERROR_IO, ERROR_REDIRECT_LOOP -> SessionError.Network(code, description)
            ERROR_FAILED_SSL_HANDSHAKE -> SessionError.Ssl
            ERROR_TOO_MANY_REQUESTS -> SessionError.Http(429)
            ERROR_UNSUPPORTED_SCHEME, ERROR_BAD_URL, ERROR_FILE_NOT_FOUND,
            ERROR_FILE_ACCESS_DENIED, ERROR_UNSAFE_RESOURCE,
            -> SessionError.Unknown(code, description)
            else -> SessionError.Unknown(code, description)
        }
    }

    fun classifyHttpStatus(status: Int): SessionError =
        if (status >= 400) SessionError.Http(status) else SessionError.Unknown(status, "HTTP $status")

    fun shouldShowForMainFrame(isForMainFrame: Boolean): Boolean = isForMainFrame
}
