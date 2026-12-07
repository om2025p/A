package ir.imana.messenger.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GsmUtilsTest {

    @Test
    fun english160CharsIsSingleGsm7Segment() {
        val text = "a".repeat(160)
        val result = GsmUtils.analyze(text)
        assertEquals(GsmUtils.Encoding.GSM7, result.encoding)
        assertEquals(1, result.count)
        assertEquals(0, result.remainingInLastSegment)
    }

    @Test
    fun english161CharsBecomesTwoSegments() {
        val result = GsmUtils.analyze("a".repeat(161))
        assertEquals(2, result.count)
        assertEquals(153, result.perSegment)
        assertEquals(8, result.usedInLastSegment)
    }

    @Test
    fun persian70CharsIsSingleUcs2Segment() {
        val result = GsmUtils.analyze("س".repeat(70))
        assertEquals(GsmUtils.Encoding.UCS2, result.encoding)
        assertEquals(1, result.count)
        assertEquals(70, result.perSegment)
    }

    @Test
    fun persian71CharsBecomesTwoSegments() {
        val result = GsmUtils.analyze("س".repeat(71))
        assertEquals(2, result.count)
        assertEquals(67, result.perSegment)
        assertEquals(4, result.usedInLastSegment)
        assertEquals(63, result.remainingInLastSegment)
    }

    @Test
    fun persian134CharsStillTwoSegments() {
        assertEquals(2, GsmUtils.analyze("س".repeat(134)).count)
    }

    @Test
    fun persian135CharsBecomesThreeSegments() {
        assertEquals(3, GsmUtils.analyze("س".repeat(135)).count)
    }

    @Test
    fun extensionCharactersCountAsTwoSeptets() {
        val single = GsmUtils.analyze("€".repeat(80))
        assertEquals(GsmUtils.Encoding.GSM7, single.encoding)
        assertEquals(80, single.length)
        assertEquals(1, single.count)
        assertEquals(160, single.usedInLastSegment)

        val multi = GsmUtils.analyze("€".repeat(81))
        assertEquals(2, multi.count)
        assertEquals(9, multi.usedInLastSegment)
    }

    @Test
    fun mixedPersianAndLatinFallsBackToUcs2() {
        val result = GsmUtils.analyze("سلام imana")
        assertEquals(GsmUtils.Encoding.UCS2, result.encoding)
        assertEquals(1, result.count)
    }

    @Test
    fun emptyTextIsOneSegment() {
        val result = GsmUtils.analyze("")
        assertEquals(1, result.count)
        assertFalse(result.isMultipart)
    }

    @Test
    fun longPersianParagraphCountsCorrectly() {
        val text = "سلام، امروز جلسه ساعت ۱۰ صبح برگزار می‌شود، لطفاً فایل گزارش را قبل از جلسه برای من ارسال کنید."
        val result = GsmUtils.analyze(text)
        assertEquals(GsmUtils.Encoding.UCS2, result.encoding)
        assertTrue(result.isMultipart)
        assertEquals(2, result.count)
        assertEquals(95, result.length)
    }

    @Test
    fun persian150CharsBecomesThreeSegments() {
        assertEquals(3, GsmUtils.analyze("س".repeat(150)).count)
    }

    @Test
    fun segmentCountHelperMatchesAnalyze() {
        val text = "x".repeat(500)
        assertEquals(GsmUtils.analyze(text).count, GsmUtils.segmentCount(text))
    }
}
