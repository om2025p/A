package app.privatemedia.browser.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupSettings(
    val adblockEnabled: Boolean = true,
    val thumbWidth: Int = 360,
    val prefetch: Boolean = true,
    val memorySaver: Boolean = false,
    val autoplay: Boolean = false,
    val externalLinksInApp: Boolean = false,
    val saveScroll: Boolean = true,
    val blocklistUrl: String = "",
    val blocklistVersion: String = "builtin-1",
    val ageConfirmed: Boolean = false,
)

@Serializable
data class BackupStats(
    val ads: Long = 0,
    val trackers: Long = 0,
    val popups: Long = 0,
)

/**
 * Everything the app owns except caches and files handed to DownloadManager, which live
 * outside the app and are not part of a backup.
 */
@Serializable
data class BackupPayload(
    val schema: Int = BackupCodec.SCHEMA,
    val appVersion: String = "",
    val createdAt: Long = 0,
    val settings: BackupSettings = BackupSettings(),
    val favorites: List<Favorite> = emptyList(),
    val watchLater: List<Favorite> = emptyList(),
    val blockStats: BackupStats = BackupStats(),
    val sites: List<Site> = emptyList(),
    val activeSiteId: String = "",
)

object BackupCodec {
    const val SCHEMA = 3

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun encode(payload: BackupPayload): String = json.encodeToString(payload)

    fun decode(raw: String?): BackupPayload? {
        if (raw.isNullOrBlank()) return null
        val parsed = runCatching { json.decodeFromString<BackupPayload>(raw) }.getOrNull() ?: return null
        if (parsed.schema !in 1..SCHEMA) return null
        return parsed
    }

    fun snapshot(
        prefs: Prefs,
        favorites: List<Favorite>,
        watchLater: List<Favorite> = emptyList(),
        stats: BackupStats,
        appVersion: String,
        now: Long,
        sites: List<Site> = emptyList(),
        activeSiteId: String = "",
    ): BackupPayload = BackupPayload(
        appVersion = appVersion,
        createdAt = now,
        settings = settingsOf(prefs),
        favorites = favorites,
        watchLater = watchLater,
        blockStats = stats,
        sites = sites,
        activeSiteId = activeSiteId,
    )

    fun settingsOf(prefs: Prefs): BackupSettings = BackupSettings(
        adblockEnabled = prefs.adblockEnabled,
        thumbWidth = prefs.thumbWidth,
        prefetch = prefs.prefetch,
        memorySaver = prefs.memorySaver,
        autoplay = prefs.autoplay,
        externalLinksInApp = prefs.externalLinksInApp,
        saveScroll = prefs.saveScroll,
        blocklistUrl = prefs.blocklistUrl,
        blocklistVersion = prefs.blocklistVersion,
        ageConfirmed = prefs.ageConfirmed,
    )

    fun toPrefs(settings: BackupSettings): Prefs = Prefs(
        adblockEnabled = settings.adblockEnabled,
        thumbWidth = settings.thumbWidth.coerceIn(160, 1280),
        prefetch = settings.prefetch,
        memorySaver = settings.memorySaver,
        autoplay = settings.autoplay,
        ageConfirmed = settings.ageConfirmed,
        blocklistUrl = settings.blocklistUrl,
        blocklistVersion = settings.blocklistVersion,
        externalLinksInApp = settings.externalLinksInApp,
        saveScroll = settings.saveScroll,
        homeUrl = DEFAULT_HOME,
    )
}
