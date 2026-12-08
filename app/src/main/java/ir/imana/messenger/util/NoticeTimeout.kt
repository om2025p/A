package ir.imana.messenger.util

/** زمان ناپدیدشدن اعلان‌ها: صفر یعنی پایدار تا برداشتن دستی. */
object NoticeTimeout {

    const val PERSISTENT = 0
    const val DEFAULT_MESSAGES = PERSISTENT
    const val DEFAULT_SPAM = 15
    const val MAX_SECONDS = 3600

    val OPTIONS = listOf(PERSISTENT, 5, 10, 15, 30, 60)

    fun sanitize(seconds: Int): Int = seconds.coerceIn(0, MAX_SECONDS)

    fun isCustom(seconds: Int): Boolean = seconds !in OPTIONS

    fun label(seconds: Int): String = when (seconds) {
        PERSISTENT -> "پایدار (دستی)"
        else -> PhoneNumbers.toPersianDigits(seconds.toString()) + " ثانیه"
    }

    fun timeoutMillis(seconds: Int): Long = sanitize(seconds) * 1000L
}
