package ir.imana.messenger.data

import ir.imana.messenger.util.NoticeTimeout
import ir.imana.messenger.util.SpamDetector

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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

        /** دکمه «دستی» با ۰- نمایان می‌شود؛ بستن خودکار ندارد. */
        const val POPUP_MANUAL = 0
        val POPUP_CLOSE_OPTIONS = listOf(10, 20, 30, 45, 60, POPUP_MANUAL)
        const val DEFAULT_POPUP_CLOSE = 30
        const val EMPTY_LIST = "-"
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
        val selectedTab = longPreferencesKey("selected_tab")
        val expandedNodes = stringPreferencesKey("expanded_nodes")
        val popupEnabled = booleanPreferencesKey("popup_enabled")
        val popupClose = intPreferencesKey("popup_close_seconds")
        val autoBlockSpam = booleanPreferencesKey("auto_block_spam")
        val protectedKeywords = stringPreferencesKey("protected_keywords")
        val spamKeywords = stringPreferencesKey("spam_keywords")
        val spamScanDone = booleanPreferencesKey("spam_scan_done")
        val noticeTimeoutMessages = intPreferencesKey("notice_timeout_messages")
        val noticeTimeoutSpam = intPreferencesKey("notice_timeout_spam")
    }

    val autoBlockSpamEnabled: Flow<Boolean> =
        context.dataStore.data.map { it[Keys.autoBlockSpam] ?: true }

    val protectedKeywords: Flow<List<String>> =
        context.dataStore.data.map { prefs ->
            val raw = prefs[Keys.protectedKeywords] ?: return@map SpamDetector.DEFAULT_PROTECTED
            if (raw == EMPTY_LIST) emptyList() else raw.split(",").filter { it.isNotBlank() }
        }

    val spamKeywords: Flow<List<String>> =
        context.dataStore.data.map { prefs ->
            val raw = prefs[Keys.spamKeywords] ?: return@map emptyList<String>()
            if (raw == EMPTY_LIST) emptyList() else raw.split(",").filter { it.isNotBlank() }
        }

    val messageNoticeTimeout: Flow<Int> =
        context.dataStore.data.map {
            it[Keys.noticeTimeoutMessages] ?: NoticeTimeout.DEFAULT_MESSAGES
        }

    val spamNoticeTimeout: Flow<Int> =
        context.dataStore.data.map {
            it[Keys.noticeTimeoutSpam] ?: NoticeTimeout.DEFAULT_SPAM
        }

    suspend fun setMessageNoticeTimeout(seconds: Int) {
        context.dataStore.edit { it[Keys.noticeTimeoutMessages] = NoticeTimeout.sanitize(seconds) }
    }

    suspend fun setSpamNoticeTimeout(seconds: Int) {
        context.dataStore.edit { it[Keys.noticeTimeoutSpam] = NoticeTimeout.sanitize(seconds) }
    }

    val spamScanDone: Flow<Boolean> =
        context.dataStore.data.map { it[Keys.spamScanDone] ?: false }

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

    val selectedTab: Flow<Long> =
        context.dataStore.data.map { it[Keys.selectedTab] ?: -1L }

    val groupingMode: Flow<String> =
        context.dataStore.data.map { it[Keys.groupingMode] ?: "tree" }

    val expandedNodes: Flow<String> =
        context.dataStore.data.map { it[Keys.expandedNodes] ?: "" }

    val popupEnabled: Flow<Boolean> =
        context.dataStore.data.map { it[Keys.popupEnabled] ?: false }

    val popupCloseSeconds: Flow<Int> =
        context.dataStore.data.map { it[Keys.popupClose] ?: DEFAULT_POPUP_CLOSE }

    suspend fun popupEnabledOnce(): Boolean = popupEnabled.first()

    suspend fun popupCloseSecondsOnce(): Int = popupCloseSeconds.first()

    suspend fun setSelectedTab(id: Long?) {
        context.dataStore.edit { it[Keys.selectedTab] = id ?: -1L }
    }

    suspend fun setPopupEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.popupEnabled] = enabled }
    }

    suspend fun setPopupCloseSeconds(seconds: Int) {
        val value = if (seconds <= 0) POPUP_MANUAL else seconds.coerceIn(5, 300)
        context.dataStore.edit { it[Keys.popupClose] = value }
    }

    val smsTariff: Flow<Int> =
        context.dataStore.data.map { it[Keys.tariff] ?: 0 }

    val defaultSubscriptionId: Flow<Int> =
        context.dataStore.data.map { it[Keys.defaultSubId] ?: -1 }

    suspend fun undoDelayOnce(): Int = undoDelaySeconds.first()

    suspend fun setAutoBlockSpam(enabled: Boolean) {
        context.dataStore.edit { it[Keys.autoBlockSpam] = enabled }
    }

    suspend fun addProtectedKeyword(keyword: String) {
        val clean = keyword.trim().replace(",", " ")
        if (clean.isEmpty()) return
        val current = protectedKeywords.first()
        if (current.any { it.equals(clean, ignoreCase = true) }) return
        writeList(Keys.protectedKeywords, current + clean)
    }

    suspend fun removeProtectedKeyword(keyword: String) {
        writeList(Keys.protectedKeywords, protectedKeywords.first().filterNot { it == keyword })
    }

    suspend fun addSpamKeyword(keyword: String) {
        val clean = keyword.trim().replace(",", " ")
        if (clean.isEmpty()) return
        val current = spamKeywords.first()
        if (current.any { it.equals(clean, ignoreCase = true) }) return
        writeList(Keys.spamKeywords, current + clean)
    }

    suspend fun removeSpamKeyword(keyword: String) {
        writeList(Keys.spamKeywords, spamKeywords.first().filterNot { it == keyword })
    }

    suspend fun markSpamScanDone() {
        context.dataStore.edit { it[Keys.spamScanDone] = true }
    }

    private suspend fun writeList(key: Preferences.Key<String>, values: List<String>) {
        val csv = if (values.isEmpty()) EMPTY_LIST else values.joinToString(",")
        context.dataStore.edit { it[key] = csv }
    }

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
