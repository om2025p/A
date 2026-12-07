package ir.imana.messenger.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TimeFormat {

    private val locale = Locale("fa", "IR")

    private fun fmt(pattern: String) = SimpleDateFormat(pattern, locale)

    /** ساعت برای امروز، تاریخ برای بقیه. */
    fun conversationTime(millis: Long): String {
        if (millis <= 0) return ""
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = millis }
        return when {
            now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
                now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR) ->
                PhoneNumbers.toPersianDigits(fmt("HH:mm").format(Date(millis)))

            now.get(Calendar.YEAR) == then.get(Calendar.YEAR) ->
                PhoneNumbers.toPersianDigits(fmt("d MMM").format(Date(millis)))

            else -> PhoneNumbers.toPersianDigits(fmt("yyyy/M/d").format(Date(millis)))
        }
    }

    fun clock(millis: Long): String =
        PhoneNumbers.toPersianDigits(fmt("HH:mm").format(Date(millis)))

    fun fullDateTime(millis: Long): String =
        PhoneNumbers.toPersianDigits(fmt("yyyy/M/d - HH:mm").format(Date(millis)))

    fun dayLabel(millis: Long): String {
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = millis }
        val sameYear = now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
        val dayDiff = now.get(Calendar.DAY_OF_YEAR) - then.get(Calendar.DAY_OF_YEAR)
        return when {
            sameYear && dayDiff == 0 -> "امروز"
            sameYear && dayDiff == 1 -> "دیروز"
            sameYear -> PhoneNumbers.toPersianDigits(fmt("d MMMM").format(Date(millis)))
            else -> PhoneNumbers.toPersianDigits(fmt("d MMMM yyyy").format(Date(millis)))
        }
    }
}
