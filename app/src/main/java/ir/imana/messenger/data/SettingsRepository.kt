package ir.imana.messenger.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("imana_settings")

class SettingsRepository(private val context: Context) {

    companion object {
        val UNDO_OPTIONS = listOf(0, 5, 10, 15, 30, 45, 60, 90, 120)
        const val DEFAULT_UNDO = 30
    }

    private object Keys {
        val undoDelay = intPreferencesKey("undo_delay_seconds")
        val theme = stringPreferencesKey("theme_mode")
        val notifications = booleanPreferencesKey("notifications_enabled")
        val deliveryReports = booleanPreferencesKey("delivery_reports")
        val vibrate = booleanPreferencesKey("vibrate_on_receive")
        val defaultSubId = intPreferencesKey("default_subscription_id")
        val lastSeenDefaultApp = booleanPreferencesKey("default_app_prompt_done")
        val tariff = intPreferencesKey("sms_tariff_per_part")
        val confirmTwice = booleanPreferencesKey("confirm_twice")
        val groupingMode = stringPreferencesKey("grouping_mode")
        val expandedNodes = stringPreferencesKey("expanded_nodes")
    }

    val undoDelaySeconds: Flow<Int> =
        context.dataStore.data.map { it[Keys.undoDelay] ?: DEFAULT_UNDO }

    val themeMode: Flow<String> =
        context.dataStore.data.map { it[Keys.theme] ?: "system" }

    val notificationsEnabled: Flow<Boolean> =
        context.dataStore.data.map { it[Keys.notifications] ?: true }

    val deliveryReportsEnabled: Flow<Boolean> =
        context.dataStore.data.map { it[Keys.deliveryReports] ?: true }

    val vibrateEnabled: Flow<Boolean> =
        context.dataStore.data.map { it[Keys.vibrate] ?: true }

    val confirmTwiceEnabled: Flow<Boolean> =
        context.dataStore.data.map { it[Keys.confirmTwice] ?: true }

    val groupingMode: Flow<String> =
        context.dataStore.data.map { it[Keys.groupingMode] ?: "tree" }

    val expandedNodes: Flow<String> =
        context.dataStore.data.map { it[Keys.expandedNodes] ?: "" }

    val smsTariff: Flow<Int> =
        context.dataStore.data.map { it[Keys.tariff] ?: 0 }

    val defaultSubscriptionId: Flow<Int> =
        context.dataStore.data.map { it[Keys.defaultSubId] ?: -1 }

    suspend fun undoDelayOnce(): Int = undoDelaySeconds.first()

    suspend fun setUndoDelay(seconds: Int) {
        context.dataStore.edit { it[Keys.undoDelay] = seconds.coerceIn(0, 600) }
    }

    suspend fun setTheme(mode: String) {
        context.dataStore.edit { it[Keys.theme] = mode }
    }

    suspend fun setNotifications(enabled: Boolean) {
        context.dataStore.edit { it[Keys.notifications] = enabled }
    }

    suspend fun setDeliveryReports(enabled: Boolean) {
        context.dataStore.edit { it[Keys.deliveryReports] = enabled }
    }

    suspend fun setVibrate(enabled: Boolean) {
        context.dataStore.edit { it[Keys.vibrate] = enabled }
    }

    suspend fun setConfirmTwice(enabled: Boolean) {
        context.dataStore.edit { it[Keys.confirmTwice] = enabled }
    }

    suspend fun setGroupingMode(mode: String) {
        context.dataStore.edit { it[Keys.groupingMode] = mode }
    }

    suspend fun setExpandedNodes(nodes: Set<String>) {
        val value = if (nodes.isEmpty()) "-" else nodes.joinToString(",")
        context.dataStore.edit { it[Keys.expandedNodes] = value }
    }

    suspend fun setTariff(perPart: Int) {
        context.dataStore.edit { it[Keys.tariff] = perPart.coerceIn(0, 100_000) }
    }

    suspend fun setDefaultSubscription(id: Int) {
        context.dataStore.edit { it[Keys.defaultSubId] = id }
    }

    private fun draftKey(address: String) = stringPreferencesKey("draft_" + address)

    /** پیش‌نویس هر گفتگو جدا نگه داشته می‌شود تا بین مکالمه‌ها جابه‌جا نشود. */
    fun draft(address: String): Flow<String> =
        context.dataStore.data.map { it[draftKey(address)] ?: "" }

    suspend fun saveDraft(address: String, text: String) {
        context.dataStore.edit { prefs ->
            if (text.isEmpty()) prefs.remove(draftKey(address))
            else prefs[draftKey(address)] = text
        }
    }

    /** همه پیش‌نویس‌ها برای نمایش در فهرست گفتگوها. */
    fun allDrafts(): Flow<Map<String, String>> =
        context.dataStore.data.map { prefs ->
            prefs.asMap().entries
                .filter { it.key.name.startsWith("draft_") && it.value is String }
                .associate { it.key.name.removePrefix("draft_") to (it.value as String) }
        }

    suspend fun clearDraft(address: String) {
        context.dataStore.edit { it.remove(draftKey(address)) }
    }
}
