package ir.imana.messenger.popup

import android.content.Context
import ir.imana.messenger.di.ServiceLocator
import ir.imana.messenger.util.CrashLog

/** پل بین دریافت پیام و نمایش پاپ‌آپ. */
object PopupRouter {

    /**
     * اگر پاپ‌آپ واقعاً نمایش داده شد true برمی‌گرداند تا اعلان تکراری ساخته نشود.
     * نبود مجوز = false، یعنی مسیر اعلان پاسخ‌دار ادامه پیدا کند.
     */
    fun canShow(context: Context): Boolean = PopupActivity.canShow(context)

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
            val closeSeconds = locator.settings.popupCloseSecondsOnce()
            PopupActivity.show(
                context = context,
                address = address,
                name = name,
                body = body,
                threadId = threadId,
                subscriptionId = subscriptionId,
                closeSeconds = closeSeconds,
            )
        } catch (error: Throwable) {
            CrashLog.record(context, error, "popup-router")
            false
        }
    }
}
