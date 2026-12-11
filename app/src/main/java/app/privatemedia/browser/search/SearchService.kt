package app.privatemedia.browser.search

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.privatemedia.browser.MainActivity
import app.privatemedia.browser.R
import app.privatemedia.browser.core.Jalali
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Keeps the process alive while a search crawls, so the crawl survives leaving the app.
 * Shows live progress and offers a stop action from the notification shade.
 */
class SearchService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ticker: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            SearchHub.active?.cancel()
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundCompat(buildNotification(intent?.getStringExtra(EXTRA_LABEL)))
        if (ticker == null) {
            ticker = scope.launch {
                while (isActive) {
                    notify(buildNotification())
                    delay(1000)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        ticker?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun notify(notification: Notification) {
        val manager = getSystemService(NotificationManager::class.java)
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    private fun buildNotification(label: String? = null): Notification {
        val task = SearchHub.active
        val title = label ?: task?.label ?: "جستجوی سراسری"
        val text = when {
            task == null -> "جستجو متوقف شد"
            task.running -> {
                val results = Jalali.toPersianDigits(task.results.size.toString())
                val page = Jalali.toPersianDigits(task.page.toString())
                val scanned = Jalali.toPersianDigits(task.scanned.toString())
                "$results نتیجه · صفحهٔ $page · $scanned مورد بررسی‌شده"
            }
            task.error != null -> "خطا: ${task.error}"
            task.complete -> "کل آرشیو بررسی شد · ${Jalali.toPersianDigits(task.results.size.toString())} نتیجه"
            else -> "جستجو متوقف شد · ${Jalali.toPersianDigits(task.results.size.toString())} نتیجه"
        }

        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, SearchService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "توقف", stop)
            .build()
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "جستجوی سراسری",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "پیشرفت جستجو در آرشیو هنگام کار در پس‌زمینه"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "pmb_search"
        private const val NOTIFICATION_ID = 42
        private const val EXTRA_LABEL = "label"
        const val ACTION_STOP = "app.privatemedia.browser.STOP_SEARCH"

        fun start(context: Context, label: String) {
            val intent = Intent(context, SearchService::class.java).putExtra(EXTRA_LABEL, label)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, SearchService::class.java)) }
        }
    }
}
