package app.privatemedia.browser.gallery

import app.privatemedia.browser.core.HtmlText
import app.privatemedia.browser.core.MediaUrlRewriter
import app.privatemedia.browser.core.Net
import app.privatemedia.browser.core.VideoMeta
import app.privatemedia.browser.video.VideoCard

data class ArchiveCard(
    val postId: Long,
    val postUrl: String,
    val title: String,
    val thumb: String,
    val duration: String,
    val quality: String,
)

/**
 * Reads the archive markup of a WordPress theme (post cards with a poster, title and duration)
 * so the gallery and video tabs can show any WordPress site, not only the built-in one.
 */
object WordPressApi {

    private val flags = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)

    private val ARTICLE = Regex("<article\\b([^>]*)>(.*?)</article>", flags)
    private val POST_ID = Regex("data-post-id=\"(\\d+)\"")
    private val THUMB_ATTR = Regex("data-main-thumb=\"([^\"]+)\"")
    private val HREF = Regex("<a\\b[^>]*href=\"([^\"]+)\"")
    private val TITLE_ATTR = Regex("<a\\b[^>]*title=\"([^\"]*)\"")
    private val IMG_SRC = Regex("<img\\b[^>]*src=\"([^\"]+)\"")
    private val HEADER = Regex("<header[^>]*>(.*?)</header>", flags)
    private val SPAN = Regex("<span>(.*?)</span>", flags)
    private val DURATION = Regex("class=\"duration\"[^>]*>(.*?)</span>", flags)
    private val HD_BADGE = Regex("class=\"hd-video\"")

    fun archiveUrl(baseUrl: String, page: Int): String {
        val root = baseUrl.trim().trimEnd('/')
        return if (page <= 1) "$root/" else "$root/page/$page/"
    }

    suspend fun cards(baseUrl: String, page: Int): List<ArchiveCard> =
        parseCards(Net.get(archiveUrl(baseUrl, page)), baseUrl)

    suspend fun photos(baseUrl: String, page: Int): List<PhotoItem> =
        cards(baseUrl, page)
            .filter { it.thumb.isNotBlank() }
            .map { PhotoItem(id = it.postId, url = it.thumb, permalink = it.postUrl) }
            .distinctBy { it.id }

    suspend fun videos(baseUrl: String, page: Int): List<VideoCard> =
        cards(baseUrl, page).map {
            VideoCard(
                url = it.postUrl,
                title = it.title,
                thumb = it.thumb,
                duration = it.duration,
                quality = it.quality,
            )
        }.distinctBy { it.url }

    suspend fun resolve(postUrl: String): VideoMeta? {
        val html = Net.getOrNull(postUrl) ?: return null
        return HtmlText.videoMeta(html, postUrl)
    }

    fun parseCards(html: String, baseUrl: String): List<ArchiveCard> =
        ARTICLE.findAll(html).mapNotNull { match ->
            val attrs = match.groupValues[1]
            val body = match.groupValues[2]
            // Only media cards: the archive also lists plain blog posts without a poster.
            if (!attrs.contains("video-preview-item") && !body.contains("post-thumbnail")) {
                return@mapNotNull null
            }
            val postId = POST_ID.find(attrs)?.groupValues?.get(1)?.toLongOrNull() ?: return@mapNotNull null
            val href = HREF.find(body)?.groupValues?.get(1) ?: return@mapNotNull null
            if (!href.startsWith("http") && !href.startsWith("/")) return@mapNotNull null
            val thumb = THUMB_ATTR.find(attrs)?.groupValues?.get(1)
                ?: IMG_SRC.find(body)?.groupValues?.get(1)
                ?: ""
            val title = headerTitle(body) ?: TITLE_ATTR.find(body)?.groupValues?.get(1) ?: ""
            ArchiveCard(
                postId = postId,
                postUrl = MediaUrlRewriter.absolute(baseUrl, HtmlText.decodeEntities(href)),
                title = HtmlText.stripHtml(title),
                thumb = thumb.takeIf { it.isNotBlank() }
                    ?.let { MediaUrlRewriter.absolute(baseUrl, HtmlText.decodeEntities(it)) }
                    ?: "",
                duration = DURATION.find(body)?.groupValues?.get(1)?.let { HtmlText.stripHtml(it) } ?: "",
                quality = if (HD_BADGE.containsMatchIn(body)) "HD" else "",
            )
        }.distinctBy { it.postId }.toList()

    private fun headerTitle(body: String): String? {
        val header = HEADER.find(body)?.groupValues?.get(1) ?: return null
        return SPAN.find(header)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
    }
}
