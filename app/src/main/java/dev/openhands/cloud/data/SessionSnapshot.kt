package dev.openhands.cloud.data

import dev.openhands.cloud.web.OpenHandsUrls
import org.json.JSONArray
import org.json.JSONObject

data class ScrollPosition(
    val key: String,
    val index: Int,
    val top: Int,
)

data class SessionSnapshot(
    val url: String,
    val title: String?,
    val scroll: List<ScrollPosition>,
    val savedAt: Long,
    val sandboxLostAt: Long? = null,
    val sandboxEvidence: String? = null,
) {
    fun toJson(): String = JSONObject().apply {
        put("schema", SCHEMA)
        put("url", url)
        put("title", title?.take(300))
        put("savedAt", savedAt)
        put("scroll", scrollToJson(scroll))
        sandboxLostAt?.let { put("sandboxLostAt", it) }
        sandboxEvidence?.let { put("sandboxEvidence", it.take(500)) }
    }.toString()

    companion object {
        const val SCHEMA = 1

        fun fromJson(raw: String?): SessionSnapshot? {
            if (raw.isNullOrBlank() || raw.length > 64_000) return null
            return try {
                val json = JSONObject(raw)
                if (json.optInt("schema", -1) != SCHEMA) return null
                val url = json.optString("url")
                if (!OpenHandsUrls.isRestorable(url)) return null
                SessionSnapshot(
                    url = url,
                    title = json.optString("title").takeIf { it.isNotBlank() }?.take(300),
                    scroll = parseScroll(json.optJSONArray("scroll")),
                    savedAt = json.optLong("savedAt", 0L),
                    sandboxLostAt = json.optLong("sandboxLostAt", 0L).takeIf { it > 0L },
                    sandboxEvidence = json.optString("sandboxEvidence").takeIf { it.isNotBlank() }?.take(500),
                )
            } catch (_: Exception) {
                null
            }
        }

        fun scrollToJson(scroll: List<ScrollPosition>): JSONArray = JSONArray().apply {
            scroll.take(12).forEach { position ->
                put(
                    JSONObject().apply {
                        put("key", position.key.take(500))
                        put("index", position.index.coerceAtLeast(0))
                        put("top", position.top.coerceAtLeast(0))
                    },
                )
            }
        }

        fun parseScroll(array: JSONArray?): List<ScrollPosition> {
            if (array == null) return emptyList()
            val result = ArrayList<ScrollPosition>(array.length().coerceAtMost(12))
            for (index in 0 until array.length().coerceAtMost(12)) {
                val item = array.optJSONObject(index) ?: continue
                val key = item.optString("key").take(500)
                if (key.isBlank()) continue
                result += ScrollPosition(
                    key = key,
                    index = item.optInt("index", index).coerceAtLeast(0),
                    top = item.optInt("top", 0).coerceAtLeast(0),
                )
            }
            return result
        }

        fun parseScroll(raw: String?): List<ScrollPosition> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                parseScroll(JSONArray(raw))
            } catch (_: Exception) {
                emptyList()
            }
        }

        fun scrollToJsonString(scroll: List<ScrollPosition>): String = scrollToJson(scroll).toString()
    }
}
