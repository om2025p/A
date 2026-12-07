package ir.imana.messenger.outbox

import ir.imana.messenger.util.PhoneNumbers

/**
 * محیط ایزوله هر گفتگو.
 *
 * هنگام باز شدن یک گفتگو یک نشست ساخته می‌شود و فهرست گیرنده‌های مجاز در آن قفل می‌شود.
 * هیچ لایه‌ای (رابط کاربری، اعلان، بازیابی صف) نمی‌تواند گیرنده‌ای بیرون از این فهرست اضافه کند.
 */
class ChatSession private constructor(
    val threadId: Long,
    val recipients: List<String>,
    val allowMultiple: Boolean,
) {

    val isSingle: Boolean get() = recipients.size == 1
    val primary: String get() = recipients.first()

    /** تصمیم نهایی برای یک درخواست ارسال در این نشست. */
    fun validate(requested: List<String>): SendPolicy.Decision {
        val canonical = requested
            .map { PhoneNumbers.canonical(it) }
            .filter { it.isNotEmpty() }

        if (canonical.isEmpty()) {
            return SendPolicy.Decision.Rejected("گیرنده‌ای انتخاب نشده است")
        }

        if (isSingle) {
            if (canonical.size != 1 || canonical.first() != primary) {
                return SendPolicy.Decision.Rejected(
                    "این گفتگو قفل است؛ فقط برای " +
                        PhoneNumbers.toPersianDigits(primary) + " ارسال می‌شود",
                )
            }
            return SendPolicy.Decision.Allowed(listOf(primary))
        }

        val outsider = canonical.firstOrNull { it !in recipients }
        if (outsider != null) {
            return SendPolicy.Decision.Rejected(
                "گیرنده خارج از این گفتگو: " + PhoneNumbers.toPersianDigits(outsider),
            )
        }
        return SendPolicy.evaluate(canonical, allowMultiple)
    }

    companion object {

        /** گفتگوی تک‌نفره؛ اگر آدرس چند شماره داشته باشد یا خالی باشد، نشست ساخته نمی‌شود. */
        fun single(threadId: Long, address: String): ChatSession? {
            if (SendPolicy.isCompositeAddress(address)) return null
            val canonical = PhoneNumbers.canonical(address)
            if (canonical.isEmpty()) return null
            return ChatSession(threadId, listOf(canonical), allowMultiple = false)
        }

        /** گفتگوی چندنفره فقط از مسیر صریح «پیام جدید». */
        fun group(threadId: Long, addresses: List<String>): ChatSession? {
            val decision = SendPolicy.evaluate(addresses, allowMultiple = true)
            val allowed = when (decision) {
                is SendPolicy.Decision.Rejected -> return null
                is SendPolicy.Decision.Allowed -> decision.recipients
            }
            return ChatSession(threadId, allowed, allowMultiple = allowed.size > 1)
        }
    }
}
