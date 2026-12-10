package app.privatemedia.browser.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class FavoriteKind { Photo, Video }

@Serializable
data class Favorite(
    val kind: FavoriteKind,
    val key: String,
    val mediaUrl: String,
    val thumb: String = "",
    val title: String = "",
    val addedAt: Long = 0L,
)

/** Pure list operations, kept separate from Android storage so they can be unit tested. */
object FavoritesCodec {
    const val MAX = 2000

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(items: List<Favorite>): String = json.encodeToString(items)

    fun decode(raw: String?): List<Favorite> =
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { json.decodeFromString<List<Favorite>>(raw) }.getOrDefault(emptyList())

    fun toggle(items: List<Favorite>, item: Favorite, now: Long = System.currentTimeMillis()): List<Favorite> {
        val exists = items.any { it.kind == item.kind && it.key == item.key }
        return if (exists) {
            items.filterNot { it.kind == item.kind && it.key == item.key }
        } else {
            (listOf(item.copy(addedAt = now)) + items).take(MAX)
        }
    }

    fun remove(items: List<Favorite>, kind: FavoriteKind, key: String): List<Favorite> =
        items.filterNot { it.kind == kind && it.key == key }

    fun contains(items: List<Favorite>, kind: FavoriteKind, key: String): Boolean =
        items.any { it.kind == kind && it.key == key }
}

object Favorites {
    private const val PREFS = "pmb_favorites"
    private const val KEY = "list"

    private var store: android.content.SharedPreferences? = null

    var items by mutableStateOf<List<Favorite>>(emptyList())
        private set

    fun init(context: Context) {
        store = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        items = FavoritesCodec.decode(store?.getString(KEY, null))
    }

    fun isFavorite(kind: FavoriteKind, key: String): Boolean =
        FavoritesCodec.contains(items, kind, key)

    /** Returns true when the item is now starred. */
    fun toggle(item: Favorite): Boolean {
        val nowStarred = !isFavorite(item.kind, item.key)
        items = FavoritesCodec.toggle(items, item)
        persist()
        return nowStarred
    }

    fun remove(item: Favorite) {
        items = FavoritesCodec.remove(items, item.kind, item.key)
        persist()
    }

    /** Replaces the whole list, used by backup restore. */
    fun replaceAll(incoming: List<Favorite>) {
        items = incoming
            .distinctBy { it.kind to it.key }
            .sortedByDescending { it.addedAt }
            .take(FavoritesCodec.MAX)
        persist()
    }

    private fun persist() {
        store?.edit()?.putString(KEY, FavoritesCodec.encode(items))?.apply()
    }
}
