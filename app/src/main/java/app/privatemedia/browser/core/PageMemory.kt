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

    fun galleryPage(): Int = sp.getInt("gallery_page", 0)

    fun setGalleryPage(value: Int) = sp.edit().putInt("gallery_page", value).apply()

    fun galleryIndex(): Int = sp.getInt("gallery_index", 0)

    fun setGalleryIndex(value: Int) = sp.edit().putInt("gallery_index", value).apply()

    fun videoPage(): Int = sp.getInt("video_page", 0)

    fun setVideoPage(value: Int) = sp.edit().putInt("video_page", value).apply()

    fun videoIndex(): Int = sp.getInt("video_index", 0)

    fun setVideoIndex(value: Int) = sp.edit().putInt("video_index", value).apply()
}
