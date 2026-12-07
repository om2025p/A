package ir.imana.messenger.util

import android.content.Context
import java.io.File

/**
 * ثبت خطاهای کشنده در فایل تا کاربر بتواند متن دقیق را برای پشتیبانی بفرستد.
 * فقط آخرین چند کیلوبایت نگه داشته می‌شود تا فایل بی‌نهایت رشد نکند.
 */
object CrashLog {

    private const val FILE_NAME = "crash.log"
    private const val MAX_CHARS = 12_000

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(app, error, "uncaught") }
            previous?.uncaughtException(thread, error)
        }
    }

    fun record(context: Context, error: Throwable, tag: String) {
        runCatching {
            val header = "[" + TimeFormat.fullDateTime(System.currentTimeMillis()) + "] [" + tag + "]\n"
            append(context, header + format(error) + "\n\n")
        }
    }

    fun format(error: Throwable): String = buildString {
        append(error.javaClass.name).append(": ").append(error.message ?: "")
        error.stackTrace.take(30).forEach { append("\n    at ").append(it) }
        var cause = error.cause
        var depth = 0
        while (cause != null && depth < 3) {
            append("\nCaused by: ").append(cause.javaClass.name)
                .append(": ").append(cause.message ?: "")
            cause.stackTrace.take(15).forEach { append("\n    at ").append(it) }
            cause = cause.cause
            depth++
        }
    }

    fun trimToLast(text: String, max: Int = MAX_CHARS): String =
        if (text.length <= max) text else text.takeLast(max)

    fun last(context: Context): String? = runCatching {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists() || file.length() == 0L) null else file.readText()
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
    }

    private fun append(context: Context, chunk: String) = synchronized(this) {
        runCatching {
            val file = File(context.filesDir, FILE_NAME)
            val existing = if (file.exists()) file.readText() else ""
            file.writeText(trimToLast(existing + chunk))
        }
        Unit
    }
}
