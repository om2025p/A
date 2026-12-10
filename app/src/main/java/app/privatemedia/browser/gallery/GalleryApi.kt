package app.privatemedia.browser.gallery

import app.privatemedia.browser.core.MediaUrlRewriter
import app.privatemedia.browser.core.Net
import app.privatemedia.browser.core.SITE_HOST
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class PhotoItem(
    val id: Long,
    val url: String,
    val permalink: String = "",
    val likes: Int = 0,
    val views: Int = 0,
    @SerialName("time_ago") val timeAgo: String = "",
)

object GalleryApi {

    const val PAGE_SIZE = 60

    private const val BASE = "https://$SITE_HOST"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun page(page: Int, size: Int = PAGE_SIZE, sort: String = "newest"): List<PhotoItem> {
        val url = "$BASE/wp-json/k2k/v1/photos?page=$page&pageSize=$size&sort=$sort"
        val body = Net.get(url)
        val items = json.decodeFromString<List<PhotoItem>>(body)
        return items
            .asSequence()
            .filter { it.url.isNotBlank() }
            .map {
                it.copy(
                    url = MediaUrlRewriter.absolute(BASE + "/", it.url),
                    permalink = if (it.permalink.isBlank()) it.permalink
                    else MediaUrlRewriter.absolute(BASE + "/", it.permalink),
                )
            }
            .distinctBy { it.id }
            .toList()
    }
}
