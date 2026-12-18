package dev.openhands.cloud.web

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.ContextCompat
import dev.openhands.cloud.R
import java.util.Locale

object ExternalLinkHandler {
    private const val CHROME_PACKAGE = "com.android.chrome"

    /**
     * Opens an external URI. When [useChromeCustomTab] is true, http(s) links
     * are handed to Chrome Custom Tabs so the main WebView and its conversation
     * stay untouched. Everything else keeps the normal system-intent path.
     */
    fun open(context: Context, uri: Uri, useChromeCustomTab: Boolean = false): Boolean {
        if (useChromeCustomTab && openInCustomTab(context, uri)) return true
        return openWithSystemIntent(context, uri)
    }

    fun openInCustomTab(context: Context, uri: Uri): Boolean =
        isHttp(uri) && openInChromeCustomTab(context, uri)

    fun isHttp(uri: Uri): Boolean =
        uri.scheme?.lowercase(Locale.ROOT) in setOf("http", "https")

    private fun openInChromeCustomTab(context: Context, uri: Uri): Boolean {
        val packageName = runCatching {
            CustomTabsClient.getPackageName(context, listOf(CHROME_PACKAGE), true)
        }.getOrNull() ?: return false

        val colors = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(ContextCompat.getColor(context, R.color.surface))
            .setNavigationBarColor(ContextCompat.getColor(context, R.color.background))
            .build()
        val customTabsIntent = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .setUrlBarHidingEnabled(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
            .setDefaultColorSchemeParams(colors)
            .build()
            .apply { intent.setPackage(packageName) }

        return runCatching {
            customTabsIntent.launchUrl(context, uri)
            true
        }.getOrDefault(false)
    }

    private fun openWithSystemIntent(context: Context, uri: Uri): Boolean {
        val intent = buildIntent(uri) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) == null) return false
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun buildIntent(uri: Uri): Intent? {
        return when (uri.scheme?.lowercase(Locale.ROOT)) {
            "http", "https", "mailto", "tel", "sms" -> Intent(Intent.ACTION_VIEW, uri)
            "intent" -> safeIntent(uri)
            else -> null
        }
    }

    /** Prevents a remote page from redirecting the app into an arbitrary component. */
    private fun safeIntent(uri: Uri): Intent? {
        return try {
            val parsed = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
            val data = parsed.data ?: return null
            if (data.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https")) return null
            Intent(Intent.ACTION_VIEW, data)
        } catch (_: Exception) {
            null
        }
    }
}
