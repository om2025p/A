package app.privatemedia.browser

import app.privatemedia.browser.core.BackupCodec
import app.privatemedia.browser.core.BackupSettings
import app.privatemedia.browser.core.BackupStats
import app.privatemedia.browser.core.Favorite
import app.privatemedia.browser.core.FavoriteKind
import app.privatemedia.browser.core.Prefs
import app.privatemedia.browser.core.Site
import app.privatemedia.browser.core.Sites
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    private val prefs = Prefs(
        adblockEnabled = false,
        thumbWidth = 480,
        prefetch = false,
        memorySaver = true,
        autoplay = true,
        ageConfirmed = true,
        blocklistUrl = "https://example.test/list.txt",
        blocklistVersion = "ext-7",
        externalLinksInApp = true,
        saveScroll = false,
    )

    private val favorites = listOf(
        Favorite(FavoriteKind.Photo, "https://kir2kos.net/p/1", "https://cdn.test/1.jpg", addedAt = 1000),
        Favorite(FavoriteKind.Video, "https://kir2kos.net/v/2", "https://cdn.test/2.jpg", thumb = "t", addedAt = 2000),
    )

    private val watchLater = listOf(
        Favorite(FavoriteKind.Video, "https://kir2kos.net/v/9", "https://cdn.test/9.jpg", addedAt = 3000),
    )

    @Test
    fun roundTripKeepsSettingsFavoritesAndStats() {
        val payload = BackupCodec.snapshot(
            prefs = prefs,
            favorites = favorites,
            watchLater = watchLater,
            stats = BackupStats(ads = 12, trackers = 3, popups = 1),
            appVersion = "1.5.0",
            now = 42L,
        )

        val restored = BackupCodec.decode(BackupCodec.encode(payload))

        assertTrue(restored != null)
        assertEquals(BackupCodec.SCHEMA, restored!!.schema)
        assertEquals(42L, restored.createdAt)
        assertEquals("1.5.0", restored.appVersion)
        assertEquals(favorites, restored.favorites)
        assertEquals(watchLater, restored.watchLater)
        assertEquals(BackupStats(12, 3, 1), restored.blockStats)
        assertEquals(prefs.adblockEnabled, BackupCodec.toPrefs(restored.settings).adblockEnabled)
        assertEquals(prefs.thumbWidth, BackupCodec.toPrefs(restored.settings).thumbWidth)
        assertEquals(prefs.blocklistUrl, BackupCodec.toPrefs(restored.settings).blocklistUrl)
        assertEquals(prefs.saveScroll, BackupCodec.toPrefs(restored.settings).saveScroll)
    }

    @Test
    fun decodeRejectsGarbage() {
        assertNull(BackupCodec.decode("not json"))
        assertNull(BackupCodec.decode(""))
        assertNull(BackupCodec.decode(null))
        assertNull(BackupCodec.decode("""{"schema":1,"favorites":"oops"}"""))
    }

    @Test
    fun decodeRejectsFutureSchema() {
        assertNull(BackupCodec.decode("""{"schema":99,"appVersion":"9.9.9"}"""))
    }

    @Test
    fun decodeIgnoresUnknownKeys() {
        val raw = """{"schema":1,"appVersion":"2.0.0","futureField":{"a":1},"settings":{"unknown":true}}"""
        val restored = BackupCodec.decode(raw)
        assertTrue(restored != null)
        assertEquals("2.0.0", restored!!.appVersion)
    }

    @Test
    fun roundTripKeepsSites() {
        val sites = listOf(
            Site(Sites.KIR2KOS_ID, "Kir2Kos", "https://kir2kos.net/"),
            Site(Sites.LUTICLIP_ID, "LutiClip", "https://luticlip.com/"),
        )
        val payload = BackupCodec.snapshot(
            prefs = prefs,
            favorites = emptyList(),
            stats = BackupStats(),
            appVersion = "1.8.0",
            now = 1L,
            sites = sites,
            activeSiteId = Sites.LUTICLIP_ID,
        )

        val restored = BackupCodec.decode(BackupCodec.encode(payload))

        assertEquals(sites, restored?.sites)
        assertEquals(Sites.LUTICLIP_ID, restored?.activeSiteId)
    }

    @Test
    fun thumbWidthIsClampedOnRestore() {
        val tooSmall = BackupCodec.toPrefs(BackupSettings(thumbWidth = 10))
        val tooLarge = BackupCodec.toPrefs(BackupSettings(thumbWidth = 5000))
        assertEquals(160, tooSmall.thumbWidth)
        assertEquals(1280, tooLarge.thumbWidth)
    }
}
