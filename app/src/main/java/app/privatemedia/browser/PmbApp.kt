package app.privatemedia.browser

import android.app.Application
import app.privatemedia.browser.core.AdBlockEngine
import app.privatemedia.browser.core.BlockStats
import app.privatemedia.browser.core.ColorIndex
import app.privatemedia.browser.core.Favorites
import app.privatemedia.browser.core.Net
import app.privatemedia.browser.core.PageMemory
import app.privatemedia.browser.core.ScrollStore
import app.privatemedia.browser.core.Sites
import app.privatemedia.browser.core.WatchLater
import app.privatemedia.browser.core.Settings
import app.privatemedia.browser.search.SearchHub
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okio.Path.Companion.toPath
import java.io.File

class PmbApp : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()
        Net.init(this)
        Settings.init(this)
        AdBlockEngine.init(this)
        BlockStats.init(this)
        Favorites.init(this)
        WatchLater.init(this)
        PageMemory.init(this)
        Sites.init(this)
        PageMemory.migrateLegacy(Sites.activeId)
        ScrollStore.init(this)
        SearchHub.init(this)
        ColorIndex.init(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { Net.client })) }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache").absolutePath.toPath())
                    .maxSizeBytes(150L * 1024 * 1024)
                    .build()
            }
            .build()
}
