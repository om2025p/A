package ir.imana.messenger.popup

import android.content.Context
import ir.imana.messenger.di.ServiceLocator

/** پل بین دریافت پیام و نمایش پاپ‌آپ. */
object PopupRouter {

    /**
     * اگر پاپ‌آپ واقعاً نمایش داده شد true برمی‌گرداند تا اعلان تکراری ساخته نشود.
     * نبود مجوز = false، یعنی مسیر اعلان پاسخ‌دار ادامه پیدا کند.
     */
    suspend fun handleIncoming(
        context: Context,
        address: String,
        name: String?,
        body: String,
        threadId: Long,
        subscriptionId: Int,
    ): Boolean {
        return try {
            val locator = ServiceLocator.get(context)
            val global = locator.settings.popupEnabledOnce()
            if (!global) return false
            val contactOn = locator.db.threadFlagDao().forThread(threadId)?.popup == true
            if (!PopupPolicy.isWanted(global, contactOn)) return false
            if (!PopupService.canOverlay(context)) return false
            val closeSeconds = locator.settings.popupCloseSecondsOnce()
            PopupService.show(context, address, name, body, threadId, subscriptionId, closeSeconds)
            true
        } catch (_: Throwable) {
            false
        }
    }
}
