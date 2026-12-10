package app.privatemedia.browser

import app.privatemedia.browser.core.Jalali
import app.privatemedia.browser.core.JalaliDate
import org.junit.Assert.assertEquals
import org.junit.Test

class JalaliTest {

    @Test
    fun nowruz2024() {
        assertEquals(JalaliDate(1403, 1, 1), Jalali.of(2024, 3, 20))
    }

    @Test
    fun nowruz2026() {
        assertEquals(JalaliDate(1405, 1, 1), Jalali.of(2026, 3, 21))
    }

    @Test
    fun midAzar2026() {
        assertEquals(JalaliDate(1405, 9, 19), Jalali.of(2026, 12, 10))
    }

    @Test
    fun newYear2025IsDey12() {
        assertEquals(JalaliDate(1403, 10, 12), Jalali.of(2025, 1, 1))
    }

    @Test
    fun persianDigits() {
        assertEquals("۱۴۰۵/۰۹/۱۹", Jalali.toPersianDigits("1405/09/19"))
    }
}
