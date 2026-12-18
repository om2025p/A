package dev.openhands.cloud

import android.content.Context
import dev.openhands.cloud.data.AppStateBus
import dev.openhands.cloud.data.NetworkMonitor
import dev.openhands.cloud.data.SecureSnapshotStore
import dev.openhands.cloud.data.SessionRepository
import dev.openhands.cloud.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

object AppGraph {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var initialized = false

    lateinit var settings: SettingsRepository
        private set
    lateinit var secureSnapshots: SecureSnapshotStore
        private set
    lateinit var sessions: SessionRepository
        private set
    lateinit var network: NetworkMonitor
        private set

    val appState = AppStateBus()

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appContext = context.applicationContext
            settings = SettingsRepository(appContext, appScope)
            secureSnapshots = SecureSnapshotStore(appContext)
            sessions = SessionRepository(secureSnapshots, appScope)
            network = NetworkMonitor(appContext)
            network.start()
            initialized = true

            appScope.launch {
                settings.current.collect { appState.notificationEnabled.value = it.persistentNotification }
            }
            appScope.launch {
                sessions.last.collect { snapshot ->
                    appState.lastSavedAt.value = snapshot?.savedAt
                }
            }
            appScope.launch {
                network.status.collect { appState.connectivity.value = it }
            }
        }
    }

    fun scope(): CoroutineScope = appScope
}
