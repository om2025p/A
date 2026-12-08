package ir.imana.messenger.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpamDetectorTest {

    private val realAd = """
        اُتایم پُرتخفیف اُکالا شروع شده!
        تا ۴۵٪ تخفیف نوشابه، رب، پنیر، کره و ماست
        تا ۴۰٪ تخفیف تن‌ماهی، چای و نواربهداشتی
        با ارسال همیشه رایگان:
        https://l.okl.am/NpCDeb
        لغو۱۱
    """.trimIndent()

    @Test
    fun `the real oklam ad is spam`() {
        assertEquals(
            SpamDetector.Verdict.SPAM,
            SpamDetector.classify(realAd, SpamDetector.DEFAULT_PROTECTED),
        )
    }

    @Test
    fun `all common opt out writings are detected`() {
        listOf("لغو۱۱", "لغو 11#", "لغو11", "لغو ۱۱ ", "لغو 11", "لغو #11", "۱۱# لغو").forEach {
            assertTrue("missed: $it", SpamDetector.hasOptOut(it))
        }
    }

    @Test
    fun `opt out needs the word laghv`() {
        assertFalse(SpamDetector.hasOptOut("۱۱#"))
        assertFalse(SpamDetector.hasOptOut("لغو"))
        assertFalse(SpamDetector.hasOptOut("کد 11 را بفرستید"))
    }

    @Test
    fun `other numbers are not opt out`() {
        assertFalse(SpamDetector.hasOptOut("لغو ۱۱۰"))
        assertFalse(SpamDetector.hasOptOut("لغو 211"))
    }

    @Test
    fun `bank message with opt out is protected`() {
        val text = "بانک ملت: برداشت ۲۰۰٬۰۰۰ تومان. برای لغو 11# را بفرستید"
        assertEquals(
            SpamDetector.Verdict.PROTECTED,
            SpamDetector.classify(text, SpamDetector.DEFAULT_PROTECTED),
        )
    }

    @Test
    fun `custom protected keyword wins`() {
        val text = "فروشگاه من: تخفیف ویژه لغو 11#"
        assertEquals(
            SpamDetector.Verdict.PROTECTED,
            SpamDetector.classify(text, listOf("فروشگاه من")),
        )
    }

    @Test
    fun `custom spam keyword blocks even without opt out`() {
        val text = "جشنوارهٔ فروش ویژه فقط امروز"
        assertEquals(
            SpamDetector.Verdict.SPAM,
            SpamDetector.classify(text, SpamDetector.DEFAULT_PROTECTED, listOf("فروش ویژه")),
        )
    }

    @Test
    fun `normal message is untouched`() {
        assertEquals(
            SpamDetector.Verdict.NONE,
            SpamDetector.classify("سلام، فردا می‌بینمت", SpamDetector.DEFAULT_PROTECTED),
        )
    }

    @Test
    fun `persian digits are normalized`() {
        assertEquals("11", SpamDetector.normalize("۱۱"))
        assertEquals("bank 2", SpamDetector.normalize("BANK ۲"))
    }

    @Test
    fun `snippet is capped`() {
        val long = "x".repeat(200)
        assertTrue(SpamDetector.snippet(long, 20).length <= 21)
    }
}
