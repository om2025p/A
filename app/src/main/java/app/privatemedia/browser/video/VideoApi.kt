package app.privatemedia.browser.video

import app.privatemedia.browser.core.HtmlText
import app.privatemedia.browser.core.MediaUrlRewriter
import app.privatemedia.browser.core.Net
import app.privatemedia.browser.core.SITE_HOST
import app.privatemedia.browser.core.Sites
import app.privatemedia.browser.gallery.WordPressApi
import app.privatemedia.browser.core.VideoMeta
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class VideoCard(
    val url: String,
    val title: String = "",
    val thumb: String = "",
    val anim: String = "",
    val duration: String = "",
    val views: String = "",
    val likes: String = "",
    val date: String = "",
    val quality: String = "",
)

@Serializable
data class ReelItem(
    @SerialName("post_id") val postId: Long = 0,
    val src: String = "",
    val poster: String = "",
    @SerialName("download_url") val downloadUrl: String = "",
    @SerialName("post_url") val postUrl: String = "",
)

@Serializable
private data class ReelsFeed(val videos: List<ReelItem> = emptyList())

object ReelsCache {
    @Volatile private var map: Map<Long, ReelItem> = emptyMap()
    @Volatile private var loadedAt: Long = 0L
    private const val TTL_MS = 10 * 60 * 1000L

    suspend fun ensure() {
        if (System.currentTimeMillis() - loadedAt < TTL_MS && map.isNotEmpty()) return
        val body = Net.getOrNull("https://$SITE_HOST/wp-content/uploads/bokon-shorts-latest-live.json")
            ?: return
        val feed = runCatching {
            Json { ignoreUnknownKeys = true; isLenient = true }
                .decodeFromString<ReelsFeed>(body)
        }.getOrNull() ?: return
        map = feed.videos.filter { it.postId != 0L && it.src.isNotBlank() }.associateBy { it.postId }
        loadedAt = System.currentTimeMillis()
    }

    fun get(postId: Long): ReelItem? = map[postId]
}

object VideoApi {

    const val PAGE_SIZE = 24

    private const val BASE = "https://$SITE_HOST"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun page(page: Int, size: Int = PAGE_SIZE): List<VideoCard> {
        val url = "$BASE/wp-json/k2k/v1/grid-page/latest/all/$size/$page"
        val body = Net.get(url)
        val items = json.decodeFromString<List<VideoCard>>(body)
        return items.asSequence()
            .filter { it.url.isNotBlank() }
            .map {
                it.copy(
                    url = MediaUrlRewriter.absolute(BASE + "/", it.url),
                    thumb = MediaUrlRewriter.absolute(BASE + "/", it.thumb),
                    anim = MediaUrlRewriter.absolute(BASE + "/", it.anim),
                    title = HtmlText.stripHtml(it.title),
                    duration = HtmlText.stripHtml(it.duration),
                    views = HtmlText.stripHtml(it.views),
                    likes = HtmlText.stripHtml(it.likes),
                    date = HtmlText.stripHtml(it.date),
                    quality = HtmlText.stripHtml(it.quality),
                )
            }
            .distinctBy { it.url }
            .toList()
    }

    fun postIdFromUrl(url: String): Long? =
        Regex("(\\d{4,})/?$").find(url.trimEnd('/'))?.groupValues?.get(1)?.toLongOrNull()

    /** Picks the parser that matches the site the URL belongs to. */
    suspend fun resolveAny(videoPageUrl: String): VideoMeta? {
        val site = Sites.siteOf(videoPageUrl) ?: Sites.active
        return if (Sites.engineOf(site) == Sites.KIND_WORDPRESS) {
            WordPressApi.resolve(videoPageUrl)
        } else {
            resolve(videoPageUrl)
        }
    }

    suspend fun resolve(videoPageUrl: String): VideoMeta? {
        val id = postIdFromUrl(videoPageUrl)
        if (id != null) {
            ReelsCache.ensure()
            ReelsCache.get(id)?.let { reel ->
                if (reel.src.isNotBlank()) {
                    return VideoMeta(
                        streamUrl = reel.src,
                        poster = reel.poster.takeIf { it.isNotBlank() }
                            ?.let { MediaUrlRewriter.absolute(BASE + "/", it) },
                        title = null,
                        downloadUrl = reel.downloadUrl.takeIf { it.isNotBlank() },
                    )
                }
            }
        }
        val html = Net.getOrNull(videoPageUrl) ?: return null
        return HtmlText.videoMeta(html, videoPageUrl)
    }
}
