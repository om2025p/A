package app.privatemedia.browser.core

import java.util.Calendar
import java.util.TimeZone

data class JalaliDate(val year: Int, val month: Int, val day: Int) {
    val monthName: String get() = JALALI_MONTHS[month - 1]
}

private val JALALI_MONTHS = listOf(
    "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
    "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
)

private val WEEKDAYS = mapOf(
    Calendar.SUNDAY to "یکشنبه",
    Calendar.MONDAY to "دوشنبه",
    Calendar.TUESDAY to "سه‌شنبه",
    Calendar.WEDNESDAY to "چهارشنبه",
    Calendar.THURSDAY to "پنجشنبه",
    Calendar.FRIDAY to "جمعه",
    Calendar.SATURDAY to "شنبه",
)

private val GREGORIAN_MONTH_DAYS = intArrayOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)

/**
 * Solar Hijri conversion without a third-party dependency, so it works on minSdk 24
 * where java.time is not available without desugaring.
 */
object Jalali {

    fun of(gy: Int, gm: Int, gd: Int): JalaliDate {
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 +
            gd + GREGORIAN_MONTH_DAYS.take(gm - 1).sum()
        var year = -1595 + 33 * (days / 12053)
        days %= 12053
        year += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            year += (days - 1) / 365
            days = (days - 1) % 365
        }
        return if (days < 186) {
            JalaliDate(year, 1 + days / 31, 1 + days % 31)
        } else {
            JalaliDate(year, 7 + (days - 186) / 30, 1 + (days - 186) % 30)
        }
    }

    fun of(millis: Long, tz: TimeZone = TimeZone.getDefault()): JalaliDate {
        val c = calendar(millis, tz)
        return of(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    fun dayStart(millis: Long, tz: TimeZone = TimeZone.getDefault()): Long {
        val c = calendar(millis, tz)
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun dayStartMinusDays(millis: Long, days: Int, tz: TimeZone = TimeZone.getDefault()): Long {
        val c = calendar(millis, tz)
        c.add(Calendar.DAY_OF_YEAR, -days)
        return dayStart(c.timeInMillis, tz)
    }

    fun weekday(millis: Long, tz: TimeZone = TimeZone.getDefault()): String =
        WEEKDAYS[calendar(millis, tz).get(Calendar.DAY_OF_WEEK)] ?: ""

    /** "امروز — پنجشنبه ۱۹ آذر ۱۴۰۵" for the current day, otherwise "شنبه ۱۹ آذر ۱۴۰۵". */
    fun dayLabel(
        millis: Long,
        now: Long = System.currentTimeMillis(),
        tz: TimeZone = TimeZone.getDefault(),
    ): String {
        val day = dayStart(millis, tz)
        val date = of(day, tz)
        val relative = when (day) {
            dayStart(now, tz) -> "امروز"
            dayStartMinusDays(now, 1, tz) -> "دیروز"
            else -> null
        }
        val absolute = "${weekday(day, tz)} ${toPersianDigits(date.day.toString())} " +
            "${date.monthName} ${toPersianDigits(date.year.toString())}"
        return if (relative != null) "$relative — $absolute" else absolute
    }

    /** "۱۴:۰۵" for a saved item, in the device time zone. */
    fun timeLabel(millis: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val c = calendar(millis, tz)
        val hh = c.get(Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
        val mm = c.get(Calendar.MINUTE).toString().padStart(2, '0')
        return toPersianDigits("$hh:$mm")
    }

    fun hourOf(millis: Long, tz: TimeZone = TimeZone.getDefault()): Int =
        calendar(millis, tz).get(Calendar.HOUR_OF_DAY)

    fun toPersianDigits(value: String): String = buildString {
        value.forEach { ch ->
            append(if (ch in '0'..'9') '۰' + (ch - '0') else ch)
        }
    }

    private fun calendar(millis: Long, tz: TimeZone): Calendar =
        Calendar.getInstance(tz).apply { timeInMillis = millis }
}
