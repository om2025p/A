package app.privatemedia.browser

import app.privatemedia.browser.core.Favorite
import app.privatemedia.browser.core.FavoriteKind
import app.privatemedia.browser.core.FavoritesCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoritesCodecTest {

    private fun fav(
        kind: FavoriteKind = FavoriteKind.Video,
        key: String = "https://kir2kos.net/video/a/",
        title: String = "عنوان",
    ) = Favorite(kind = kind, key = key, mediaUrl = key, thumb = "https://x/t.jpg", title = title)

    @Test
    fun `toggle adds then removes`() {
        val added = FavoritesCodec.toggle(emptyList(), fav())
        assertEquals(1, added.size)
        assertTrue(FavoritesCodec.contains(added, FavoriteKind.Video, fav().key))

        val removed = FavoritesCodec.toggle(added, fav())
        assertTrue(removed.isEmpty())
        assertFalse(FavoritesCodec.contains(removed, FavoriteKind.Video, fav().key))
    }

    @Test
    fun `toggle puts the newest item first`() {
        val first = FavoritesCodec.toggle(emptyList(), fav(key = "a"), now = 1)
        val second = FavoritesCodec.toggle(first, fav(key = "b"), now = 2)
        assertEquals(listOf("b", "a"), second.map { it.key })
        assertEquals(2L, second.first().addedAt)
    }

    @Test
    fun `same key in different kinds is tracked separately`() {
        val photo = fav(kind = FavoriteKind.Photo, key = "same")
        val video = fav(kind = FavoriteKind.Video, key = "same")
        val list = FavoritesCodec.toggle(FavoritesCodec.toggle(emptyList(), photo), video)
        assertEquals(2, list.size)
        assertTrue(FavoritesCodec.contains(list, FavoriteKind.Photo, "same"))
        assertTrue(FavoritesCodec.contains(list, FavoriteKind.Video, "same"))

        val afterRemove = FavoritesCodec.remove(list, FavoriteKind.Photo, "same")
        assertEquals(1, afterRemove.size)
        assertTrue(FavoritesCodec.contains(afterRemove, FavoriteKind.Video, "same"))
    }

    @Test
    fun `encode decode round trip keeps persian text`() {
        val list = listOf(
            fav(kind = FavoriteKind.Photo, key = "https://kir2kos.net/photo/x/", title = "تصویر فارسی"),
            fav(key = "https://kir2kos.net/video/y/", title = "ویدیوی «تست»"),
        )
        val decoded = FavoritesCodec.decode(FavoritesCodec.encode(list))
        assertEquals(list, decoded)
    }

    @Test
    fun `corrupt or empty json decodes to empty list`() {
        assertTrue(FavoritesCodec.decode(null).isEmpty())
        assertTrue(FavoritesCodec.decode("").isEmpty())
        assertTrue(FavoritesCodec.decode("{not json").isEmpty())
    }

    @Test
    fun `list is capped at the maximum size`() {
        var list = emptyList<Favorite>()
        repeat(FavoritesCodec.MAX + 5) { i ->
            list = FavoritesCodec.toggle(list, fav(key = "k$i"), now = i.toLong())
        }
        assertEquals(FavoritesCodec.MAX, list.size)
        assertEquals("k${FavoritesCodec.MAX + 4}", list.first().key)
    }
}
