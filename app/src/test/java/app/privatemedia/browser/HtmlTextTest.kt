package app.privatemedia.browser

import app.privatemedia.browser.core.HtmlText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlTextTest {

    @Test
    fun `html is stripped and entities decoded`() {
        assertEquals("سکس ایرانی ۰:۴۰", HtmlText.stripHtml("<span class=\"k2k-time\">سکس ایرانی</span> &#1776;:&#1780;&#1776;"))
        assertEquals("a & b", HtmlText.stripHtml("a &amp; b"))
    }

    @Test
    fun `iso duration is parsed`() {
        assertEquals(40, HtmlText.isoDurationSeconds("PT40S"))
        assertEquals(62, HtmlText.isoDurationSeconds("PT1M2S"))
        assertEquals(3723, HtmlText.isoDurationSeconds("PT1H2M3S"))
        assertEquals(0, HtmlText.isoDurationSeconds(null))
    }

    @Test
    fun `video metadata is read from json ld`() {
        val html = """
            <html><head>
            <script type="application/ld+json">{"@context":"https://schema.org","@type":"VideoObject","name":"t","duration":"PT1M2S","contentUrl":"https://dl.bokon.to/abc123/play_1280p.mp4","thumbnailUrl":["https://kir2kos.net/x.jpg"]}</script>
            </head><body></body></html>
        """.trimIndent()
        val meta = HtmlText.videoMeta(html, "https://kir2kos.net/video/iranian-video-1152208/")
        assertNotNull(meta)
        assertEquals("https://dl.bokon.to/abc123/play_1280p.mp4", meta!!.streamUrl)
        assertEquals("https://kir2kos.net/x.jpg", meta.poster)
        assertEquals(62, meta.durationSeconds)
    }

    @Test
    fun `video tag is used as fallback`() {
        val html = """<video id="bokon-main-video-1" poster="https://kir2kos.net/p.jpg" src="https://dl.bokon.to/abc123/play_1280p.mp4"></video>"""
        val meta = HtmlText.videoMeta(html, "https://kir2kos.net/video/iranian-video-1/")
        assertNotNull(meta)
        assertEquals("https://dl.bokon.to/abc123/play_1280p.mp4", meta!!.streamUrl)
    }

    @Test
    fun `quality variants of the same asset are collected`() {
        val html = """
            <video id="bokon-main-video-1" src="https://dl.bokon.to/abc123/play_1280p.mp4"></video>
            <script>var a="https://dl.bokon.to/abc123/play_720p.mp4";var b="https://dl.bokon.to/abc123/play_480p.mp4";var c="https://dl.bokon.to/zzz999/play_240p.mp4";</script>
        """.trimIndent()
        val meta = HtmlText.videoMeta(html, "https://kir2kos.net/video/iranian-video-1/")
        assertNotNull(meta)
        val heights = meta!!.qualities.map { it.first }
        assertTrue(heights.containsAll(listOf(1280, 720, 480)))
        assertTrue(!heights.contains(240))
    }

    @Test
    fun readsPlainHtml5VideoSource() {
        val html = """
            <html><body>
            <video class="video-js" controls poster="https://luticlip.com/p.jpg">
              <source src="https://cdn.example.com/clip.mp4" type="video/mp4" />
            </video>
            </body></html>
        """.trimIndent()

        val meta = HtmlText.videoMeta(html, "https://luticlip.com/post/")

        assertEquals("https://cdn.example.com/clip.mp4", meta?.streamUrl)
        assertEquals("https://luticlip.com/p.jpg", meta?.poster)
    }
}
