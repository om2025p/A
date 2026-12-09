package app.privatemedia.browser

import app.privatemedia.browser.core.MediaUrlRewriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaUrlRewriterTest {

    @Test
    fun `relative urls are resolved against the site`() {
        assertEquals(
            "https://kir2kos.net/gallery/Organized_Gallery/Batch_1/a.jpg",
            MediaUrlRewriter.absolute("https://kir2kos.net/iranian-sexy-images-gallery/", "/gallery/Organized_Gallery/Batch_1/a.jpg"),
        )
    }

    @Test
    fun `thumbnails are rewritten through the site cdn`() {
        val out = MediaUrlRewriter.thumb("https://kir2kos.net/gallery/Organized_Gallery/Batch_1/a.jpg", 360)
        assertEquals(
            "https://kir2kos.net/cdn-cgi/image/width=360,quality=70/gallery/Organized_Gallery/Batch_1/a.jpg",
            out,
        )
    }

    @Test
    fun `encoded paths are not double encoded`() {
        val out = MediaUrlRewriter.thumb("https://kir2kos.net/gallery/x/%D8%B9%DA%A9%D8%B3%20(1).jpg", 240)
        assertTrue(out.startsWith("https://kir2kos.net/cdn-cgi/image/width=240,quality=70/gallery/x/"))
        assertFalse(out.contains("%2520"))
    }

    @Test
    fun `already rewritten urls are left alone`() {
        val url = "https://kir2kos.net/cdn-cgi/image/width=360,quality=70/gallery/a.jpg"
        assertEquals(url, MediaUrlRewriter.thumb(url, 240))
    }

    @Test
    fun `foreign hosts are never rewritten`() {
        val url = "https://dl.bokon.to/abc/play_1280p.mp4"
        assertEquals(url, MediaUrlRewriter.thumb(url, 240))
    }

    @Test
    fun `original strips the resize segment`() {
        assertEquals(
            "https://kir2kos.net/gallery/a.jpg",
            MediaUrlRewriter.original("https://kir2kos.net/cdn-cgi/image/width=360,quality=70/gallery/a.jpg"),
        )
    }
}
