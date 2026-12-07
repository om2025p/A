package ir.imana.messenger.outbox

import ir.imana.messenger.util.PhoneNumbers

/**
 * دروازه‌بان ارسال: آخرین سد قبل از رسیدن پیام به SmsManager.
 * حتی اگر لایه رابط کاربری اشتباه کند، ارسال به چند گیرنده بدون تأیید صریح ممکن نیست.
 */
object SendPolicy {

    const val MAX_RECIPIENTS = 20

    private val NUMBER_REGEX = Regex("^\\+?[0-9]{3,15}$")

    sealed interface Decision {
        data class Allowed(val recipients: List<String>) : Decision
        data class Rejected(val reason: String) : Decision
    }

    /**
     * @param rawRecipients گیرنده‌های خام (ممکن است تکراری یا با فاصله باشند)
     * @param allowMultiple اجازه صریح کاربر برای ارسال به بیش از یک نفر
     */
    fun evaluate(rawRecipients: List<String>, allowMultiple: Boolean): Decision {
        val collected = mutableListOf<String>()
        for (raw in rawRecipients) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            val canonical = PhoneNumbers.canonical(trimmed)
            if (canonical.isEmpty()) {
                return Decision.Rejected("شماره نامعتبر: $trimmed")
            }
            collected.add(canonical)
        }
        val cleaned = collected.distinct()

        if (cleaned.isEmpty()) {
            return Decision.Rejected("گیرنده‌ای انتخاب نشده است")
        }
        if (cleaned.size > MAX_RECIPIENTS) {
            return Decision.Rejected("حداکثر $MAX_RECIPIENTS گیرنده در یک ارسال مجاز است")
        }
        if (cleaned.size > 1 && !allowMultiple) {
            return Decision.Rejected("ارسال به چند نفر نیاز به تأیید صریح دارد")
        }
        cleaned.firstOrNull { !NUMBER_REGEX.matches(it) }?.let { invalid ->
            return Decision.Rejected("شماره نامعتبر: $invalid")
        }
        return Decision.Allowed(cleaned)
    }

    /** آیا این آدرس خودش چند شماره در یک رشته است؟ (مثل «0912...,0935...») */
    fun isCompositeAddress(raw: String): Boolean =
        raw.count { it == ',' || it == ';' } > 0
}

sealed interface EnqueueResult {
    data class Success(val batchId: String) : EnqueueResult
    data class Rejected(val reason: String) : EnqueueResult
}
