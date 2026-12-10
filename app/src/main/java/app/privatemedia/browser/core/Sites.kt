package app.privatemedia.browser.core

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URI

@Serializable
data class Site(
    val id: String,
    val name: String,
    val url: String,
    /** Empty means "guess from the host", so site lists saved before 1.9.0 keep working. */
    val kind: String = "",
)

object Sites {
    const val KIR2KOS_ID = "kir2kos"
    const val LUTICLIP_ID = "luticlip"

    const val KIND_K2K = "k2k"
    const val KIND_WORDPRESS = "wordpress"

    private const val PREFS = "pmb_sites"
    private const val KEY_LIST = "list"
    private const val KEY_ACTIVE = "active"

    private val defaults = listOf(
        Site(KIR2KOS_ID, "Kir2Kos", DEFAULT_HOME, KIND_K2K),
        Site(LUTICLIP_ID, "LutiClip", "https://luticlip.com/", KIND_WORDPRESS),
    )

    private var store: SharedPreferences? = null
    private val json = Json { ignoreUnknownKeys = true }

    var items by mutableStateOf(defaults)
        private set

    var activeId by mutableStateOf(KIR2KOS_ID)
        private set

    val active: Site
        get() = items.firstOrNull { it.id == activeId } ?: items.firstOrNull() ?: defaults.first()

    fun init(context: Context) {
        store = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val decoded = store?.getString(KEY_LIST, null)?.let {
            runCatching { json.decodeFromString<List<Site>>(it) }.getOrNull()
        }
        items = if (decoded.isNullOrEmpty()) defaults else decoded
        val savedActive = store?.getString(KEY_ACTIVE, null)
        activeId = savedActive?.takeIf { id -> items.any { it.id == id } } ?: items.first().id
    }

    fun select(id: String) {
        if (items.none { it.id == id }) return
        activeId = id
        store?.edit()?.putString(KEY_ACTIVE, id)?.apply()
    }

    /** Returns null on success, or a Persian error message. */
    fun add(name: String, rawUrl: String): String? {
        val url = normalizeUrl(rawUrl) ?: return "نشانی سایت نامعتبر است"
        if (items.any { sameHost(it.url, url) }) return "این سایت قبلاً اضافه شده است"
        val label = name.trim().ifBlank { hostOf(url) ?: "سایت" }
        val id = "u" + System.currentTimeMillis().toString(36)
        items = items + Site(id, label, url)
        persist()
        return null
    }

    fun remove(id: String) {
        if (items.size <= 1 || items.none { it.id == id }) return
        items = items.filterNot { it.id == id }
        if (activeId == id) {
            activeId = items.first().id
            store?.edit()?.putString(KEY_ACTIVE, activeId)?.apply()
        }
        persist()
    }

    /** Restores a site list from a backup file. */
    fun replaceAll(incoming: List<Site>, active: String?) {
        val cleaned = incoming
            .mapNotNull { site ->
                val url = normalizeUrl(site.url) ?: return@mapNotNull null
                site.copy(url = url, name = site.name.trim().ifBlank { hostOf(url) ?: "سایت" })
            }
            .distinctBy { hostOf(it.url) ?: it.url }
        if (cleaned.isEmpty()) return
        items = cleaned
        activeId = active?.takeIf { id -> cleaned.any { it.id == id } } ?: cleaned.first().id
        persist()
        store?.edit()?.putString(KEY_ACTIVE, activeId)?.apply()
    }

    fun lastUrl(id: String): String? = store?.getString("last_$id", null)?.takeIf { it.isNotBlank() }

    fun setLastUrl(id: String, url: String) {
        if (!url.startsWith("http")) return
        store?.edit()?.putString("last_$id", url)?.apply()
    }

    fun siteOf(url: String): Site? = items.firstOrNull { sameHost(url, it.url) }

    /** Which gallery/video parser feeds the tabs for this site. */
    fun engineOf(site: Site): String = when {
        site.kind == KIND_WORDPRESS || site.kind == KIND_K2K -> site.kind
        hostOf(site.url)?.endsWith("luticlip.com") == true -> KIND_WORDPRESS
        else -> KIND_K2K
    }

    fun sameHost(a: String, b: String): Boolean {
        val ha = hostOf(a) ?: return false
        val hb = hostOf(b) ?: return false
        return ha == hb || ha.endsWith(".$hb") || hb.endsWith(".$ha")
    }

    fun hostOf(url: String): String? =
        runCatching { URI(url).host }.getOrNull()?.lowercase()?.removePrefix("www.")?.ifBlank { null }

    fun normalizeUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val host = hostOf(withScheme) ?: return null
        if (!host.contains('.') || host.startsWith('.') || host.endsWith('.')) return null
        return withScheme
    }

    private fun persist() {
        store?.edit()?.putString(KEY_LIST, json.encodeToString(items))?.apply()
    }
}
