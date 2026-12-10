package app.privatemedia.browser.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class VideoMeta(
    val streamUrl: String,
    val poster: String? = null,
    val title: String? = null,
    val durationSeconds: Int = 0,
    val qualities: List<Pair<Int, String>> = emptyList(),
    val downloadUrl: String? = null,
)

object HtmlText {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun stripHtml(input: String?): String {
        if (input.isNullOrBlank()) return ""
        var s = input
        s = Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s, " ")
        s = Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s, " ")
        s = Regex("<[^>]+>").replace(s, " ")
        s = decodeEntities(s)
        return s.replace(Regex("\\s+"), " ").trim()
    }

    fun decodeEntities(input: String): String {
        var s = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&apos;", "'")
        s = Regex("&#(x?)([0-9a-fA-F]+);").replace(s) { m ->
            val code = if (m.groupValues[1].isNotEmpty()) m.groupValues[2].toIntOrNull(16)
            else m.groupValues[2].toIntOrNull()
            if (code != null && code > 0) String(Character.toChars(code)) else m.value
        }
        return s
    }

    fun videoMeta(html: String, pageUrl: String): VideoMeta? {
        var stream: String? = null
        var poster: String? = null
        var title: String? = null
        var duration = 0

        for (block in jsonLdBlocks(html)) {
            val obj = findVideoObject(runCatching { json.parseToJsonElement(block) }.getOrNull()) ?: continue
            stream = stream ?: obj.string("contentUrl") ?: obj.string("embedUrl")
            poster = poster ?: obj.string("thumbnailUrl") ?: obj.stringArray("thumbnailUrl")?.firstOrNull()
            title = title ?: obj.string("name")
            duration = duration.takeIf { it > 0 } ?: isoDurationSeconds(obj.string("duration"))
            if (stream != null) break
        }

        if (stream == null) {
            stream = Regex("\"contentUrl\"\\s*:\\s*\"([^\"]+)\"")
                .find(html)?.groupValues?.get(1)?.replace("\\/", "/")
        }

        if (stream == null) {
            val tag = Regex("<video[^>]*id=\"bokon-main[^>]*>", RegexOption.IGNORE_CASE).find(html)?.value
            if (tag != null) {
                stream = Regex("\\ssrc=\"([^\"]+)\"").find(tag)?.groupValues?.get(1)
                poster = Regex("\\sposter=\"([^\"]+)\"").find(tag)?.groupValues?.get(1)
            }
        }

        // Plain HTML5 players: <video poster=".."><source src=".."></video>
        if (stream == null) {
            val video = Regex("<video\\b[^>]*>", RegexOption.IGNORE_CASE).find(html)?.value
            if (video != null) {
                poster = poster ?: Regex("\\sposter=\"([^\"]+)\"").find(video)?.groupValues?.get(1)
                stream = Regex("\\ssrc=\"([^\"]+)\"").find(video)?.groupValues?.get(1)
                    ?.takeIf { it.contains(".mp4") || it.contains(".webm") }
            }
            if (stream == null) {
                stream = Regex("<source\\b[^>]*src=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.get(1)
            }
        }

        val src = stream?.replace("\\/", "/")?.let { MediaUrlRewriter.absolute(pageUrl, it) } ?: return null
        if (src.isBlank()) return null

        return VideoMeta(
            streamUrl = src,
            poster = poster?.let { MediaUrlRewriter.absolute(pageUrl, it) },
            title = title,
            durationSeconds = duration,
            qualities = qualitiesFor(html, src),
        )
    }

    private fun jsonLdBlocks(html: String): List<String> =
        Regex(
            "<script[^>]*type=\"application/ld\\+json\"[^>]*>(.*?)</script>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        ).findAll(html).map { it.groupValues[1] }.toList()

    private fun findVideoObject(element: JsonElement?): JsonObject? {
        when (element) {
            is JsonObject -> {
                val type = element["@type"]
                val typeText = when (type) {
                    is JsonPrimitive -> type.content
                    is JsonArray -> type.joinToString(" ") { (it as? JsonPrimitive)?.content ?: "" }
                    else -> ""
                }
                if (typeText.contains("VideoObject", ignoreCase = true)) return element
                for (value in element.values) {
                    findVideoObject(value)?.let { return it }
                }
            }
            is JsonArray -> {
                for (item in element) findVideoObject(item)?.let { return it }
            }
            else -> Unit
        }
        return null
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.stringArray(key: String): List<String>? =
        (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }

    fun isoDurationSeconds(value: String?): Int {
        if (value.isNullOrBlank()) return 0
        val m = Regex("PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?").find(value) ?: return 0
        val h = m.groupValues[1].toIntOrNull() ?: 0
        val min = m.groupValues[2].toIntOrNull() ?: 0
        val sec = m.groupValues[3].toIntOrNull() ?: 0
        return h * 3600 + min * 60 + sec
    }

    private fun qualitiesFor(html: String, mainUrl: String): List<Pair<Int, String>> {
        val mainMatch = Regex("https://dl\\.bokon\\.to/([0-9a-fA-F-]+)/play_(\\d+)p\\.mp4").find(mainUrl)
            ?: return emptyList()
        val uuid = mainMatch.groupValues[1]
        return Regex("https://dl\\.bokon\\.to/([0-9a-fA-F-]+)/play_(\\d+)p\\.mp4")
            .findAll(html)
            .filter { it.groupValues[1] == uuid }
            .map { it.groupValues[2].toInt() to it.value }
            .distinctBy { it.first }
            .sortedByDescending { it.first }
            .toList()
    }
}
