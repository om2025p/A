package ir.imana.messenger.outbox

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import ir.imana.messenger.R
import ir.imana.messenger.di.ServiceLocator
import ir.imana.messenger.util.Notifications
import ir.imana.messenger.util.PhoneNumbers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class UndoSendService : Service() {

    companion object {
        private const val NOTIF_ID = 4242

        fun start(context: Context) {
            val intent = Intent(context, UndoSendService::class.java)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Throwable) {
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, UndoSendService::class.java))
            } catch (_: Throwable) {
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Notifications.ensureChannels(this)
        startInForeground(buildNotification(0, 0, null))
        if (job?.isActive != true) {
            job = scope.launch { loop() }
        }
        return START_NOT_STICKY
    }

    private suspend fun loop() {
        val locator = ServiceLocator.get(this)
        while (scope.isActive) {
            val active = locator.db.outboxDao().active().filter { !it.scheduled }
            if (active.isEmpty()) break

            val nearest = active.minByOrNull { it.sendAt } ?: break
            val remaining = ((nearest.sendAt - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
            updateNotification(remaining, active.size, nearest.batchId)

            if (remaining <= 0L) {
                locator.outbox.sendDue()
            }
            delay(400)
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startInForeground(notification: Notification) {
        try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIF_ID, notification, type)
        } catch (_: Throwable) {
        }
    }

    private fun updateNotification(remainingSeconds: Long, count: Int, batchId: String?) {
        try {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            manager.notify(NOTIF_ID, buildNotification(remainingSeconds, count, batchId))
        } catch (_: Throwable) {
        }
    }

    private fun buildNotification(remainingSeconds: Long, count: Int, batchId: String?): Notification {
        val cancelIntent = Intent(this, CancelSendReceiver::class.java).apply {
            putExtra(CancelSendReceiver.EXTRA_BATCH_ID, batchId ?: "")
        }
        val cancelPi = PendingIntent.getBroadcast(
            this,
            4242,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val seconds = PhoneNumbers.toPersianDigits(remainingSeconds.toString())
        val countFa = PhoneNumbers.toPersianDigits(count.toString())
        return NotificationCompat.Builder(this, Notifications.CHANNEL_UNDO)
            .setSmallIcon(R.drawable.ic_stat_sms)
            .setContentTitle("در انتظار ارسال")
            .setContentText("$seconds ثانیه — $countFa پیام در صف")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "لغو ارسال", cancelPi)
            .build()
    }

    override fun onDestroy() {
        job?.cancel()
        super.onDestroy()
    }
}
