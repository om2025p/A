package dev.openhands.cloud.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenHandsUrlsTest {
    @Test
    fun sanitizeAllowsOnlyHttpsOpenHandsHosts() {
        assertEquals(
            "https://app.all-hands.dev/conversations/abc",
            OpenHandsUrls.sanitize("https://app.all-hands.dev/conversations/abc"),
        )
        assertNull(OpenHandsUrls.sanitize("http://app.all-hands.dev/"))
        assertNull(OpenHandsUrls.sanitize("https://evil.example/"))
        assertNull(OpenHandsUrls.sanitize("https://app.all-hands.dev@evil.example/"))
        assertNull(OpenHandsUrls.sanitize("javascript:alert(1)"))
    }

    @Test
    fun restorableUrlsAreConversationOrRootOnly() {
        assertTrue(OpenHandsUrls.isRestorable("https://app.all-hands.dev/"))
        assertTrue(
            OpenHandsUrls.isRestorable(
                "https://app.all-hands.dev/conversations/2b4f5c1a-1f2e-4c3d-9e8f-1234567890ab",
            ),
        )
        assertFalse(OpenHandsUrls.isRestorable("https://app.all-hands.dev/login"))
        assertFalse(OpenHandsUrls.isRestorable("https://app.all-hands.dev/oauth/device/verify"))
        assertFalse(
            OpenHandsUrls.isRestorable("https://app.all-hands.dev/shared/conversations/abc"),
        )
        assertFalse(OpenHandsUrls.isRestorable("https://example.com/conversations/abc"))
    }

    @Test
    fun httpOpenHandsIsUpgradedToHttps() {
        assertEquals(
            "https://app.all-hands.dev/conversations/abc",
            OpenHandsUrls.upgradeOpenHandsToHttps("http://app.all-hands.dev/conversations/abc"),
        )
        assertNull(OpenHandsUrls.upgradeOpenHandsToHttps("http://example.com/"))
    }

    @Test
    fun externalLinkPolicyKeepsAuthHostsInsideWebView() {
        assertFalse(OpenHandsUrls.shouldOpenExternally("https://app.all-hands.dev/x", true))
        assertFalse(OpenHandsUrls.shouldOpenExternally("https://github.com/login", true))
        assertTrue(OpenHandsUrls.shouldOpenExternally("https://github.com/openhands/example", true))
        assertTrue(OpenHandsUrls.shouldOpenExternally("https://docs.all-hands.dev/usage", true))
        assertTrue(
            OpenHandsUrls.shouldOpenExternally(
                "https://work-1-xxpklfazwttmyhsp.prod-runtime.all-hands.dev/view/characters.html",
                true,
            ),
        )
        assertTrue(OpenHandsUrls.shouldOpenExternally("https://example.com/docs", true))
        assertFalse(OpenHandsUrls.shouldOpenExternally("https://example.com/docs", false))
    }

    @Test
    fun transientPathsAreNotRestorable() {
        assertTrue(OpenHandsUrls.isTransient("https://app.all-hands.dev/login?next=/"))
        assertTrue(OpenHandsUrls.isTransient("https://app.all-hands.dev/oauth/device/verify"))
        assertFalse(OpenHandsUrls.isTransient("https://app.all-hands.dev/conversations/abc"))
    }

    @Test
    fun conversationDetectionRejectsReservedIds() {
        assertFalse(OpenHandsUrls.isConversationUrl("https://app.all-hands.dev/conversations/export"))
        assertTrue(OpenHandsUrls.isConversationUrl("https://app.all-hands.dev/conversations/abc-123"))
    }
}
