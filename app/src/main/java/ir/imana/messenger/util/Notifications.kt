package ir.imana.messenger.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ir.imana.messenger.MainActivity
import ir.imana.messenger.R

object Notifications {

    const val CHANNEL_MESSAGES = "messages"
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

            manager.createNotificationChannels(listOf(messages, undo, alerts))
        }
    }

    fun incoming(
        context: Context,
        address: String,
        name: String?,
        body: String,
        threadId: Long,
    ): Notification {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
            putExtra(MainActivity.EXTRA_ADDRESS, address)
        }
        val pi = PendingIntent.getActivity(
            context,
            threadId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_sms)
            .setContentTitle(name ?: address)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .build()
    }

    fun showIncoming(context: Context, address: String, name: String?, body: String, threadId: Long) {
        try {
            val nm = NotificationManagerCompat.from(context)
            nm.notify(threadId.toInt() * 31 + 7, incoming(context, address, name, body, threadId))
        } catch (_: SecurityException) {
        }
    }

    fun showFailure(context: Context, address: String, error: String?) {
        try {
            val n = NotificationCompat.Builder(context, CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_stat_sms)
                .setContentTitle("ارسال به $address ناموفق بود")
                .setContentText(error ?: "خطای نامشخص")
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(address.hashCode(), n)
        } catch (_: SecurityException) {
        }
    }
}
