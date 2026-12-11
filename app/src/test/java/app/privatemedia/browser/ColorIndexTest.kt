package app.privatemedia.browser

import app.privatemedia.browser.core.ColorBucket
import app.privatemedia.browser.core.ColorIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorIndexTest {

    @Test
    fun hueBucketsCoverTheWheel() {
        assertEquals(ColorBucket.RED, ColorIndex.classifyHue(0f, 0.6f))
        assertEquals(ColorBucket.RED, ColorIndex.classifyHue(350f, 0.6f))
        assertEquals(ColorBucket.ORANGE, ColorIndex.classifyHue(25f, 0.6f))
        assertEquals(ColorBucket.YELLOW, ColorIndex.classifyHue(55f, 0.6f))
        assertEquals(ColorBucket.GREEN, ColorIndex.classifyHue(120f, 0.6f))
        assertEquals(ColorBucket.CYAN, ColorIndex.classifyHue(185f, 0.6f))
        assertEquals(ColorBucket.BLUE, ColorIndex.classifyHue(220f, 0.6f))
        assertEquals(ColorBucket.PURPLE, ColorIndex.classifyHue(275f, 0.6f))
        assertEquals(ColorBucket.PINK, ColorIndex.classifyHue(310f, 0.6f))
    }

    @Test
    fun mutedOrangeIsBrown() {
        assertEquals(ColorBucket.BROWN, ColorIndex.classifyHue(25f, 0.1f))
    }

    @Test
    fun colorNamesParseInBothLanguages() {
        assertEquals(ColorBucket.RED, ColorBucket.parse("قرمز"))
        assertEquals(ColorBucket.RED, ColorBucket.parse("red"))
        assertEquals(ColorBucket.GRAY, ColorBucket.parse("خاکستری"))
        assertEquals(null, ColorBucket.parse("بنفشی"))
    }

    @Test
    fun cacheKeysKeepPhotosAndVideosApart() {
        assertEquals("p1022404", ColorIndex.photoKey(1022404L))
        assertEquals("vhttps://kir2kos.net/video/1/", ColorIndex.videoKey("https://kir2kos.net/video/1/"))
        assertTrue(ColorIndex.photoKey(7L) != ColorIndex.videoKey("7"))
    }

    @Test
    fun thumbUrlUsesTheImageCdnAndKeepsEscapes() {
        val plain = ColorIndex.thumbUrl("https://kir2kos.net/gallery/Batch_75/photo_75_139.jpg")
        assertEquals("https://i0.wp.com/kir2kos.net/gallery/Batch_75/photo_75_139.jpg?resize=120,120", plain)

        val persian = ColorIndex.thumbUrl(
            "https://kir2kos.net/gallery/Batch_186/%D8%B9%DA%A9%D8%B3%20(2581).jpg"
        )
        assertTrue(persian.startsWith("https://i0.wp.com/kir2kos.net/gallery/Batch_186/"))
        assertTrue(persian.contains("%D8%B9%DA%A9%D8%B3%20(2581).jpg"))
        assertTrue(persian.endsWith("?resize=120,120"))
    }
}
