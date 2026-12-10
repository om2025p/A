package app.privatemedia.browser

import app.privatemedia.browser.gallery.WordPressApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordPressApiTest {

    private val base = "https://luticlip.com/"

    private val html = """
        <main>
        <article data-video-id="video_2" data-main-thumb="https://luticlip.com/content/uploads/2026/12/one.jpg" class="loop-video thumb-block video-preview-item post-57096" data-post-id="57096">
            <a href="https://luticlip.com/post-one/" title="عنوان &amp; یک">
                <div class="post-thumbnail">
                    <div class="post-thumbnail-container"><img class="video-main-thumb" src="https://luticlip.com/content/uploads/2026/12/one.jpg" alt="x"></div>
                    <span class="hd-video">HD</span>
                    <span class="duration"><i class="fa fa-clock-o"></i>03:25</span>
                </div>
                <header class="entry-header"><span>عنوان &amp; یک</span></header>
            </a>
        </article>
        <article class="loop-video thumb-block video-preview-item post-57094" data-post-id="57094">
            <a href="/post-two/">
                <div class="post-thumbnail">
                    <div class="post-thumbnail-container"><img src="/content/uploads/2026/12/two.jpg"></div>
                    <span class="duration"> 01:02 </span>
                </div>
                <header class="entry-header"><span>دوم</span></header>
            </a>
        </article>
        <article class="post type-post" data-post-id="1"><a href="/blog/">مطلب</a></article>
        </main>
    """.trimIndent()

    @Test
    fun parsesCardsFromArchiveMarkup() {
        val cards = WordPressApi.parseCards(html, base)

        assertEquals(2, cards.size)
        val first = cards[0]
        assertEquals(57096L, first.postId)
        assertEquals("https://luticlip.com/post-one/", first.postUrl)
        assertEquals("عنوان & یک", first.title)
        assertEquals("https://luticlip.com/content/uploads/2026/12/one.jpg", first.thumb)
        assertEquals("03:25", first.duration)
        assertEquals("HD", first.quality)

        val second = cards[1]
        assertEquals("https://luticlip.com/post-two/", second.postUrl)
        assertEquals("https://luticlip.com/content/uploads/2026/12/two.jpg", second.thumb)
        assertEquals("01:02", second.duration)
        assertEquals("", second.quality)
    }

    @Test
    fun archiveUrlPaginatesWordPressStyle() {
        assertEquals("https://luticlip.com/", WordPressApi.archiveUrl("https://luticlip.com/", 1))
        assertEquals("https://luticlip.com/page/3/", WordPressApi.archiveUrl("https://luticlip.com", 3))
    }

    @Test
    fun emptyMarkupYieldsNothing() {
        assertTrue(WordPressApi.parseCards("<html><body>nothing</body></html>", base).isEmpty())
    }
}
