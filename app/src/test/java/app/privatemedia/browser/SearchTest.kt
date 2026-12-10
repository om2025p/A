package app.privatemedia.browser

import app.privatemedia.browser.core.SearchMatch
import app.privatemedia.browser.core.SearchParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {

    private fun match(query: String, text: String, starred: Boolean = false, saved: Boolean = false, hd: Boolean = false, seconds: Int? = null): Boolean =
        SearchMatch.matches(SearchParser.parse(query), text, starred, saved, hd, seconds)

    @Test
    fun emptyQueryMatchesEverything() {
        assertTrue(SearchParser.parse("   ").isEmpty)
        assertTrue(match("", "هر چیزی"))
    }

    @Test
    fun arabicLetterVariantsFold() {
        assertEquals("عکس", SearchParser.normalize("عكس"))
        assertEquals("ایران", SearchParser.normalize("ايران"))
        assertTrue(match("عكس", "آلبوم عکس خصوصی"))
    }

    @Test
    fun allTermsMustMatch() {
        assertTrue(match("عکس آلبوم", "آلبوم عکس"))
        assertFalse(match("عکس ویدیو", "آلبوم عکس"))
    }

    @Test
    fun quotedPhraseAndNegation() {
        assertTrue(match("\"آلبوم عکس\"", "آلبوم عکس امروز"))
        assertFalse(match("-خصوصی", "آلبوم خصوصی"))
        assertTrue(match("آلبوم -خصوصی", "آلبوم عمومی"))
    }

    @Test
    fun flagsFilterByListAndQuality() {
        assertFalse(match("star:", "x", starred = false))
        assertTrue(match("star:", "x", starred = true))
        assertFalse(match("saved:", "x", saved = false))
        assertTrue(match("saved:", "x", saved = true))
        assertTrue(match("hd:", "x", hd = true))
        assertFalse(match("hd:", "x", hd = false))
    }

    @Test
    fun durationRangeFiltersSeconds() {
        assertTrue(match("dur:>180", "x", seconds = 240))
        assertFalse(match("dur:>180", "x", seconds = 60))
        assertTrue(match("dur:<60", "x", seconds = 30))
        assertFalse(match("dur:<60", "x", seconds = 90))
        assertTrue(match("dur:>1m", "x", seconds = 120))
        assertFalse(match("dur:>1m", "x", seconds = null))
    }

    @Test
    fun durationLabelParsing() {
        assertEquals(754, SearchMatch.durationSeconds("12:34"))
        assertEquals(3723, SearchMatch.durationSeconds("1:02:03"))
        assertNull(SearchMatch.durationSeconds("HD"))
        assertNull(SearchMatch.durationSeconds(""))
    }

    @Test
    fun fileNamesAreDecodedAndSplit() {
        val url = "https://kir2kos.net/gallery/Organized_Gallery/Batch_185/%D8%B9%DA%A9%D8%B3-%D8%B3%DA%A9%D8%B3%DB%8C%20(2577).jpg"
        val haystack = SearchMatch.humanize(url)

        assertTrue(haystack.contains("عکس"))
        assertTrue(match("عکس سکسی", haystack))
        assertTrue(match("2577", haystack))
    }

    @Test
    fun persianDigitsInQueryMatchLatinDigits() {
        assertTrue(match("۱۰۸۰", "کیفیت 1080p"))
    }
}
