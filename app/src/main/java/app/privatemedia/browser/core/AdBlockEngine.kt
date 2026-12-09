package app.privatemedia.browser.core

import android.content.Context
import java.net.URI
import java.util.concurrent.atomic.AtomicReference

enum class BlockKind { AD, TRACKER }

object AdBlockEngine {

    /** Hosts that must never be blocked: the site itself and its media/CDN dependencies. */
    private val allowHosts = setOf(
        "kir2kos.net", "www.kir2kos.net", "dl.bokon.to",
        "cdnjs.cloudflare.com", "s.w.org", "w.org",
        "fonts.googleapis.com", "fonts.gstatic.com",
    )

    private val pathRules = listOf(
        Regex("/prebid[.\\-_/]", RegexOption.IGNORE_CASE),
        Regex("/popunder[.\\-_/]", RegexOption.IGNORE_CASE),
        Regex("/ads?bygoogle\\.js", RegexOption.IGNORE_CASE),
        Regex("/adserver[.\\-_/]", RegexOption.IGNORE_CASE),
    )

    private val ads = AtomicReference<Set<String>>(emptySet())
    private val trackers = AtomicReference<Set<String>>(emptySet())

    fun init(context: Context) {
        val adsText = runCatching {
            context.assets.open("adblock_ads.txt").bufferedReader().use { it.readText() }
        }.getOrDefault("")
        val trkText = runCatching {
            context.assets.open("adblock_trackers.txt").bufferedReader().use { it.readText() }
        }.getOrDefault("")
        load(adsText, trkText)
    }

    fun load(adsText: String, trackersText: String) {
        ads.set(parse(adsText))
        trackers.set(parse(trackersText))
    }

    fun loadAds(text: String) = ads.set(parse(text))
    fun loadTrackers(text: String) = trackers.set(parse(text))

    private fun parse(text: String): Set<String> = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .map { it.lowercase().removePrefix("*.").removePrefix(".") }
        .filter { it.contains('.') }
        .toSet()

    fun classify(url: String): BlockKind? {
        val uri = try {
            URI(url)
        } catch (e: Exception) {
            return null
        }
        val host = uri.host?.lowercase() ?: return null
        if (isAllowlisted(host)) return null
        val path = uri.path ?: ""
        if (pathRules.any { it.containsMatchIn(path) }) return BlockKind.AD
        if (matches(host, ads.get())) return BlockKind.AD
        if (matches(host, trackers.get())) return BlockKind.TRACKER
        return null
    }

    fun isAllowlisted(host: String): Boolean =
        allowHosts.any { host == it || host.endsWith(".$it") }

    private fun matches(host: String, set: Set<String>): Boolean {
        if (set.isEmpty()) return false
        if (host in set) return true
        var idx = host.indexOf('.')
        while (idx >= 0) {
            if (host.substring(idx + 1) in set) return true
            idx = host.indexOf('.', idx + 1)
        }
        return false
    }
}
