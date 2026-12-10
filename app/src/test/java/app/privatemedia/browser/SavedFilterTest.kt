package app.privatemedia.browser

import app.privatemedia.browser.core.Favorite
import app.privatemedia.browser.core.FavoriteKind
import app.privatemedia.browser.core.Jalali
import app.privatemedia.browser.core.SavedFilter
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class SavedFilterTest {

    private val tz = TimeZone.getTimeZone("Asia/Tehran")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(tz).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }.timeInMillis

    private fun item(key: String, ts: Long) = Favorite(
        kind = FavoriteKind.Photo,
        key = key,
        mediaUrl = "https://example.test/$key.jpg",
        addedAt = ts,
    )

    private val a = item("a", at(2026, 12, 10, 14, 5))
    private val b = item("b", at(2026, 12, 10, 14, 45))
    private val c = item("c", at(2026, 12, 10, 21, 10))
    private val d = item("d", at(2026, 12, 9, 14, 30))

    private val items = listOf(a, b, c, d)

    @Test
    fun hourFilterKeepsOnlyThatHour() {
        val result = SavedFilter.apply(items, hour = 14, tz = tz)

        assertEquals(listOf("a", "b", "d"), result.map { it.key })
    }

    @Test
    fun dayAndHourFilterCombine() {
        val day = SavedFilter.day(a.addedAt, tz)

        val result = SavedFilter.apply(items, dayStart = day, hour = 14, tz = tz)

        assertEquals(listOf("a", "b"), result.map { it.key })
    }

    @Test
    fun daysAreNewestFirst() {
        val days = SavedFilter.days(items, tz)

        assertEquals(2, days.size)
        assertEquals(SavedFilter.day(c.addedAt, tz), days[0])
        assertEquals(SavedFilter.day(d.addedAt, tz), days[1])
    }

    @Test
    fun hoursFollowTheDayFilter() {
        val secondDay = SavedFilter.day(d.addedAt, tz)

        assertEquals(listOf(14), SavedFilter.hours(items, secondDay, tz))
        assertEquals(listOf(14, 21), SavedFilter.hours(items, null, tz))
    }

    @Test
    fun timeLabelIsPersianAndZeroPadded() {
        assertEquals("۱۴:۰۵", Jalali.timeLabel(a.addedAt, tz))
        assertEquals("۲۱:۱۰", Jalali.timeLabel(c.addedAt, tz))
    }
}
