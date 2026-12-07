package ir.imana.messenger.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchWordsTest {

    private val sample = "اگه میدونستم آخرش اینجوری میکنی با من قلم پام میشکوندم " +
        "وخونت نمیرفتم دست درد نکنه بابت همه چی متشکرم"

    @Test
    fun `substring inside a word is not a match`() {
        assertFalse(SearchWords.containsWord(sample, "کون"))
    }

    @Test
    fun `standalone word matches`() {
        assertTrue(SearchWords.containsWord("دیشب کون گفتم", "کون"))
        assertTrue(SearchWords.containsWord("کون", "کون"))
        assertTrue(SearchWords.containsWord("گفتم کون", "کون"))
    }

    @Test
    fun `punctuation acts as a boundary`() {
        assertTrue(SearchWords.containsWord("گفتم: کون، خوبی؟", "کون"))
        assertTrue(SearchWords.containsWord("«کون!»", "کون"))
    }

    @Test
    fun `half space acts as a boundary`() {
        assertTrue(SearchWords.containsWord("او می\u200Cشود", "می"))
        assertTrue(SearchWords.containsWord("او می\u200Cشود", "شود"))
        assertTrue(SearchWords.containsWord("او می\u200Cشود", "می\u200Cشود"))
    }

    @Test
    fun `query typed without half space still matches`() {
        assertTrue(SearchWords.containsWord("او می\u200Cشود", "میشود"))
    }

    @Test
    fun `joined word is not split by substring search`() {
        assertFalse(SearchWords.containsWord("میشود", "شود"))
        assertTrue(SearchWords.containsWord("میشود", "میشود"))
    }

    @Test
    fun `arabic letters and diacritics are normalized`() {
        assertTrue(SearchWords.containsWord("كتاب علي", "کتاب"))
        assertTrue(SearchWords.containsWord("كتاب علي", "علی"))
        assertTrue(SearchWords.containsWord("کِتاب خوب", "کتاب"))
    }

    @Test
    fun `multi word phrase needs both edges`() {
        assertTrue(SearchWords.containsWord("سلام دنیا و مردم", "سلام دنیا"))
        assertFalse(SearchWords.containsWord("سلامتی دنیا", "سلام دنیا"))
    }

    @Test
    fun `digits are words too`() {
        assertTrue(SearchWords.containsWord("کد 34 است", "34"))
        assertFalse(SearchWords.containsWord("کد 1234 است", "34"))
    }

    @Test
    fun `ranges point back to the raw text`() {
        val text = "سلام کون، خوبی"
        val range = SearchWords.wordRanges(text, "کون").single()
        assertEquals("کون", text.substring(range.first, range.last + 1))
    }

    @Test
    fun `ranges skip invalid occurrences`() {
        val text = "میشکوندم و کون"
        val ranges = SearchWords.wordRanges(text, "کون")
        assertEquals(1, ranges.size)
        assertEquals("کون", text.substring(ranges[0].first, ranges[0].last + 1))
    }

    @Test
    fun `empty query matches nothing`() {
        assertFalse(SearchWords.containsWord(sample, "   "))
        assertTrue(SearchWords.wordRanges(sample, "").isEmpty())
    }
}
