package ir.imana.messenger.util

import ir.imana.messenger.ui.screens.PersianDate
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/** همه تاریخ‌های نمایشی شمسی هستند؛ ساعت‌ها ۲۴ساعته. */
object TimeFormat {

    private val clockFmt = SimpleDateFormat("HH:mm", Locale.US)

    private fun localDate(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

    private fun digits(value: Int): String = PhoneNumbers.toPersianDigits(value.toString())

    fun clock(millis: Long): String =
        PhoneNumbers.toPersianDigits(clockFmt.format(Date(millis)))

    /** تاریخ شمسی به شکل «۱۲ مهر» یا «۱۲ مهر ۱۴۰۲». */
    fun jalaliDay(millis: Long, withYear: Boolean): String {
        val parts = PersianDate.parts(millis)
        val day = digits(parts.day)
        val month = PersianDate.monthName(parts.month)
        return if (withYear) "$day $month ${digits(parts.year)}" else "$day $month"
    }

    /** تاریخ شمسی عددی: «۱۴۰۲/۷/۱۲». */
    fun jalaliNumeric(millis: Long): String {
        val parts = PersianDate.parts(millis)
        return digits(parts.year) + "/" + digits(parts.month + 1) + "/" + digits(parts.day)
    }

    /** ساعت برای امروز، تاریخ برای بقیه. */
    fun conversationTime(millis: Long): String {
        if (millis <= 0) return ""
        val today = localDate(System.currentTimeMillis())
        val then = localDate(millis)
        if (today == then) return clock(millis)

        val parts = PersianDate.parts(millis)
        val todayParts = PersianDate.parts(System.currentTimeMillis())
        return if (parts.year == todayParts.year) {
            jalaliDay(millis, withYear = false)
        } else {
            jalaliNumeric(millis)
        }
    }

    fun fullDateTime(millis: Long): String = jalaliNumeric(millis) + " - " + clock(millis)

    fun dayLabel(millis: Long): String {
        val today = localDate(System.currentTimeMillis())
        val then = localDate(millis)
        val diff = today.toEpochDay() - then.toEpochDay()
        if (diff == 0L) return "امروز"
        if (diff == 1L) return "دیروز"

        val parts = PersianDate.parts(millis)
        val todayParts = PersianDate.parts(System.currentTimeMillis())
        return jalaliDay(millis, withYear = parts.year != todayParts.year)
    }
}
