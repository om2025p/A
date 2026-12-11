package app.privatemedia.browser

import app.privatemedia.browser.core.ColorBucket
import app.privatemedia.browser.core.SearchMatch
import app.privatemedia.browser.core.SearchParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {

    private fun match(
        query: String,
        text: String,
        starred: Boolean = false,
        saved: Boolean = false,
        hd: Boolean = false,
        seconds: Int? = null,
        likes: Int? = null,
        views: Int? = null,
        quality: String = "",
    ): Boolean = SearchMatch.matches(
        query = SearchParser.parse(query),
        haystack = text,
        starred = starred,
        saved = saved,
        hd = hd,
        durationSec = seconds,
        likes = likes,
        views = views,
        quality = quality,
    )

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
    fun countersParseSuffixesAndPersianDigits() {
        assertEquals(1000, SearchParser.count(">1000"))
        assertEquals(4900, SearchParser.count("۴.۹K"))
        assertEquals(1200000, SearchParser.count("1.2M"))
        assertEquals(3500, SearchParser.count("۳٫۵ هزار"))
        assertNull(SearchParser.count("abc"))
    }

    @Test
    fun likesAndViewsFilters() {
        assertTrue(match("likes:>100", "x", likes = 549))
        assertFalse(match("likes:>100", "x", likes = 20))
        assertFalse(match("likes:>100", "x", likes = null))
        assertTrue(match("views:>1000", "x", views = 4900))
        assertFalse(match("views:>1000", "x", views = 300))
    }

    @Test
    fun scoreRewardsPhraseAndRepeats() {
        val query = SearchParser.parse("ایرانی")
        val phrase = SearchMatch.score("عکس ایرانی", query)
        val repeat = SearchMatch.score("ایرانی ایرانی ایرانی", query)
        val none = SearchMatch.score("چیز دیگر", query)

        assertEquals(0, none)
        assertTrue(phrase > 0)
        assertTrue(repeat > phrase)
    }

    @Test
    fun colorTokensParse() {
        assertEquals(ColorBucket.RED, SearchParser.parse("color:قرمز").color)
        assertEquals(ColorBucket.BLUE, SearchParser.parse("color:آبی").color)
        assertEquals(ColorBucket.BLACK, SearchParser.parse("رنگ:سیاه").color)
        assertEquals(null, SearchParser.parse("color:نامعلوم").color)
        assertFalse(SearchParser.parse("color:قرمز").isEmpty)
    }

    @Test
    fun qualityTokensParseAndMatch() {
        val query = SearchParser.parse("quality:hd,fhd")
        assertEquals(setOf("hd", "fhd"), query.qualities)
        assertTrue(match("quality:hd", "x", quality = "HD"))
        assertTrue(match("quality:fhd", "x", quality = "FHD"))
        assertFalse(match("quality:4k", "x", quality = "FHD"))
        assertFalse(match("quality:hd", "x", quality = ""))
    }

    @Test
    fun durationRangeCombinesWithWords() {
        val query = SearchParser.parse("ایرانی dur:>3m")
        assertEquals(listOf("ایرانی"), query.terms)
        assertEquals(180, query.minDurationSec)
        assertTrue(match("dur:<60", "x", seconds = 45))
        assertFalse(match("dur:<60", "x", seconds = 75))
    }

    @Test
    fun persianDurationDigitsParse() {
        assertEquals(87, SearchMatch.durationSeconds("۱:۲۷"))
        assertEquals(15, SearchMatch.durationSeconds("۰:۱۵"))
    }

    @Test
    fun persianDigitsInQueryMatchLatinDigits() {
        assertTrue(match("۱۰۸۰", "کیفیت 1080p"))
    }
}
