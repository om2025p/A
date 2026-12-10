package app.privatemedia.browser.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

const val DEFAULT_HOME = "https://kir2kos.net/iranian-sexy-images-gallery/"
const val SITE_HOST = "kir2kos.net"

private val Context.settingsStore by preferencesDataStore(name = "pmb_settings")

data class Prefs(
    val adblockEnabled: Boolean = true,
    val thumbWidth: Int = 360,
    val prefetch: Boolean = true,
    val memorySaver: Boolean = false,
    val autoplay: Boolean = false,
    val ageConfirmed: Boolean = false,
    val blocklistUrl: String = "",
    val blocklistVersion: String = "builtin-1",
    val externalLinksInApp: Boolean = false,
    val saveScroll: Boolean = true,
    val homeUrl: String = DEFAULT_HOME,
)

object Settings {
    private lateinit var app: Context

    private val K_AD = booleanPreferencesKey("adblock")
    private val K_THUMB = intPreferencesKey("thumb_width")
    private val K_PREFETCH = booleanPreferencesKey("prefetch")
    private val K_SAVER = booleanPreferencesKey("memory_saver")
    private val K_AUTOPLAY = booleanPreferencesKey("autoplay")
    private val K_AGE = booleanPreferencesKey("age_confirmed")
    private val K_LIST_URL = stringPreferencesKey("blocklist_url")
    private val K_LIST_VER = stringPreferencesKey("blocklist_version")
    private val K_EXT = booleanPreferencesKey("external_in_app")
    private val K_SCROLL = booleanPreferencesKey("save_scroll")

    fun init(context: Context) {
        app = context.applicationContext
    }

    val flow: Flow<Prefs>
        get() = app.settingsStore.data.map { p ->
            Prefs(
                adblockEnabled = p[K_AD] ?: true,
                thumbWidth = p[K_THUMB] ?: 360,
                prefetch = p[K_PREFETCH] ?: true,
                memorySaver = p[K_SAVER] ?: false,
                autoplay = p[K_AUTOPLAY] ?: false,
                ageConfirmed = p[K_AGE] ?: false,
                blocklistUrl = p[K_LIST_URL] ?: "",
                blocklistVersion = p[K_LIST_VER] ?: "builtin-1",
                externalLinksInApp = p[K_EXT] ?: false,
                saveScroll = p[K_SCROLL] ?: true,
            )
        }

    suspend fun setAdblock(v: Boolean) = app.settingsStore.edit { it[K_AD] = v }
    suspend fun setThumbWidth(v: Int) = app.settingsStore.edit { it[K_THUMB] = v }
    suspend fun setPrefetch(v: Boolean) = app.settingsStore.edit { it[K_PREFETCH] = v }
    suspend fun setMemorySaver(v: Boolean) = app.settingsStore.edit { it[K_SAVER] = v }
    suspend fun setAutoplay(v: Boolean) = app.settingsStore.edit { it[K_AUTOPLAY] = v }
    suspend fun setAgeConfirmed(v: Boolean) = app.settingsStore.edit { it[K_AGE] = v }
    suspend fun setBlocklistUrl(v: String) = app.settingsStore.edit { it[K_LIST_URL] = v }
    suspend fun setBlocklistVersion(v: String) = app.settingsStore.edit { it[K_LIST_VER] = v }
    suspend fun setExternalInApp(v: Boolean) = app.settingsStore.edit { it[K_EXT] = v }
    suspend fun setSaveScroll(v: Boolean) = app.settingsStore.edit { it[K_SCROLL] = v }

    /** Overwrites every stored key, used by backup restore. */
    suspend fun replaceAll(p: Prefs) = app.settingsStore.edit { e ->
        e[K_AD] = p.adblockEnabled
        e[K_THUMB] = p.thumbWidth.coerceIn(160, 1280)
        e[K_PREFETCH] = p.prefetch
        e[K_SAVER] = p.memorySaver
        e[K_AUTOPLAY] = p.autoplay
        e[K_AGE] = p.ageConfirmed
        e[K_LIST_URL] = p.blocklistUrl
        e[K_LIST_VER] = p.blocklistVersion
        e[K_EXT] = p.externalLinksInApp
        e[K_SCROLL] = p.saveScroll
    }

    suspend fun reset() = app.settingsStore.edit { it.clear() }
}
