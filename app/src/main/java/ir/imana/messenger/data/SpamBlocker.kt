package ir.imana.messenger.data

import android.content.Context
import android.provider.Telephony
import ir.imana.messenger.data.db.BlockedNumber
import ir.imana.messenger.data.db.ImanaDatabase
import ir.imana.messenger.util.Notifications
import ir.imana.messenger.util.PhoneNumbers
import ir.imana.messenger.util.SpamDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * مسدودسازی خودکار فرستنده‌های تبلیغاتی.
 * تصمیم‌گیری در [SpamDetector] است تا بدون اندروید هم تست شود.
 */
class SpamBlocker(
    private val context: Context,
    private val db: ImanaDatabase,
    private val settings: SettingsRepository,
    private val smsRepo: SmsRepository,
) {

    /** true اگر همین پیام باعث مسدودسازی شد. */
    suspend fun handleIncoming(address: String, body: String): Boolean {
        if (!settings.autoBlockSpamEnabled.first()) return false
        val verdict = SpamDetector.classify(
            text = body,
            protectedKeywords = settings.protectedKeywords.first(),
            spamKeywords = settings.spamKeywords.first(),
        )
        if (verdict != SpamDetector.Verdict.SPAM) return false
        block(address, SpamDetector.snippet(body))
        return true
    }

    suspend fun block(address: String, reason: String?) = withContext(Dispatchers.IO) {
        val canonical = PhoneNumbers.canonical(address)
        if (canonical.isEmpty()) return@withContext
        db.blockedDao().insert(
            BlockedNumber(
                number = canonical,
                auto = reason != null,
                reason = reason,
            )
        )
        smsRepo.refresh()
        if (reason != null) {
            Notifications.showSpamBlocked(
                context = context,
                number = canonical,
                timeoutSeconds = settings.spamNoticeTimeout.first(),
            )
        }
    }

    /**
     * یک‌بار آرشیو موجود را می‌خواند و فرستنده‌های تبلیغاتی را مسدود می‌کند.
     * با صفحه‌بندی روی `_id` انجام می‌شود تا روی آرشیوهای بزرگ کند نشود.
     */
    suspend fun scanExisting(): Int = withContext(Dispatchers.IO) {
        if (!settings.autoBlockSpamEnabled.first()) return@withContext 0
        val protected = settings.protectedKeywords.first()
        val spamWords = settings.spamKeywords.first()
        val resolver = context.contentResolver
        val uri = Telephony.Sms.CONTENT_URI
        val projection = arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY)

        val found = LinkedHashMap<String, String>()
        var lastId = Long.MAX_VALUE
        val pageSize = 1_000
        while (true) {
            val page = try {
                resolver.query(
                    uri,
                    projection,
                    "${Telephony.Sms._ID} < ?",
                    arrayOf(lastId.toString()),
                    "${Telephony.Sms._ID} DESC LIMIT $pageSize",
                )
            } catch (_: Throwable) {
                null
            } ?: break

            var rows = 0
            page.use { cursor ->
                while (cursor.moveToNext()) {
                    rows++
                    val id = cursor.getLong(0)
                    lastId = id
                    val address = cursor.getString(1) ?: continue
                    val body = cursor.getString(2) ?: continue
                    val canonical = PhoneNumbers.canonical(address)
                    if (canonical.isEmpty() || found.containsKey(canonical)) continue
                    if (smsRepo.isBlocked(canonical)) continue
                    if (SpamDetector.classify(body, protected, spamWords) == SpamDetector.Verdict.SPAM) {
                        found[canonical] = SpamDetector.snippet(body)
                    }
                }
            }
            if (rows < pageSize) break
        }

        found.forEach { (number, reason) ->
            db.blockedDao().insert(BlockedNumber(number = number, auto = true, reason = reason))
        }
        if (found.isNotEmpty()) smsRepo.refresh()
        found.size
    }
}
