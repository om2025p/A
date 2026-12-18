package dev.openhands.cloud.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.openhands.cloud.AppGraph
import dev.openhands.cloud.data.ServiceStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * The foreground service gives the process normal foreground priority and keeps
 * connectivity/status visible. It deliberately does not claim to keep the
 * WebView or the server-side sandbox alive: Android can still stop rendering,
 * and OpenHands can still expire a sandbox.
 */
class SessionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var settingsJob: Job? = null
    private var stateJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var taskRemoved = false
    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        AppGraph.network.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val explicitStart = intent?.action == ACTION_START
        if (explicitStart) {
            taskRemoved = false
        }
        if (!explicitStart && !AppGraph.settings.current.value.persistentNotification) {
            AppGraph.appState.service.value = ServiceStatus.Disabled
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
        if (!foregroundStarted) return START_NOT_STICKY
        if (explicitStart) {
            updateWakeLock(AppGraph.settings.current.value.keepAwakeWithScreenOff)
        }

        AppGraph.appState.service.value = ServiceStatus.Running(
            keepAwake = AppGraph.settings.current.value.keepAwakeWithScreenOff,
            taskRemoved = taskRemoved,
        )
        updateNotification()
        observe()
        return START_STICKY
    }

    private fun startInForeground() {
        if (foregroundStarted) return
        val notification = SessionNotifications.build(
            this,
            AppGraph.appState.connectivity.value,
            AppGraph.appState.page.value,
            AppGraph.appState.sandbox.value,
            taskRemoved,
        )
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, SessionNotifications.NOTIFICATION_ID, notification, type)
            foregroundStarted = true
        } catch (error: Exception) {
            Log.w(TAG, "Unable to start foreground service", error)
            AppGraph.appState.service.value = ServiceStatus.Disabled
            stopSelf()
        }
    }

    private fun observe() {
        if (settingsJob == null) {
            settingsJob = scope.launch {
                AppGraph.settings.current.collect { settings ->
                    // A fresh explicit start can briefly observe the old value while
                    // DataStore commits; the foreground screen stops the service.
                    updateWakeLock(settings.persistentNotification && settings.keepAwakeWithScreenOff)
                    AppGraph.appState.service.value = ServiceStatus.Running(
                        keepAwake = settings.keepAwakeWithScreenOff,
                        taskRemoved = taskRemoved,
                    )
                    updateNotification()
                }
            }
        }
        if (stateJob == null) {
            stateJob = scope.launch {
                kotlinx.coroutines.flow.combine(
                    AppGraph.appState.connectivity,
                    AppGraph.appState.page,
                    AppGraph.appState.sandbox,
                ) { _, _, _ -> Unit }.collect { updateNotification() }
            }
        }
    }

    private fun updateNotification() {
        if (!foregroundStarted) return
        val notification = SessionNotifications.build(
            this,
            AppGraph.appState.connectivity.value,
            AppGraph.appState.page.value,
            AppGraph.appState.sandbox.value,
            taskRemoved,
        )
        try {
            NotificationManagerCompat.from(this)
                .notify(SessionNotifications.NOTIFICATION_ID, notification)
        } catch (error: SecurityException) {
            Log.w(TAG, "Notification permission denied", error)
        }
    }

    @SuppressLint("WakelockTimeout", "Wakelock")
    private fun updateWakeLock(enabled: Boolean) {
        if (enabled && !taskRemoved) {
            if (wakeLock == null) {
                val powerManager = getSystemService(PowerManager::class.java) ?: return
                wakeLock = powerManager.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "OpenHandsCloud:session",
                ).apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } else {
            wakeLock?.let { if (it.isHeld) it.release() }
            wakeLock = null
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        taskRemoved = true
        AppGraph.appState.service.value = ServiceStatus.Running(
            keepAwake = AppGraph.settings.current.value.keepAwakeWithScreenOff,
            taskRemoved = true,
        )
        updateWakeLock(false)
        if (!AppGraph.settings.current.value.keepServiceAfterTaskRemoved) {
            stopSelf()
        } else {
            updateNotification()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        settingsJob?.cancel()
        stateJob?.cancel()
        scope.cancel()
        updateWakeLock(false)
        AppGraph.appState.service.value = ServiceStatus.Stopped
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "dev.openhands.cloud.service.START"
        const val ACTION_STOP = "dev.openhands.cloud.service.STOP"
        private const val TAG = "SessionService"

        fun start(context: Context) {
            val intent = Intent(context, SessionService::class.java).setAction(ACTION_START)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (error: Exception) {
                Log.w(TAG, "Unable to start session service", error)
                AppGraph.appState.service.value = ServiceStatus.Disabled
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SessionService::class.java))
            AppGraph.appState.service.value = ServiceStatus.Stopped
        }

        fun sync(context: Context, enabled: Boolean) {
            if (enabled) start(context) else stop(context)
        }
    }
}
