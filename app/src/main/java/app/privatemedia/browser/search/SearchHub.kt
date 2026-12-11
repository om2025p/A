package app.privatemedia.browser.search

import android.content.Context
import app.privatemedia.browser.core.GlobalSearch
import app.privatemedia.browser.gallery.PhotoItem
import app.privatemedia.browser.video.VideoCard

/**
 * Process-wide owner of search tasks. Tasks live here rather than in a composable scope, so a
 * crawl keeps running while the user is on another tab or outside the app.
 */
object SearchHub {

    private var appContext: Context? = null

    var active: GlobalSearch<*>? = null
        private set

    private val photoTasks = mutableMapOf<String, GlobalSearch<PhotoItem>>()
    private val videoTasks = mutableMapOf<String, GlobalSearch<VideoCard>>()

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun photoTask(siteId: String): GlobalSearch<PhotoItem> =
        photoTasks.getOrPut(siteId) { GlobalSearch(keyOf = { it.id }, label = "جستجوی عکس‌ها") }

    fun videoTask(siteId: String): GlobalSearch<VideoCard> =
        videoTasks.getOrPut(siteId) { GlobalSearch(keyOf = { it.url }, label = "جستجوی ویدیوها") }

    fun attach(task: GlobalSearch<*>) {
        // One crawl at a time keeps the connection count and the notification honest.
        active?.takeIf { it !== task }?.cancel()
        active = task
        appContext?.let { SearchService.start(it, task.label) }
    }

    fun detach(task: GlobalSearch<*>) {
        if (active === task) {
            active = null
            appContext?.let { SearchService.stop(it) }
        }
    }
}
