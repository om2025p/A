package app.privatemedia.browser.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * "دیدن در آینده" list. It is deliberately separate from stars: starring marks a favourite,
 * this marks something to open later. Both record [Favorite.addedAt] to the millisecond.
 */
object WatchLater {
    private const val PREFS = "pmb_watch_later"
    private const val KEY = "list"

    private var store: android.content.SharedPreferences? = null

    var items by mutableStateOf<List<Favorite>>(emptyList())
        private set

    fun init(context: Context) {
        store = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        items = FavoritesCodec.decode(store?.getString(KEY, null))
    }

    fun isSaved(kind: FavoriteKind, key: String): Boolean =
        FavoritesCodec.contains(items, kind, key)

    /** Returns true when the item is now in the list. */
    fun toggle(item: Favorite): Boolean {
        val nowSaved = !isSaved(item.kind, item.key)
        items = FavoritesCodec.toggle(items, item)
        persist()
        return nowSaved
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
