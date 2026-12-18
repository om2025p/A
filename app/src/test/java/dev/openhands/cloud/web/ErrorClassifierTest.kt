package dev.openhands.cloud.web

import dev.openhands.cloud.data.SessionError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorClassifierTest {
    @Test
    fun offlineOverridesErrorCode() {
        assertEquals(
            SessionError.Offline,
            ErrorClassifier.classifyWebResourceError(-2, "host lookup", online = false),
        )
    }

    @Test
    fun errorCodesMapToSpecificClasses() {
        assertEquals(
            SessionError.Dns,
            ErrorClassifier.classifyWebResourceError(-2, "host lookup", online = true),
        )
        assertEquals(
            SessionError.Timeout,
            ErrorClassifier.classifyWebResourceError(-8, "timeout", online = true),
        )
        assertEquals(
            SessionError.Ssl,
            ErrorClassifier.classifyWebResourceError(-11, "ssl", online = true),
        )
        val tooMany = ErrorClassifier.classifyWebResourceError(-15, "429", online = true)
        assertTrue(tooMany is SessionError.Http)
        assertTrue(tooMany.retryable)
    }

    @Test
    fun httpStatusRetryability() {
        assertTrue(SessionError.Http(500).retryable)
        assertTrue(SessionError.Http(429).retryable)
        assertTrue(SessionError.Http(408).retryable)
        assertFalse(SessionError.Http(404).retryable)
        assertFalse(SessionError.Http(403).retryable)
    }

    @Test
    fun sslErrorsAreNotRetryable() {
        assertFalse(SessionError.Ssl.retryable)
    }
}
