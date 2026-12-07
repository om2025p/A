package ir.imana.messenger.popup

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import ir.imana.messenger.MainActivity
import ir.imana.messenger.R
import ir.imana.messenger.di.ServiceLocator
import ir.imana.messenger.ui.popup.PopupOverlay
import ir.imana.messenger.ui.theme.ImanaTheme
import ir.imana.messenger.util.SimUtils
import ir.imana.messenger.util.TimeFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * پاپ‌آپ تمام‌صفحه روی بقیه برنامه‌ها.
 * فقط وقتی اجرا می‌شود که مجوز «نمایش روی برنامه‌های دیگر» داده شده باشد؛
 * در غیر این صورت اعلان پاسخ‌دار جایگزین است.
 */
class PopupService : Service(), LifecycleOwner {

    companion object {
        private const val CHANNEL = "popup_overlay"
        private const val FOREGROUND_ID = 7311

        const val ACTION_SHOW = "ir.imana.messenger.popup.SHOW"
        const val ACTION_DISMISS = "ir.imana.messenger.popup.DISMISS"
        const val EXTRA_ADDRESS = "address"
        const val EXTRA_NAME = "name"
        const val EXTRA_BODY = "body"
        const val EXTRA_THREAD_ID = "threadId"
        const val EXTRA_SUB = "subId"
        const val EXTRA_CLOSE_SECONDS = "closeSeconds"

        fun canOverlay(context: Context): Boolean = try {
            Settings.canDrawOverlays(context)
        } catch (_: Throwable) {
            false
        }

        fun show(
            context: Context,
            address: String,
            name: String?,
            body: String,
            threadId: Long,
            subscriptionId: Int,
            closeSeconds: Int,
        ) {
            if (!canOverlay(context)) return
            val intent = Intent(context, PopupService::class.java).apply {
                action = ACTION_SHOW
                putExtra(EXTRA_ADDRESS, address)
                putExtra(EXTRA_NAME, name)
                putExtra(EXTRA_BODY, body)
                putExtra(EXTRA_THREAD_ID, threadId)
                putExtra(EXTRA_SUB, subscriptionId)
                putExtra(EXTRA_CLOSE_SECONDS, closeSeconds)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Throwable) {
            }
        }

        fun dismiss(context: Context) {
            try {
                context.startService(
                    Intent(context, PopupService::class.java).apply { action = ACTION_DISMISS },
                )
            } catch (_: Throwable) {
            }
        }
    }

    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var overlay: ComposeView? = null
    private var address: String = ""
    private var threadId: Long = 0L
    private var subscriptionId: Int = -1
    private var closeSeconds: Int = 30

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        registry.currentState = Lifecycle.State.CREATED
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISMISS) {
            finish()
            return START_NOT_STICKY
        }
        val target = intent?.getStringExtra(EXTRA_ADDRESS)
        if (target.isNullOrBlank()) {
            finish()
            return START_NOT_STICKY
        }
        address = target
        threadId = intent.getLongExtra(EXTRA_THREAD_ID, 0L)
        subscriptionId = intent.getIntExtra(EXTRA_SUB, -1)
        val name = intent.getStringExtra(EXTRA_NAME)
        val body = intent.getStringExtra(EXTRA_BODY) ?: ""

        try {
            startForeground(FOREGROUND_ID, foregroundNotification(name, body))
        } catch (_: Throwable) {
        }
        if (!canOverlay(this)) {
            finish()
            return START_NOT_STICKY
        }
        closeSeconds = intent.getIntExtra(EXTRA_CLOSE_SECONDS, 30)
        showOverlay(name, target, body)
        registry.currentState = Lifecycle.State.RESUMED
        return START_NOT_STICKY
    }

    private fun showOverlay(name: String?, target: String, body: String) {
        removeOverlay()
        val wm = try {
            getSystemService(WindowManager::class.java)
        } catch (_: Throwable) {
            null
        } ?: run {
            finish()
            return
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER
            dimAmount = 0.55f
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@PopupService)
            setContent {
                ImanaTheme {
                    PopupOverlay(
                        name = name,
                        address = target,
                        body = body,
                        timeLabel = TimeFormat.fullDateTime(System.currentTimeMillis()),
                        closeSeconds = closeSeconds,
                        onSend = { text -> sendReply(text) },
                        onOpen = { openChat(target, threadId) },
                        onDismiss = { finish() },
                    )
                }
            }
        }
        try {
            wm.addView(view, params)
            overlay = view
        } catch (_: Throwable) {
            finish()
        }
    }

    private fun sendReply(text: String) {
        val app = applicationContext
        scope.launch {
            try {
                val locator = ServiceLocator.get(app)
                val preferred = runCatching { locator.settings.defaultSubscriptionId.first() }
                    .getOrDefault(-1)
                val sub = if (preferred >= 0) {
                    preferred
                } else {
                    SimUtils.availableSims(app).firstOrNull()?.id ?: -1
                }
                locator.outbox.enqueue(
                    recipients = listOf(address),
                    body = text,
                    subscriptionId = sub,
                    respectDelay = true,
                    allowMultiple = false,
                )
            } catch (_: Throwable) {
            }
        }
        finish()
    }

    private fun openChat(target: String, threadId: Long) {
        try {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_ADDRESS, target)
                putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
            }
            startActivity(intent)
        } catch (_: Throwable) {
        }
        finish()
    }

    private fun foregroundNotification(name: String?, body: String): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager != null) {
            val channel = NotificationChannel(
                CHANNEL,
                "پاپ‌آپ تمام‌صفحه",
                NotificationManager.IMPORTANCE_MIN,
            ).apply {
                description = "نمایش پیام جدید روی صفحه"
                setShowBadge(false)
                setSound(null, null)
            }
            manager.createNotificationChannel(channel)
        }
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_ADDRESS, address)
                putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_sms)
            .setContentTitle(name?.takeIf { it.isNotBlank() } ?: address)
            .setContentText(body.take(80))
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    private fun removeOverlay() {
        val view = overlay ?: return
        try {
            getSystemService(WindowManager::class.java)?.removeViewImmediate(view)
        } catch (_: Throwable) {
        }
        overlay = null
    }

    private fun finish() {
        removeOverlay()
        try {
            registry.currentState = Lifecycle.State.DESTROYED
        } catch (_: Throwable) {
        }
        stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        removeOverlay()
        scope.cancel()
        super.onDestroy()
    }
}
