package app.privatemedia.browser

import app.privatemedia.browser.core.AdBlockEngine
import app.privatemedia.browser.core.BlockKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AdBlockEngineTest {

    @Before
    fun setUp() {
        AdBlockEngine.load(
            adsText = """
                juicyads.com
                onclckmn.com
                rapidfire.cc
                acscdn.com
                holaraphraus.com
            """.trimIndent(),
            trackersText = """
                googletagmanager.com
                statcounter.com
            """.trimIndent(),
        )
    }

    @Test
    fun `site hosts are never blocked`() {
        assertNull(AdBlockEngine.classify("https://kir2kos.net/gallery/Organized_Gallery/x.jpg"))
        assertNull(AdBlockEngine.classify("https://kir2kos.net/wp-content/uploads/2026/11/thumb.jpg"))
        assertNull(AdBlockEngine.classify("https://dl.bokon.to/abc/play_1280p.mp4"))
        assertNull(AdBlockEngine.classify("https://cdnjs.cloudflare.com/ajax/libs/font-awesome/x.css"))
    }

    @Test
    fun `ad hosts and subdomains are blocked`() {
        assertEquals(BlockKind.AD, AdBlockEngine.classify("https://js.juicyads.com/juicy.js"))
        assertEquals(BlockKind.AD, AdBlockEngine.classify("https://worker.rapidfire.cc/s.js"))
        assertEquals(BlockKind.AD, AdBlockEngine.classify("https://30474.holaraphraus.com/x"))
        assertEquals(BlockKind.AD, AdBlockEngine.classify("https://js.onclckmn.com/pop.js"))
    }

    @Test
    fun `trackers are classified separately`() {
        assertEquals(BlockKind.TRACKER, AdBlockEngine.classify("https://www.googletagmanager.com/gtag/js"))
        assertEquals(BlockKind.TRACKER, AdBlockEngine.classify("https://c.statcounter.com/counter.php"))
    }

    @Test
    fun `unrelated third parties are not blocked`() {
        assertNull(AdBlockEngine.classify("https://example.com/image.jpg"))
        assertNull(AdBlockEngine.classify("https://cdn.easysitelabs.my/file.css"))
    }

    @Test
    fun `lookalike suffix is not treated as a match`() {
        assertNull(AdBlockEngine.classify("https://notjuicyads.com/x.js"))
        assertNull(AdBlockEngine.classify("https://juicyads.com.evil.example/x.js"))
    }

    @Test
    fun `allowlist check is host based`() {
        assertTrue(AdBlockEngine.isAllowlisted("kir2kos.net"))
        assertTrue(AdBlockEngine.isAllowlisted("www.kir2kos.net"))
        assertFalse(AdBlockEngine.isAllowlisted("evil.example"))
    }
}
