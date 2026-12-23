package ir.imana.messenger.popup

/** تصمیم‌گیری نمایش پاپ‌آپ؛ بدون وابستگی به اندروید تا تست‌پذیر باشد. */
object PopupPolicy {

    /** کاربر این قابلیت را برای این مخاطب خواسته است؟ (مستقل از مجوز) */
    fun isWanted(globalEnabled: Boolean, contactEnabled: Boolean): Boolean =
        globalEnabled && contactEnabled

    /**
     * اعلان/پاپ‌آپ فقط وقتی ساخته می‌شود که قابلیت خواسته شده و گفتگو باز نباشد.
     * گفتگوی باز یعنی کاربر همان پیام را روی صفحه می‌بیند.
     */
    fun shouldNotify(globalEnabled: Boolean, contactEnabled: Boolean, chatOpen: Boolean): Boolean =
        isWanted(globalEnabled, contactEnabled) && !chatOpen

    /** overlay فقط وقتی کشیده می‌شود که مجوز «نمایش روی برنامه‌های دیگر» هم باشد. */
    fun canOverlay(globalEnabled: Boolean, contactEnabled: Boolean, permission: Boolean): Boolean =
        isWanted(globalEnabled, contactEnabled) && permission
}

/**
 * شمارش معکوس پاپ‌آپ. صفر یا منفی یعنی حالت دستی: هیچ شمارشی وجود ندارد.
 */
class PopupTimer(totalSeconds: Int) {

    val manual: Boolean = totalSeconds <= 0
    val total: Int = if (manual) 0 else totalSeconds

    var remaining: Int = total
        private set

    var paused: Boolean = false
        private set

    val finished: Boolean
        get() = !manual && remaining <= 0

    fun pause(value: Boolean) {
        paused = value
    }

    /** یک ثانیه جلو می‌رود. در حالت دستی یا توقف، عدد تغییر نمی‌کند. */
    fun tick(): Int {
        if (!manual && !paused && remaining > 0) remaining -= 1
        return remaining
    }

    /** سهم باقی‌مانده از کل، برای رسم حلقه. */
    fun fraction(): Float = when {
        manual || total == 0 -> 0f
        else -> remaining.toFloat() / total.toFloat()
    }
}
