package app.privatemedia.browser.core

import java.util.TimeZone

/** Day and hour filtering for the saved lists, kept pure so it can be unit tested. */
object SavedFilter {

    fun hour(ts: Long, tz: TimeZone = TimeZone.getDefault()): Int = Jalali.hourOf(ts, tz)

    fun day(ts: Long, tz: TimeZone = TimeZone.getDefault()): Long = Jalali.dayStart(ts, tz)

    /** Days that actually contain items, newest first. */
    fun days(items: List<Favorite>, tz: TimeZone = TimeZone.getDefault()): List<Long> =
        items.map { day(it.addedAt, tz) }.distinct().sortedDescending()

    /** Hours of the day that contain items after the day filter, earliest first. */
    fun hours(items: List<Favorite>, dayStart: Long?, tz: TimeZone = TimeZone.getDefault()): List<Int> =
        items.filter { dayStart == null || day(it.addedAt, tz) == dayStart }
            .map { hour(it.addedAt, tz) }
            .distinct()
            .sorted()

    fun apply(
        items: List<Favorite>,
        dayStart: Long? = null,
        hour: Int? = null,
        tz: TimeZone = TimeZone.getDefault(),
    ): List<Favorite> = items.filter { item ->
        val ts = item.addedAt
        (dayStart == null || day(ts, tz) == dayStart) && (hour == null || hour(ts, tz) == hour)
    }
}
