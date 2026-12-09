package app.privatemedia.browser

import app.privatemedia.browser.core.AdBlockEngine
import app.privatemedia.browser.core.BlockKind
import app.privatemedia.browser.core.MediaUrlRewriter
import app.privatemedia.browser.core.Net
import app.privatemedia.browser.gallery.GalleryApi
import app.privatemedia.browser.video.VideoApi
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * Real requests against the live site. Skipped unless PMB_LIVE=1 is set:
 *
 *   PMB_LIVE=1 ./gradlew :app:testDebugUnitTest --tests '*LiveSiteIntegrationTest'
 */
class LiveSiteIntegrationTest {

    @Before
    fun requireOptIn() {
        assumeTrue("set PMB_LIVE=1 to run live network checks", System.getenv("PMB_LIVE") == "1")
        val ads = File("src/main/assets/adblock_ads.txt").takeIf { it.exists() }
        val trackers = File("src/main/assets/adblock_trackers.txt").takeIf { it.exists() }
        if (ads != null && trackers != null) {
            AdBlockEngine.load(ads.readText(), trackers.readText())
        }
    }

    @Test
    fun `photo feed parses`() = runBlocking {
        val items = GalleryApi.page(1, 12)
        assertTrue("expected photos", items.isNotEmpty())
        items.forEach {
            assertTrue(it.id > 0)
            assertTrue(it.url.startsWith("https://kir2kos.net/"))
        }
        println("photos=${items.size} first=${items.first().url}")
    }

    @Test
    fun `video grid parses`() = runBlocking {
        val items = VideoApi.page(1, 6)
        assertTrue("expected videos", items.isNotEmpty())
        items.forEach {
            assertTrue(it.url.contains("/video/"))
            assertTrue(it.thumb.startsWith("https://"))
        }
        println("videos=${items.size} first=${items.first().url}")
    }

    @Test
    fun `video page resolves to a playable mp4`() = runBlocking {
        val card = VideoApi.page(1, 4).firstOrNull()
        assertNotNull(card)
        val meta = VideoApi.resolve(card!!.url)
        assertNotNull("no stream resolved for ${card.url}", meta)
        assertTrue(meta!!.streamUrl.startsWith("https://"))
        assertTrue(meta.streamUrl.contains(".mp4"))
        println("stream=${meta.streamUrl} qualities=${meta.qualities.map { it.first }}")
    }

    @Test
    fun `cdn resize returns a smaller image than the original`() = runBlocking {
        val photo = GalleryApi.page(1, 1).first()
        val original = photo.url
        val thumb = MediaUrlRewriter.thumb(original, 360)
        assertTrue(thumb.contains("/cdn-cgi/image/width=360,quality=70/"))

        val originalBytes = fetchBytes(original)
        val thumbBytes = fetchBytes(thumb)
        println("original=$originalBytes bytes thumb=$thumbBytes bytes")
        assertTrue("thumb should be smaller", thumbBytes in 1 until originalBytes)
    }

    @Test
    fun `real ad hosts are blocked and site assets are not`() {
        assertEquals(BlockKind.AD, AdBlockEngine.classify("https://js.onclckmn.com/pop.js"))
        assertEquals(BlockKind.AD, AdBlockEngine.classify("https://worker.rapidfire.cc/s.js"))
        assertEquals(BlockKind.TRACKER, AdBlockEngine.classify("https://www.googletagmanager.com/gtag/js"))
        assertEquals(null, AdBlockEngine.classify("https://kir2kos.net/gallery/Organized_Gallery/Batch_1/a.jpg"))
        assertEquals(null, AdBlockEngine.classify("https://dl.bokon.to/x/play_720p.mp4"))
    }

    private fun fetchBytes(url: String): Int {
        val request = Request.Builder().url(url).header("User-Agent", Net.UA).get().build()
        return Net.client.newCall(request).execute().use { response ->
            assertEquals(200, response.code)
            response.body?.bytes()?.size ?: 0
        }
    }
}
