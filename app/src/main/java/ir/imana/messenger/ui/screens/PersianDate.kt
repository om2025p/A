package ir.imana.messenger.ui.screens

import java.time.Instant
import java.time.ZoneId

data class DateParts(val year: Int, val month: Int, val day: Int)

object PersianDate {

    private val MONTHS = arrayOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
    )

    fun parts(millis: Long): DateParts {
        val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
        return fromGregorian(date.year, date.monthValue, date.dayOfMonth)
    }

    /** تبدیل میلادی به هجری شمسی؛ ماه از صفر شروع می‌شود. */
    fun fromGregorian(gy: Int, gm: Int, gd: Int): DateParts {
        val monthDays = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) +
            ((gy2 + 399) / 400) + gd + monthDays[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + (days / 31)
            jd = 1 + (days % 31)
        } else {
            jm = 7 + ((days - 186) / 30)
            jd = 1 + ((days - 186) % 30)
        }
        return DateParts(jy, jm - 1, jd)
    }

    fun monthName(month: Int): String = MONTHS.getOrElse(month) { "" }

    fun today(): DateParts = parts(System.currentTimeMillis())

    fun yesterday(): DateParts = parts(System.currentTimeMillis() - 86_400_000L)
}
