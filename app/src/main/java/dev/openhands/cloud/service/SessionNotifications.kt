package dev.openhands.cloud.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.openhands.cloud.R
import dev.openhands.cloud.data.NetworkStatus
import dev.openhands.cloud.data.PageStatus
import dev.openhands.cloud.data.SandboxStatus
import dev.openhands.cloud.ui.AppIntents
import dev.openhands.cloud.ui.StatusFormatter

object SessionNotifications {
    const val NOTIFICATION_ID = 4101

    fun build(
        context: Context,
        network: NetworkStatus,
        page: PageStatus,
        sandbox: SandboxStatus,
        taskRemoved: Boolean,
    ): Notification {
        val text = StatusFormatter.notificationText(context, network, page, sandbox, taskRemoved)
        val details = context.getString(R.string.notification_details)
        val openIntent = PendingIntent.getActivity(
            context,
            10,
            AppIntents.main(context, AppIntents.ACTION_OPEN),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val recoverIntent = PendingIntent.getActivity(
            context,
            11,
            AppIntents.main(context, AppIntents.ACTION_RECOVER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            context,
            12,
            Intent(context, SessionService::class.java).setAction(SessionService.ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, NotificationChannels.SESSION)
            .setSmallIcon(R.drawable.ic_stat_session)
            .setColor(ContextCompat.getColor(context, R.color.accent))
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(text)
            .setSubText(context.getString(R.string.notification_subtext))
            .setStyle(NotificationCompat.BigTextStyle().bigText("$text\n$details"))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(R.drawable.ic_open, context.getString(R.string.action_open), openIntent)
            .addAction(R.drawable.ic_refresh, context.getString(R.string.action_recover), recoverIntent)
            .addAction(R.drawable.ic_stop, context.getString(R.string.action_stop), stopIntent)

        val publicVersion = NotificationCompat.Builder(context, NotificationChannels.SESSION)
            .setSmallIcon(R.drawable.ic_stat_session)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(context.getString(R.string.notification_subtext))
            .setShowWhen(false)
            .setOngoing(true)
            .build()
        builder.setPublicVersion(publicVersion)
        return builder.build()
    }
}
