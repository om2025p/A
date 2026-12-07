package ir.imana.messenger.sms

import kotlin.math.ceil

/**
 * محاسبه تعداد قطعات SMS بر اساس GSM 03.38.
 * GSM-7: 160 کاراکتر تک‌قطعه، 153 کاراکتر در حالت چندقطعه (۶ بایت UDH).
 * UCS-2: 70 کاراکتر تک‌قطعه، 67 کاراکتر در حالت چندقطعه.
 */
object GsmUtils {

    private const val GSM7_BASIC =
        "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡" +
            "ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"

    private const val GSM7_EXT = "^{}\\[~]|€"

    enum class Encoding { GSM7, UCS2 }

    data class Segments(
        val count: Int,
        val encoding: Encoding,
        val length: Int,
        val perSegment: Int,
        val usedInLastSegment: Int,
        val remainingInLastSegment: Int,
    ) {
        val isMultipart: Boolean get() = count > 1
        val encodingLabel: String
            get() = if (encoding == Encoding.GSM7) "GSM-7" else "Unicode (UCS-2)"
    }

    fun isGsm7(text: String): Boolean =
        text.all { c -> GSM7_BASIC.contains(c) || GSM7_EXT.contains(c) }

    private fun septets(text: String): Int =
        text.fold(0) { acc, c -> acc + if (GSM7_EXT.contains(c)) 2 else 1 }

    fun analyze(text: String): Segments {
        val normalized = text.replace("\r\n", "\n")
        return if (isGsm7(normalized)) {
            val units = septets(normalized)
            val single = units <= 160
            val per = if (single) 160 else 153
            val count = if (single) 1 else ceil(units / 153.0).toInt()
            val used = if (single) units else units - (count - 1) * 153
            Segments(count, Encoding.GSM7, normalized.length, per, used, per - used)
        } else {
            val units = normalized.length
            val single = units <= 70
            val per = if (single) 70 else 67
            val count = if (single) 1 else ceil(units / 67.0).toInt()
            val used = if (single) units else units - (count - 1) * 67
            Segments(count, Encoding.UCS2, units, per, used, per - used)
        }
    }

    fun segmentCount(text: String): Int = analyze(text).count
}
