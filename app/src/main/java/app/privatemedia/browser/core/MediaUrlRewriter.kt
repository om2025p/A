package app.privatemedia.browser.core

import java.net.URI

/**
 * Rewrites image URLs to the site's own Cloudflare image-resizing endpoint so that
 * grid thumbnails are downloaded and decoded at display size instead of full size.
 * Originals are never rewritten.
 */
object MediaUrlRewriter {

    private val imageExt = Regex("\\.(jpe?g|png|webp|gif)$", RegexOption.IGNORE_CASE)

    fun absolute(base: String, url: String): String {
        val u = url.trim()
        if (u.isEmpty()) return u
        if (u.startsWith("http://") || u.startsWith("https://")) return u
        if (u.startsWith("//")) return "https:$u"
        val b = runCatching { URI(base) }.getOrNull() ?: return u
        val origin = "${b.scheme}://${b.rawAuthority}"
        if (u.startsWith("/")) return origin + u
        val dir = base.substringBeforeLast('/', base)
        return "$dir/$u"
    }

    fun isImage(url: String): Boolean {
        val path = runCatching { URI(url).rawPath }.getOrNull() ?: return false
        return imageExt.containsMatchIn(path)
    }

    fun isSiteHost(host: String?): Boolean {
        val h = host?.lowercase() ?: return false
        return h == SITE_HOST || h.endsWith(".$SITE_HOST")
    }

    fun thumb(url: String, width: Int, quality: Int = 70): String {
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        if (!isSiteHost(uri.host)) return url
        val path = uri.rawPath ?: return url
        if (path.contains("/cdn-cgi/image/")) return url
        if (!imageExt.containsMatchIn(path)) return url
        if (!path.contains("/wp-content/") && !path.contains("/gallery/")) return url
        val prefix = "/cdn-cgi/image/width=$width,quality=$quality"
        return if (path.contains('%')) {
            "https://$SITE_HOST$prefix$path"
        } else {
            runCatching { URI("https", SITE_HOST, prefix + path, null).toASCIIString() }.getOrDefault(url)
        }
    }

    /** Removes a /cdn-cgi/image/<params> segment, returning the original asset URL. */
    fun original(url: String): String {
        val marker = "/cdn-cgi/image/"
        val i = url.indexOf(marker)
        if (i < 0) return url
        val rest = url.substring(i + marker.length)
        val slash = rest.indexOf('/')
        if (slash < 0) return url
        return url.substring(0, i) + rest.substring(slash)
    }
}
