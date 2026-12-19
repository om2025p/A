package dev.openhands.cloud.web

import java.net.URI
import java.util.Locale

/**
 * All URL decisions are made here. The app never loads cleartext content and
 * only persists URLs that belong to the OpenHands Cloud conversation UI.
 */
object OpenHandsUrls {
    const val APP_HOST = "app.all-hands.dev"
    const val BASE_URL = "https://app.all-hands.dev/"
    const val LOGIN_PATH = "/login"

    private val conversationIdPattern = Regex("^/conversations/([A-Za-z0-9._-]{2,200})/?$")
    private val reservedConversationPaths = setOf(
        "export",
        "my-usage",
        "stats",
        "usage-stats",
        "user-usage",
    )
    private val transientPaths = listOf(
        "/login",
        "/oauth/",
        "/accept-tos",
        "/information-request",
        "/launch",
        "/switch",
    )
    private val authHosts = setOf(
        "github.com",
        "gist.github.com",
        "accounts.google.com",
        "appleid.apple.com",
        "gitlab.com",
        "bitbucket.org",
        "login.microsoftonline.com",
        "keycloak.org",
    )

    fun parse(raw: String?): URI? {
        if (raw.isNullOrBlank() || raw.length > 8_192) return null
        return try {
            URI(raw)
        } catch (_: Exception) {
            null
        }
    }

    fun isOpenHandsHost(host: String?): Boolean {
        val normalized = host?.lowercase(Locale.ROOT) ?: return false
        return normalized == "all-hands.dev" || normalized.endsWith(".all-hands.dev")
    }

    fun isRuntimePreviewHost(host: String?): Boolean {
        val normalized = host?.lowercase(Locale.ROOT) ?: return false
        return normalized == "prod-runtime.all-hands.dev" ||
            normalized.endsWith(".prod-runtime.all-hands.dev") ||
            normalized == "runtime.all-hands.dev" ||
            normalized.endsWith(".runtime.all-hands.dev")
    }

    fun isAuthHost(host: String?): Boolean {
        val normalized = host?.lowercase(Locale.ROOT) ?: return false
        return authHosts.contains(normalized)
    }

    fun isHttps(raw: String?): Boolean {
        val uri = parse(raw) ?: return false
        return uri.scheme?.equals("https", ignoreCase = true) == true && !uri.host.isNullOrBlank()
    }

    /** Returns a safe OpenHands HTTPS URL, or null if the input is not one. */
    fun sanitize(raw: String?): String? {
        val uri = parse(raw) ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (!isOpenHandsHost(uri.host)) return null
        if (!uri.userInfo.isNullOrBlank()) return null
        return uri.toString()
    }

    fun isConversationUrl(raw: String?): Boolean {
        val uri = parse(raw) ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (!uri.host.equals(APP_HOST, ignoreCase = true)) return false
        val match = conversationIdPattern.matchEntire(uri.path ?: return false) ?: return false
        return !reservedConversationPaths.contains(match.groupValues[1].lowercase(Locale.ROOT))
    }

    /** Only conversation URLs (or the app root) are eligible for automatic restore. */
    fun isRestorable(raw: String?): Boolean {
        val uri = parse(raw) ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (!uri.host.equals(APP_HOST, ignoreCase = true)) return false
        if (isTransient(raw)) return false
        val path = uri.path ?: return false
        return path == "/" || path.isBlank() || isConversationUrl(raw)
    }

    fun isTransient(raw: String?): Boolean {
        val path = parse(raw)?.path?.lowercase(Locale.ROOT) ?: return true
        return transientPaths.any { path == it || path.startsWith(it) }
    }

    fun conversationListUrl(): String = BASE_URL

    fun upgradeOpenHandsToHttps(raw: String?): String? {
        val uri = parse(raw) ?: return null
        if (!uri.scheme.equals("http", ignoreCase = true)) return null
        if (!isOpenHandsHost(uri.host)) return null
        if (!uri.userInfo.isNullOrBlank()) return null
        return try {
            URI(
                "https",
                uri.userInfo,
                uri.host,
                if (uri.port == 80) -1 else uri.port,
                uri.path,
                uri.query,
                uri.fragment,
            ).toString()
        } catch (_: Exception) {
            null
        }
    }

    /** Whether a link should leave the WebView when the user enabled external links. */
    fun shouldOpenExternally(raw: String?, openExternalLinks: Boolean): Boolean {
        if (!openExternalLinks) return false
        val uri = parse(raw) ?: return true
        if (!uri.scheme.equals("https", ignoreCase = true)) return true
        if (isOpenHandsHost(uri.host)) return isPublicOpenHandsHost(uri.host)
        return !isAuthNavigation(uri)
    }

    private fun isPublicOpenHandsHost(host: String?): Boolean {
        val normalized = host?.lowercase(Locale.ROOT) ?: return false
        return normalized == "all-hands.dev" ||
            normalized == "www.all-hands.dev" ||
            normalized == "docs.all-hands.dev" ||
            normalized == "blog.all-hands.dev" ||
            isRuntimePreviewHost(normalized)
    }

    private fun isAuthNavigation(uri: URI): Boolean {
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        if (!isAuthHost(host)) return false
        val path = (uri.path ?: "").lowercase(Locale.ROOT)
        return when (host) {
            "github.com", "gist.github.com" ->
                path.startsWith("/login") || path.startsWith("/session") || path.startsWith("/apps/")
            "gitlab.com" -> path.startsWith("/users/sign_in") || path.startsWith("/oauth/")
            "bitbucket.org" -> path.startsWith("/account/signin") ||
                path.startsWith("/site/oauth2/") || path.startsWith("/oauth/")
            else -> true
        }
    }

    fun hostOf(raw: String?): String? = parse(raw)?.host
}
