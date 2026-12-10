package app.privatemedia.browser.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Persists the WebView scroll offset per URL so it survives site switches and restarts. */
object ScrollStore {
    private const val PREFS = "pmb_scroll"
    private const val KEY = "map"
    private const val MAX = 200

    private var store: SharedPreferences? = null
    private val json = Json { ignoreUnknownKeys = true }
    private val map = LinkedHashMap<String, Int>()

    fun init(context: Context) {
        store = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = runCatching {
            json.decodeFromString<Map<String, Int>>(store?.getString(KEY, "{}") ?: "{}")
        }.getOrElse { emptyMap() }
        map.clear()
        map.putAll(saved)
    }

    fun all(): Map<String, Int> = map.toMap()

    fun put(url: String, y: Int) {
        map[url] = y
        while (map.size > MAX) {
            map.remove(map.keys.first())
        }
        val text = runCatching { json.encodeToString<Map<String, Int>>(map.toMap()) }.getOrNull() ?: return
        store?.edit()?.putString(KEY, text)?.apply()
    }
}
