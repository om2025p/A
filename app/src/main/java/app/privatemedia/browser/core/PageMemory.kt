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

    fun galleryPage(site: String): Int = sp.getInt("gallery_page_$site", 0)

    fun setGalleryPage(site: String, value: Int) = sp.edit().putInt("gallery_page_$site", value).apply()

    fun galleryIndex(site: String): Int = sp.getInt("gallery_index_$site", 0)

    fun setGalleryIndex(site: String, value: Int) = sp.edit().putInt("gallery_index_$site", value).apply()

    fun videoPage(site: String): Int = sp.getInt("video_page_$site", 0)

    fun setVideoPage(site: String, value: Int) = sp.edit().putInt("video_page_$site", value).apply()

    fun videoIndex(site: String): Int = sp.getInt("video_index_$site", 0)

    fun setVideoIndex(site: String, value: Int) = sp.edit().putInt("video_index_$site", value).apply()
}
