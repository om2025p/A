package ir.imana.messenger.data.db

/**
 * ویرایش یک فلگ بدون از دست دادن بقیهٔ فیلدها.
 *
 * ساختن `ThreadFlag(...)` از نو، فیلدهای فراموش‌شده را به مقدار پیش‌فرض برمی‌گرداند؛
 * همین باعث شده بود سنجاق‌کردن، تنظیم پاپ‌آپ مخاطب را خاموش کند.
 */
fun ThreadFlag?.withPin(threadId: Long, pinned: Boolean): ThreadFlag =
    (this ?: ThreadFlag(threadId = threadId)).copy(threadId = threadId, pinned = pinned)

fun ThreadFlag?.withArchive(threadId: Long, archived: Boolean): ThreadFlag =
    (this ?: ThreadFlag(threadId = threadId)).copy(threadId = threadId, archived = archived)

fun ThreadFlag?.withMute(threadId: Long, muted: Boolean): ThreadFlag =
    (this ?: ThreadFlag(threadId = threadId)).copy(threadId = threadId, muted = muted)

fun ThreadFlag?.withPopup(threadId: Long, popup: Boolean): ThreadFlag =
    (this ?: ThreadFlag(threadId = threadId)).copy(threadId = threadId, popup = popup)
