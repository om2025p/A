package app.privatemedia.browser.core

import android.content.Context
import android.content.SharedPreferences

/** Last gallery/video page and scroll offset, so leaving the app does not reset the grid. */
object PageMemory {
    private const val PREFS = "pmb_pages"

    private lateinit var sp: SharedPreferences

    fun init(context: Context) {
        sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    /**
     * 1.8.0 stored one shared page per grid; 1.9.0 moved to per-site keys. Copy the old values
     * into the active site once so updating the app does not send the user back to page 1.
     */
    fun migrateLegacy(activeSite: String) {
        val editor = sp.edit()
        var changed = false
        listOf("gallery_page", "gallery_index", "video_page", "video_index").forEach { legacy ->
            val target = "${legacy}_$activeSite"
            if (!sp.contains(target) && sp.contains(legacy)) {
                editor.putInt(target, sp.getInt(legacy, 0))
                changed = true
            }
        }
        if (changed) editor.apply()
    }

    fun galleryPage(site: String): Int = sp.getInt("gallery_page_$site", 0)

    fun setGalleryPage(site: String, value: Int) = sp.edit().putInt("gallery_page_$site", value).apply()

    fun galleryIndex(site: String): Int = sp.getInt("gallery_index_$site", 0)

    fun setGalleryIndex(site: String, value: Int) = sp.edit().putInt("gallery_index_$site", value).apply()

    fun videoPage(site: String): Int = sp.getInt("video_page_$site", 0)

    fun setVideoPage(site: String, value: Int) = sp.edit().putInt("video_page_$site", value).apply()

    fun videoIndex(site: String): Int = sp.getInt("video_index_$site", 0)

    fun setVideoIndex(site: String, value: Int) = sp.edit().putInt("video_index_$site", value).apply()
}
