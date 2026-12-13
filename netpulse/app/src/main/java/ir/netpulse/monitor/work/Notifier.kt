package ir.netpulse.monitor.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ir.netpulse.monitor.R

object Notifier {

    const val CHANNEL_ID = "netpulse_alerts"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = ContextCompat.getSystemService(context, NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "هشدارهای مصرف",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "هشدار آستانه مصرف و مصرف غیرعادی" }
            manager.createNotificationChannel(channel)
        }
    }

    fun notify(context: Context, message: String, level: String, id: Int) {
        ensureChannel(context)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(if (level == "critical") "بسته اینترنت" else "هشدار مصرف")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setPriority(if (level == "critical") NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS denied: alert stays in-app only.
        }
    }
}
