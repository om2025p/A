package ir.imana.messenger.util

import android.content.Context
import android.provider.Telephony
import android.telephony.PhoneNumberUtils

object PhoneNumbers {

    private val PERSIAN_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    private val ARABIC_DIGITS = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val p = PERSIAN_DIGITS.indexOf(ch)
            val a = ARABIC_DIGITS.indexOf(ch)
            when {
                p >= 0 -> sb.append(p)
                a >= 0 -> sb.append(a)
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /** نرمال‌سازی برای مقایسه و مسدودسازی: فقط ارقام، با تبدیل +98 به 0. */
    fun canonical(raw: String): String {
        var s = normalizeDigits(raw).filter { it.isDigit() || it == '+' }
        if (s.startsWith("+")) s = s.removePrefix("+")
        if (s.startsWith("00")) s = s.removePrefix("00")
        // 98XXXXXXXXXX (country code without plus) -> 0XXXXXXXXXX
        if (s.startsWith("98") && s.length >= 12) s = "0" + s.substring(2)
        // 9XXXXXXXXX (mobile without trunk zero) -> 0XXXXXXXXXX
        if (s.startsWith("9") && s.length == 10) s = "0" + s
        return s
    }

    fun sameNumber(a: String, b: String): Boolean {
        val ca = canonical(a)
        val cb = canonical(b)
        if (ca.isEmpty() || cb.isEmpty()) return false
        if (ca == cb) return true
        return try {
            PhoneNumberUtils.compare(ca, cb)
        } catch (t: Throwable) {
            ca.takeLast(10) == cb.takeLast(10)
        }
    }

    fun splitRecipients(raw: String): List<String> =
        raw.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }

    /** ارقام فارسی/عربی را به ASCII تبدیل می‌کند (برای شماره تلفن). */
    fun toEnglishDigits(input: String): String = normalizeDigits(input)

    /** ارقام ASCII را برای نمایش به فارسی تبدیل می‌کند. */
    fun toPersianDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') sb.append(PERSIAN_DIGITS[ch - '0']) else sb.append(ch)
        }
        return sb.toString()
    }

    fun threadIdFor(context: Context, address: String): Long? = try {
        Telephony.Threads.getOrCreateThreadId(context, address)
    } catch (t: Throwable) {
        null
    }
}
