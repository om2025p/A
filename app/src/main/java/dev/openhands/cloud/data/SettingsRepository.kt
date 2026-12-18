package dev.openhands.cloud.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "openhands_settings",
)

data class AppSettings(
    val persistentNotification: Boolean = true,
    val keepServiceAfterTaskRemoved: Boolean = true,
    val keepAwakeWithScreenOff: Boolean = false,
    val pauseTimersInBackground: Boolean = false,
    val sandboxDetection: Boolean = true,
    val inspectionIntervalSeconds: Int = 6,
    val autoRestoreLastConversation: Boolean = true,
    val autoRetryNetworkErrors: Boolean = true,
    val openExternalLinksExternally: Boolean = true,
    val useChromeCustomTabs: Boolean = true,
    val blockScreenshots: Boolean = false,
    val notificationPermissionAsked: Boolean = false,
)

class SettingsRepository(
    context: Context,
    scope: CoroutineScope,
) {
    private val dataStore = context.applicationContext.settingsDataStore

    val data: Flow<AppSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map(::toSettings)
        .distinctUntilChanged()

    private val _current = MutableStateFlow(AppSettings())
    val current: StateFlow<AppSettings> = _current.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            data.collect { _current.value = it }
        }
    }

    suspend fun awaitCurrent(): AppSettings = data.first().also { _current.value = it }

    suspend fun setPersistentNotification(value: Boolean) = edit { it[Keys.PERSISTENT_NOTIFICATION] = value }

    suspend fun setKeepServiceAfterTaskRemoved(value: Boolean) =
        edit { it[Keys.KEEP_SERVICE_AFTER_TASK_REMOVED] = value }

    suspend fun setKeepAwakeWithScreenOff(value: Boolean) = edit { it[Keys.KEEP_AWAKE] = value }

    suspend fun setPauseTimersInBackground(value: Boolean) = edit { it[Keys.PAUSE_TIMERS] = value }

    suspend fun setSandboxDetection(value: Boolean) = edit { it[Keys.SANDBOX_DETECTION] = value }

    suspend fun setInspectionIntervalSeconds(value: Int) =
        edit { it[Keys.INSPECTION_INTERVAL_SECONDS] = value.coerceIn(3, 30) }

    suspend fun setAutoRestoreLastConversation(value: Boolean) = edit { it[Keys.AUTO_RESTORE] = value }

    suspend fun setAutoRetryNetworkErrors(value: Boolean) = edit { it[Keys.AUTO_RETRY] = value }

    suspend fun setOpenExternalLinksExternally(value: Boolean) = edit { it[Keys.OPEN_EXTERNAL] = value }

    suspend fun setUseChromeCustomTabs(value: Boolean) = edit { it[Keys.USE_CHROME_CUSTOM_TABS] = value }

    suspend fun setBlockScreenshots(value: Boolean) = edit { it[Keys.BLOCK_SCREENSHOTS] = value }

    suspend fun setNotificationPermissionAsked(value: Boolean) =
        edit { it[Keys.NOTIFICATION_PERMISSION_ASKED] = value }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        dataStore.edit(block)
    }

    private fun toSettings(preferences: Preferences) = AppSettings(
        persistentNotification = preferences[Keys.PERSISTENT_NOTIFICATION] ?: true,
        keepServiceAfterTaskRemoved = preferences[Keys.KEEP_SERVICE_AFTER_TASK_REMOVED] ?: true,
        keepAwakeWithScreenOff = preferences[Keys.KEEP_AWAKE] ?: false,
        pauseTimersInBackground = preferences[Keys.PAUSE_TIMERS] ?: false,
        sandboxDetection = preferences[Keys.SANDBOX_DETECTION] ?: true,
        inspectionIntervalSeconds = (preferences[Keys.INSPECTION_INTERVAL_SECONDS] ?: 6).coerceIn(3, 30),
        autoRestoreLastConversation = preferences[Keys.AUTO_RESTORE] ?: true,
        autoRetryNetworkErrors = preferences[Keys.AUTO_RETRY] ?: true,
        openExternalLinksExternally = preferences[Keys.OPEN_EXTERNAL] ?: true,
        useChromeCustomTabs = preferences[Keys.USE_CHROME_CUSTOM_TABS] ?: true,
        blockScreenshots = preferences[Keys.BLOCK_SCREENSHOTS] ?: false,
        notificationPermissionAsked = preferences[Keys.NOTIFICATION_PERMISSION_ASKED] ?: false,
    )

    private object Keys {
        val PERSISTENT_NOTIFICATION = booleanPreferencesKey("persistent_notification")
        val KEEP_SERVICE_AFTER_TASK_REMOVED = booleanPreferencesKey("keep_service_after_task_removed")
        val KEEP_AWAKE = booleanPreferencesKey("keep_awake_with_screen_off")
        val PAUSE_TIMERS = booleanPreferencesKey("pause_timers_in_background")
        val SANDBOX_DETECTION = booleanPreferencesKey("sandbox_detection")
        val INSPECTION_INTERVAL_SECONDS = intPreferencesKey("inspection_interval_seconds")
        val AUTO_RESTORE = booleanPreferencesKey("auto_restore_last_conversation")
        val AUTO_RETRY = booleanPreferencesKey("auto_retry_network_errors")
        val OPEN_EXTERNAL = booleanPreferencesKey("open_external_links_externally")
        val USE_CHROME_CUSTOM_TABS = booleanPreferencesKey("use_chrome_custom_tabs")
        val BLOCK_SCREENSHOTS = booleanPreferencesKey("block_screenshots")
        val NOTIFICATION_PERMISSION_ASKED = booleanPreferencesKey("notification_permission_asked")
    }
}
