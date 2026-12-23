package ir.imana.messenger.data

import ir.imana.messenger.util.PhoneNumbers

/**
 * کلید پایدار عضویت در تب.
 *
 * فرستنده‌های خدماتی (بانک، تاکسی، فروشگاه…) آدرسشان رقم ندارد و
 * [PhoneNumbers.canonical] برایشان رشتهٔ خالی می‌داد؛ همه با کلید "" در یک ردیف
 * جمع می‌شدند و درج دوم به‌خاطر تداخل کلید بی‌صدا نادیده گرفته می‌شد.
 * برای اینها خودِ متن، کلید می‌شود.
 */
object TabKeys {

    fun of(address: String): String {
        val canonical = PhoneNumbers.canonical(address)
        if (canonical.isNotEmpty()) return canonical
        val trimmed = address.trim().lowercase()
        return if (trimmed.isEmpty()) "" else "raw:$trimmed"
    }
}
