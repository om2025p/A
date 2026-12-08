package ir.imana.messenger.util

/**
 * تشخیص تبلیغ بر پایهٔ الگوی انصراف («لغو ۱۱») و کلیدواژه‌های کاربر.
 * عمداً محافظه‌کار است: هر پیامی که کلیدواژهٔ سپر داشته باشد مسدود نمی‌شود.
 */
object SpamDetector {

    enum class Verdict { SPAM, PROTECTED, NONE }

    /** کلیدواژه‌هایی که اگر در پیام باشند، هرگز مسدود نمی‌شود. */
    val DEFAULT_PROTECTED = listOf(
        "بانک", "بانکداری", "رمز", "رمز پویا", "رمز یکبار مصرف", "کد تایید", "کد تأیید",
        "کد ورود", "تراکنش", "برداشت", "واریز", "مانده", "قبض", "صورتحساب",
        "بیمه", "مالیات", "پلیس", "اورژانس", "آتش نشانی", "آتش‌نشانی", "احراز هویت",
        "کارت به کارت", "شماره کارت", "otp",
        "ملی", "صادرات", "ملت", "تجارت", "سپه", "رفاه", "سامان", "پاسارگاد",
        "پارسیان", "کشاورزی", "مسکن", "آینده", "اقتصاد نوین", "سرمایه", "ایران زمین",
    )

    private val OPT_OUT_TOKEN = Regex("(?<![0-9])#?\\s*11\\s*#?(?![0-9])")

    fun normalize(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when {
                ch in '۰'..'۹' -> sb.append('0' + (ch - '۰'))
                ch in '٠'..'٩' -> sb.append('0' + (ch - '٠'))
                ch == '\u200c' || ch == '\u200f' || ch == '\u200e' || ch == '\u0640' -> sb.append(' ')
                ch.isWhitespace() -> sb.append(' ')
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString().replace(Regex(" +"), " ").trim()
    }

    /** «لغو» + عدد ۱۱ در هر نوشتاری: لغو۱۱، لغو 11#، ۱۱#، لغو 11. */
    fun hasOptOut(text: String): Boolean {
        val n = normalize(text)
        if (!n.contains("لغو")) return false
        return OPT_OUT_TOKEN.containsMatchIn(n)
    }

    fun isProtected(text: String, keywords: List<String>): Boolean {
        val n = normalize(text)
        return keywords.any { keyword ->
            val k = normalize(keyword)
            k.isNotEmpty() && n.contains(k)
        }
    }

    fun classify(
        text: String,
        protectedKeywords: List<String>,
        spamKeywords: List<String> = emptyList(),
    ): Verdict {
        if (isProtected(text, protectedKeywords)) return Verdict.PROTECTED
        val trigger = hasOptOut(text) || spamKeywords.any { k ->
            val nk = normalize(k)
            nk.isNotEmpty() && normalize(text).contains(nk)
        }
        return if (trigger) Verdict.SPAM else Verdict.NONE
    }

    fun snippet(text: String, limit: Int = 60): String {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        return if (clean.length <= limit) clean else clean.take(limit) + "…"
    }
}
