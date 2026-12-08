package ir.imana.messenger.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import ir.imana.messenger.MainActivity
import ir.imana.messenger.R
import ir.imana.messenger.sms.ReplyReceiver

object Notifications {

    const val CHANNEL_MESSAGES = "messages"

    /** نسخهٔ بی‌صدا برای وقتی پاپ‌آپ تمام‌صفحه خودش هشدار داده است. */
    const val CHANNEL_MESSAGES_QUIET = "messages_quiet"
    const val CHANNEL_UNDO = "undo"
    const val CHANNEL_ALERTS = "alerts"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val messages = NotificationChannel(
                CHANNEL_MESSAGES,
                "پیام‌های دریافتی",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = "اعلان پیامک‌های تازه" }

            val quiet = NotificationChannel(
                CHANNEL_MESSAGES_QUIET,
                "پیام‌های دریافتی (بی‌صدا)",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "پیام‌هایی که پاپ‌آپ تمام‌صفحه نمایش داده است"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(true)
            }

            val undo = NotificationChannel(
                CHANNEL_UNDO,
                "لغو ارسال",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "شمارش معکوس ارسال پیام"
                setShowBadge(false)
            }

            val alerts = NotificationChannel(
                CHANNEL_ALERTS,
                "هشدارها",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "پیام‌های ناموفق و خطاها" }

            manager.createNotificationChannels(listOf(messages, quiet, undo, alerts))
        }
    }

    fun notificationIdFor(threadId: Long, address: String): Int =
        if (threadId > 0) (threadId % 100000).toInt() * 31 + 7
        else address.hashCode() and 0x7FFFFFFF

    private fun contentIntent(
        context: Context,
        address: String,
        threadId: Long,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
            putExtra(MainActivity.EXTRA_ADDRESS, address)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun replyAction(
        context: Context,
        address: String,
        threadId: Long,
        notificationId: Int,
    ): NotificationCompat.Action {
        val remoteInput = RemoteInput.Builder(ReplyReceiver.KEY_REPLY)
            .setLabel("پاسخ سریع…")
            .build()

        val intent = Intent(context, ReplyReceiver::class.java).apply {
            putExtra(ReplyReceiver.EXTRA_ADDRESS, address)
            putExtra(ReplyReceiver.EXTRA_THREAD_ID, threadId)
            putExtra(ReplyReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            flags = flags or PendingIntent.FLAG_MUTABLE
        }
        val pendingIntent = PendingIntent.getBroadcast(context, notificationId, intent, flags)

        return NotificationCompat.Action.Builder(
            R.drawable.ic_stat_sms,
            "پاسخ",
            pendingIntent,
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .build()
    }

    fun incoming(
        context: Context,
        address: String,
        name: String?,
        body: String,
        threadId: Long,
        notificationId: Int = notificationIdFor(threadId, address),
        quiet: Boolean = false,
        timeoutSeconds: Int = NoticeTimeout.PERSISTENT,
    ): Notification {
        val channel = if (quiet) CHANNEL_MESSAGES_QUIET else CHANNEL_MESSAGES
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_sms)
            .setContentTitle(name ?: PhoneNumbers.toEnglishDigits(address))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(contentIntent(context, address, threadId, notificationId))
            .setPriority(if (quiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .addAction(replyAction(context, address, threadId, notificationId))

        if (name != null) {
            builder.setSubText(PhoneNumbers.toEnglishDigits(address))
        }
        val timeout = NoticeTimeout.timeoutMillis(timeoutSeconds)
        if (timeout > 0) builder.setTimeoutAfter(timeout)
        return builder.build()
    }

    fun showIncoming(
        context: Context,
        address: String,
        name: String?,
        body: String,
        threadId: Long,
        quiet: Boolean = false,
        timeoutSeconds: Int = NoticeTimeout.PERSISTENT,
    ) {
        val id = notificationIdFor(threadId, address)
        try {
            NotificationManagerCompat.from(context)
                .notify(id, incoming(context, address, name, body, threadId, id, quiet, timeoutSeconds))
            scheduleDismiss(context, id, timeoutSeconds)
        } catch (_: SecurityException) {
        }
    }

    private fun scheduleDismiss(context: Context, id: Int, timeoutSeconds: Int) {
        val timeout = NoticeTimeout.timeoutMillis(timeoutSeconds)
        if (timeout <= 0) return
        Handler(Looper.getMainLooper()).postDelayed({
            runCatching { NotificationManagerCompat.from(context).cancel(id) }
        }, timeout)
    }

    fun cancelForThread(context: Context, threadId: Long, address: String) {
        try {
            NotificationManagerCompat.from(context).cancel(notificationIdFor(threadId, address))
        } catch (_: Throwable) {
        }
    }

    fun showFailure(context: Context, address: String, error: String?) {
        try {
            val n = NotificationCompat.Builder(context, CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_stat_sms)
                .setContentTitle("ارسال به ${PhoneNumbers.toEnglishDigits(address)} ناموفق بود")
                .setContentText(error ?: "خطای نامشخص")
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(address.hashCode(), n)
        } catch (_: SecurityException) {
        }
    }

    fun showSpamBlocked(context: Context, number: String, timeoutSeconds: Int) {
        val undo = Intent(context, ir.imana.messenger.sms.UnblockReceiver::class.java).apply {
            putExtra(ir.imana.messenger.sms.UnblockReceiver.EXTRA_NUMBER, number)
        }
        val undoPending = PendingIntent.getBroadcast(
            context,
            number.hashCode(),
            undo,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_sms)
            .setContentTitle("شمارهٔ تبلیغاتی مسدود شد")
            .setContentText(PhoneNumbers.toEnglishDigits(number))
            .setAutoCancel(true)
            .addAction(0, "بازگردانی", undoPending)
            .build()
        val id = (number.hashCode() and 0xFFFF) + 70_000
        runCatching {
            NotificationManagerCompat.from(context).notify(id, n)
            scheduleDismiss(context, id, timeoutSeconds)
        }
    }
}
