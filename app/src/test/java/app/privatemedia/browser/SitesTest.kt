package app.privatemedia.browser

import app.privatemedia.browser.core.Sites
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SitesTest {

    @Test
    fun normalizeAddsHttps() {
        assertEquals("https://luticlip.com", Sites.normalizeUrl("luticlip.com"))
        assertEquals("https://luticlip.com/x", Sites.normalizeUrl("  luticlip.com/x  "))
    }

    @Test
    fun normalizeKeepsExplicitScheme() {
        assertEquals("https://kir2kos.net/a/", Sites.normalizeUrl("https://kir2kos.net/a/"))
        assertEquals("http://example.com", Sites.normalizeUrl("http://example.com"))
    }

    @Test
    fun normalizeRejectsJunk() {
        assertNull(Sites.normalizeUrl(""))
        assertNull(Sites.normalizeUrl("   "))
        assertNull(Sites.normalizeUrl("not a url"))
        assertNull(Sites.normalizeUrl("localhost"))
        assertNull(Sites.normalizeUrl("https://"))
    }

    @Test
    fun hostMatchingIgnoresWwwAndSubdomains() {
        assertTrue(Sites.sameHost("https://www.kir2kos.net/a", "https://kir2kos.net/"))
        assertTrue(Sites.sameHost("https://cdn.kir2kos.net/a.jpg", "https://kir2kos.net/"))
        assertFalse(Sites.sameHost("https://luticlip.com/", "https://kir2kos.net/"))
        assertFalse(Sites.sameHost("bad", "https://kir2kos.net/"))
    }

    @Test
    fun hostIsLowercasedWithoutWww() {
        assertEquals("kir2kos.net", Sites.hostOf("https://WWW.Kir2Kos.net/x"))
        assertNull(Sites.hostOf("nonsense"))
    }
}
