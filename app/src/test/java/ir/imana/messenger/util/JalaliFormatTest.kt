package ir.imana.messenger.util

import ir.imana.messenger.ui.screens.PersianDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JalaliFormatTest {

    @Test
    fun `gregorian nowruz converts to first of farvardin`() {
        assertEquals(1403, PersianDate.fromGregorian(2024, 3, 20).year)
        assertEquals(0, PersianDate.fromGregorian(2024, 3, 20).month)
        assertEquals(1, PersianDate.fromGregorian(2024, 3, 20).day)

        assertEquals(1400, PersianDate.fromGregorian(2021, 3, 21).year)
        assertEquals(0, PersianDate.fromGregorian(2021, 3, 21).month)
        assertEquals(1, PersianDate.fromGregorian(2021, 3, 21).day)

        assertEquals(1395, PersianDate.fromGregorian(2016, 3, 20).year)
        assertEquals(1, PersianDate.fromGregorian(2016, 3, 20).day)
    }

    @Test
    fun `regular date converts to expected jalali day`() {
        val parts = PersianDate.fromGregorian(2023, 10, 4)
        assertEquals(1402, parts.year)
        assertEquals(6, parts.month)
        assertEquals(12, parts.day)
        assertEquals("مهر", PersianDate.monthName(parts.month))
    }

    @Test
    fun `numeric date is jalali and uses persian digits`() {
        val text = TimeFormat.fullDateTime(1_696_400_000_000L)
        assertTrue("was: $text", text.matches(Regex("^[۰-۹]+/[۰-۹]+/[۰-۹]+ - [۰-۹]{2}:[۰-۹]{2}$")))
        assertTrue("year must be jalali, was: $text", text.startsWith("۱۴۰۲"))
    }

    @Test
    fun `today label stays plain text`() {
        assertEquals("امروز", TimeFormat.dayLabel(System.currentTimeMillis()))
    }

    @Test
    fun `notification numbers use english digits`() {
        assertEquals("09123456789", PhoneNumbers.toEnglishDigits("۰۹۱۲۳۴۵۶۷۸۹"))
    }
}
