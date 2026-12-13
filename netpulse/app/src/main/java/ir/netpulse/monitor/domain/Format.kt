package ir.netpulse.monitor.domain

import java.time.Instant
import java.time.ZoneId
import java.util.Locale

object Format {

    private val faLocale = Locale("fa")

    fun fa(value: Number): String {
        val s = when (value) {
            is Double -> if (value % 1.0 == 0.0) value.toLong().toString() else String.format(faLocale, "%.1f", value)
            else -> value.toString()
        }
        return toPersianDigits(groupThousands(s))
    }

    fun bytes(value: Long): String {
        val kb = 1024.0
        val mb = kb * 1024
        val gb = mb * 1024
        val tb = gb * 1024
        return when {
            value >= tb -> "${fa(round(value / tb))} ترابایت"
            value >= gb -> "${fa(round(value / gb))} گیگابایت"
            value >= mb -> "${fa(round(value / mb))} مگابایت"
            value >= kb -> "${fa(round(value / kb))} کیلوبایت"
            else -> "${fa(value)} بایت"
        }
    }

    fun bytesShort(value: Long): String {
        val mb = 1024.0 * 1024
        val gb = mb * 1024
        return if (value >= gb) "${fa(round(value / gb))}G" else "${fa(round(value / mb))}M"
    }

    fun percent(ratio: Double): String = "${fa(round(ratio * 100))}٪"

    fun hours(h: Double): String = when {
        h.isNaN() || h.isInfinite() -> "—"
        h >= 24 -> "${fa(round(h / 24))} روز"
        h >= 1 -> "${fa(round(h))} ساعت"
        else -> "${fa(round(h * 60))} دقیقه"
    }

    fun date(ts: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val d = Instant.ofEpochMilli(ts).atZone(zone).toLocalDate()
        val j = Jalali.of(d.year, d.monthValue, d.dayOfMonth)
        return "${fa(j.day)} ${j.monthName} ${fa(j.year)}"
    }

    fun dateTime(ts: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochMilli(ts).atZone(zone).toLocalTime()
        return "${date(ts, zone)} · ${fa(t.hour)}:${toPersianDigits(String.format(Locale.US, "%02d", t.minute))}"
    }

    private fun round(v: Double): Double = Math.round(v * 10) / 10.0

    private fun groupThousands(s: String): String {
        val parts = s.split(".")
        val intPart = parts[0]
        val negative = intPart.startsWith("-")
        val digits = if (negative) intPart.drop(1) else intPart
        val grouped = digits.reversed().chunked(3).joinToString("٬").reversed()
        val sign = if (negative) "−" else ""
        return sign + grouped + if (parts.size > 1) ".${parts[1]}" else ""
    }

    fun toPersianDigits(s: String): String = buildString {
        for (c in s) append(if (c in '0'..'9') '۰' + (c - '0') else c)
    }
}

data class JalaliDate(val year: Int, val day: Int, val month: Int) {
    val monthName: String get() = monthNames[month - 1]
    companion object {
        private val monthNames = listOf(
            "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
            "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
        )
    }
}

object Jalali {
    fun of(gy: Int, gm: Int, gd: Int): JalaliDate {
        val gDaysInMonth = intArrayOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
        val jDaysInMonth = intArrayOf(31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29)
        var gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd
        for (i in 0 until gm - 1) days += gDaysInMonth[i]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        var jm = 1
        var jd = days + 1
        while (jm <= 12 && jd > jDaysInMonth[jm - 1]) {
            jd -= jDaysInMonth[jm - 1]
            jm++
        }
        return JalaliDate(jy, jd, jm)
    }
}
