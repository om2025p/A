package app.privatemedia.browser.video

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import app.privatemedia.browser.R
import app.privatemedia.browser.core.Favorite
import app.privatemedia.browser.core.FavoriteKind
import app.privatemedia.browser.core.ColorIndex
import app.privatemedia.browser.core.Favorites
import app.privatemedia.browser.core.Prefs
import app.privatemedia.browser.core.VideoMeta
import app.privatemedia.browser.core.WatchLater
import app.privatemedia.browser.ui.MediaActionsDialog
import app.privatemedia.browser.core.PageMemory
import app.privatemedia.browser.core.SearchMatch
import app.privatemedia.browser.core.SearchParser
import java.util.Locale
import app.privatemedia.browser.core.Sites
import app.privatemedia.browser.gallery.WordPressApi
import app.privatemedia.browser.ui.PageJumpChip
import app.privatemedia.browser.search.SearchHub
import app.privatemedia.browser.ui.HiddenSearch
import app.privatemedia.browser.ui.StarButton
import app.privatemedia.browser.ui.WatchLaterButton
import app.privatemedia.browser.ui.copyLink
import app.privatemedia.browser.ui.shareLink
import app.privatemedia.browser.web.findActivity
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VideoController {
    private val site = Sites.active
    private val siteId = site.id
    private val engine = Sites.engineOf(site)

    var videos by mutableStateOf(videosBySite[siteId] ?: emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var end by mutableStateOf(endBySite[siteId] ?: false)
        private set
    var pageNumber by mutableStateOf(startPage())
        private set

    /** Index in [videos] where the last loaded page starts; used to keep the scroll offset. */
    var lastPageStart by mutableStateOf(0)
        private set

    private var page = startPage()

    fun siteId(): String = siteId

    private fun startPage(): Int = pageBySite[siteId] ?: PageMemory.videoPage(siteId).coerceAtLeast(1)

    /** One archive page, used by the global search crawl. */
    suspend fun fetchPage(target: Int): List<VideoCard> = fetch(target)

    private suspend fun fetch(target: Int): List<VideoCard> = try {
        if (engine == Sites.KIND_WORDPRESS) {
            WordPressApi.videos(site.url, target)
        } else {
            VideoApi.page(target, VideoApi.PAGE_SIZE)
        }
    } catch (e: IOException) {
        // A WordPress archive answers 404 once past the last page.
        if (engine == Sites.KIND_WORDPRESS && e.message?.contains("HTTP 404") == true) emptyList() else throw e
    }

    /** Loads the remembered page after a cold start. A network failure keeps that page. */
    suspend fun restoreOrLoad() {
        if (videos.isNotEmpty()) return
        if (page <= 1) {
            jumpTo(1)?.let { error = it }
            return
        }
        val message = jumpTo(page)
        if (message == null) return
        // Only a page the site no longer has justifies starting over; a network error must not
        // overwrite the remembered page.
        if (message.startsWith("صفحهٔ")) jumpTo(1)?.let { error = it } else error = message
    }

    /** Retries whatever failed: the empty grid reloads its page, a partial grid its next page. */
    suspend fun retry() {
        if (videos.isEmpty()) restoreOrLoad() else loadNext()
    }

    suspend fun loadNext() {
        if (loading || end) return
        loading = true
        error = null
        try {
            val next = fetch(page + 1)
            if (next.isEmpty()) {
                end = true
            } else {
                lastPageStart = videos.size
                page += 1
                pageNumber = page
                videos = (videos + next).distinctBy { it.url }
            }
        } catch (e: Exception) {
            error = "بارگذاری ویدیوها ناموفق بود: ${e.message ?: "خطای شبکه"}"
        } finally {
            loading = false
            remember()
        }
    }

    /** Replaces the grid with [target] and returns null on success, or a Persian error message. */
    suspend fun jumpTo(target: Int): String? {
        if (target < 1) return "شماره صفحه نامعتبر است"
        if (loading) return "در حال بارگذاری است، کمی بعد دوباره تلاش کنید"
        loading = true
        error = null
        return try {
            val next = fetch(target)
            if (next.isEmpty()) {
                "صفحهٔ $target وجود ندارد"
            } else {
                videos = next
                page = target
                pageNumber = target
                lastPageStart = 0
                end = false
                null
            }
        } catch (e: Exception) {
            "بارگذاری صفحه ناموفق بود: ${e.message ?: "خطای شبکه"}"
        } finally {
            loading = false
            remember()
        }
    }

    private fun remember() {
        videosBySite[siteId] = videos
        pageBySite[siteId] = page
        endBySite[siteId] = end
        PageMemory.setVideoPage(siteId, page)
    }

    // Keeps each site's loaded pages alive across tab and site switches, so returning to a
    // site restores the same grid instead of refetching page 1.
    private companion object {
        val videosBySite = mutableMapOf<String, List<VideoCard>>()
        val pageBySite = mutableMapOf<String, Int>()
        val endBySite = mutableMapOf<String, Boolean>()
    }
}

@Composable
fun VideoScreen(prefs: Prefs) {
    val ctx = LocalContext.current
    val controller = remember(Sites.activeId) { VideoController() }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    var playing by remember { mutableStateOf<VideoCard?>(null) }
    var menuFor by remember { mutableStateOf<VideoCard?>(null) }
    val global = remember(Sites.activeId) { SearchHub.videoTask(controller.siteId()) }
    var query by remember { mutableStateOf(global.query) }
    var activeQuery by remember { mutableStateOf(global.query) }
    val search = remember(activeQuery) { SearchParser.parse(activeQuery) }
    val local = remember(controller.videos, search, Favorites.items, WatchLater.items) {
        if (search.isEmpty) controller.videos
        else controller.videos.filter { video -> matchesVideo(video, search) }
    }
    val visible = remember(local, global.results, search) {
        if (search.isEmpty) local else (local + global.results).distinctBy { it.url }
    }
    val ranked = remember(visible, search) {
        if (search.isEmpty) visible else visible.sortedByDescending { scoreOf(it, search) }
    }

    LaunchedEffect(activeQuery) {
        if (search.isEmpty) {
            if (global.query.isNotEmpty()) global.clear()
            return@LaunchedEffect
        }
        if (global.query == query &&
            (global.running || global.complete || global.error != null || global.results.isNotEmpty())
        ) return@LaunchedEffect
        global.query = activeQuery
        global.start(
            fetch = { page -> fetchForSearch(page, controller, search) },
            match = { video -> matchesVideo(video, search) },
            pages = if (search.color != null) COLOR_PAGES else 2000,
        )
    }

    LaunchedEffect(Unit) {
        controller.restoreOrLoad()
    }

    var scrollRestored by remember(Sites.activeId) { mutableStateOf(false) }
    LaunchedEffect(controller.videos.size) {
        if (!scrollRestored && controller.videos.isNotEmpty()) {
            val saved = PageMemory.videoIndex(controller.siteId()).coerceIn(0, controller.videos.size - 1)
            if (saved > 0) gridState.scrollToItem(saved)
            scrollRestored = true
        }
    }

    LaunchedEffect(gridState, search) {
        if (!search.isEmpty) return@LaunchedEffect
        snapshotFlow { gridState.firstVisibleItemIndex }.collectLatest { index ->
            delay(700)
            // Stored relative to the last loaded page, which is what a cold start re-fetches.
            PageMemory.setVideoIndex(controller.siteId(), (index - controller.lastPageStart).coerceAtLeast(0))
        }
    }

    LaunchedEffect(gridState, search) {
        if (!search.isEmpty) return@LaunchedEffect
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collectLatest { last ->
                if (controller.videos.isNotEmpty() && last >= controller.videos.size - 7) {
                    controller.loadNext()
                }
            }
    }

    LaunchedEffect(query) { if (query.isNotBlank()) gridState.scrollToItem(0) }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            contentPadding = PaddingValues(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(ranked.size, key = { ranked[it].url }) { index ->
                val video = ranked[index]
                VideoCell(
                    video = video,
                    starred = Favorites.isFavorite(FavoriteKind.Video, video.url),
                    saved = WatchLater.isSaved(FavoriteKind.Video, video.url),
                    onToggleStar = { Favorites.toggle(video.toFavorite()) },
                    onToggleSaved = { WatchLater.toggle(video.toFavorite()) },
                    onClick = { playing = video },
                    onLongClick = { menuFor = video },
                )
            }
            if (!search.isEmpty && visible.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        if (global.running) "در حال جستجو در آرشیو…"
                        else "چیزی با این جستجو پیدا نشد. عبارت دیگر یا پاک‌کردن فیلترها را امتحان کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    )
                }
            }
            if (controller.loading) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }
                }
            }
            controller.error?.let { message ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(message, style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { scope.launch { controller.retry() } }) { Text("تلاش مجدد") }
                    }
                }
            }
        }

        if (search.isEmpty) PageJumpChip(
            currentPage = controller.pageNumber,
            scrolling = gridState.isScrollInProgress,
            perPage = VideoApi.PAGE_SIZE,
            onJump = { page -> controller.jumpTo(page) },
            onJumped = { scope.launch { gridState.scrollToItem(0) } },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp),
        )

        HiddenSearch(
            query = query,
            onQueryChange = {
                query = it
                if (it.isBlank()) activeQuery = ""
            },
            onSearch = {
                if (query == activeQuery && global.query == query) {
                    global.start(
                        fetch = { page -> fetchForSearch(page, controller, search) },
                        match = { video -> matchesVideo(video, search) },
                        pages = if (search.color != null) COLOR_PAGES else 2000,
                    )
                }
                activeQuery = query
            },
            resultCount = visible.size,
            pending = query != activeQuery,
            scanning = global.running,
            scannedPages = global.page,
            scannedItems = global.scanned,
            complete = global.complete,
            onStop = { global.cancel() },
            onMore = {
                global.start(
                    fetch = { page -> fetchForSearch(page, controller, search) },
                    match = { video -> matchesVideo(video, search) },
                    fromPage = global.page + 1,
                    pages = if (search.color != null) COLOR_PAGES else 2000,
                )
            },
            showHd = true,
            showQuality = true,
            showColors = true,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 14.dp),
        )

        playing?.let { video ->
            PlayerScreen(video = video, autoplay = prefs.autoplay, onClose = { playing = null })
        }

        menuFor?.let { video ->
            MediaActionsDialog(
                title = video.title.ifBlank { "ویدیو" },
                starred = Favorites.isFavorite(FavoriteKind.Video, video.url),
                savedForLater = WatchLater.isSaved(FavoriteKind.Video, video.url),
                onCopyLink = { copyLink(ctx, video.url) },
                onCopyDirect = {
                    scope.launch {
                        val meta = withContext(Dispatchers.IO) { VideoApi.resolveAny(video.url) }
                        if (meta != null) {
                            copyLink(ctx, meta.streamUrl, "لینک فایل کپی شد")
                        } else {
                            android.widget.Toast
                                .makeText(ctx, "لینک مستقیم پیدا نشد", android.widget.Toast.LENGTH_SHORT)
                                .show()
                        }
                    }
                },
                onShare = { shareLink(ctx, video.url) },
                onToggleStar = { Favorites.toggle(video.toFavorite()) },
                onToggleSaved = { WatchLater.toggle(video.toFavorite()) },
                onDismiss = { menuFor = null },
            )
        }
    }
}

internal fun haystack(video: VideoCard): String =
    video.title + " " + video.url + " " + video.quality + " " + video.duration

internal fun matchesVideo(video: VideoCard, search: app.privatemedia.browser.core.SearchQuery): Boolean {
    search.color?.let { wanted ->
        if (ColorIndex.cached(ColorIndex.videoKey(video.url)) != wanted) return false
    }
    return SearchMatch.matches(
        query = search,
        haystack = haystack(video),
        starred = Favorites.isFavorite(FavoriteKind.Video, video.url),
        saved = WatchLater.isSaved(FavoriteKind.Video, video.url),
        hd = video.quality.contains("HD", ignoreCase = true) ||
            video.quality.contains("1080") || video.quality.contains("720"),
        durationSec = SearchMatch.durationSeconds(video.duration),
        likes = SearchParser.count(video.likes),
        views = SearchParser.count(video.views),
        quality = video.quality,
    )
}

internal fun scoreOf(video: VideoCard, search: app.privatemedia.browser.core.SearchQuery): Int =
    SearchMatch.score(haystack(video), search)

/** Video pages hold 24 cards, so 24 pages is about the same picture budget as the gallery pass. */
internal const val COLOR_PAGES = 24

internal suspend fun fetchForSearch(
    page: Int,
    controller: VideoController,
    search: app.privatemedia.browser.core.SearchQuery,
): List<VideoCard> {
    val videos = controller.fetchPage(page)
    if (search.color != null) {
        ColorIndex.annotate(videos.map { ColorIndex.videoKey(it.url) to it.thumb })
    }
    return videos
}

private fun VideoCard.toFavorite() = Favorite(
    kind = FavoriteKind.Video,
    key = url,
    mediaUrl = url,
    thumb = thumb,
    title = title,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoCell(
    video: VideoCard,
    starred: Boolean,
    saved: Boolean,
    onToggleStar: () -> Unit,
    onToggleSaved: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val ctx = LocalContext.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(ctx).data(video.thumb).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (video.duration.isNotBlank()) {
                    Text(
                        video.duration,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .background(Color(0xCC000000), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
                if (video.quality.isNotBlank()) {
                    Text(
                        video.quality,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .background(Color(0xCC000000), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .background(Color(0x99000000), CircleShape)
                ) {
                    StarButton(
                        starred = starred,
                        onClick = onToggleStar,
                        tint = if (starred) Color(0xFFFFC107) else Color.White,
                    )
                }
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                        .background(Color(0x99000000), CircleShape)
                ) {
                    WatchLaterButton(
                        saved = saved,
                        onClick = onToggleSaved,
                        tint = if (saved) Color(0xFF4FC3F7) else Color.White,
                    )
                }
            }
            Text(
                video.title,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(8.dp),
            )
        }
    }
}

@Composable
fun PlayerScreen(video: VideoCard, autoplay: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx.findActivity()

    var meta by remember { mutableStateOf<VideoMeta?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var stream by remember { mutableStateOf<String?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var zoomController by remember { mutableStateOf<PlayerZoom?>(null) }

    LaunchedEffect(video.url) {
        loading = true
        error = null
        val resolved = withContext(Dispatchers.IO) { VideoApi.resolveAny(video.url) }
        if (resolved == null) {
            error = "آدرس پخش این ویدیو پیدا نشد."
        } else {
            meta = resolved
            stream = resolved.streamUrl
        }
        loading = false
    }

    val player = remember {
        ExoPlayer.Builder(ctx).build().apply { playWhenReady = autoplay }
    }

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                error = "پخش ناموفق بود (${e.errorCodeName})."
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(stream) {
        val s = stream ?: return@LaunchedEffect
        val position = player.currentPosition
        player.setMediaItem(MediaItem.fromUri(s))
        if (position > 0) player.seekTo(position)
        player.prepare()
    }

    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { context ->
                    val view = LayoutInflater.from(context)
                        .inflate(R.layout.view_player, null, false) as PlayerView
                    view.player = player
                    view.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    view.layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    PlayerZoom(view) { zoom = it }.also {
                        it.attach()
                        zoomController = it
                    }
                    view
                },
                modifier = Modifier.fillMaxSize(),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "بستن", tint = Color.White)
                }
                Text(
                    video.title,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { copyLink(ctx, video.url) }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "کپی لینک", tint = Color.White)
                }
                val starred = Favorites.isFavorite(FavoriteKind.Video, video.url)
                StarButton(
                    starred = starred,
                    onClick = { Favorites.toggle(video.toFavorite()) },
                    tint = if (starred) Color(0xFFFFC107) else Color.White,
                )
                val savedLater = WatchLater.isSaved(FavoriteKind.Video, video.url)
                WatchLaterButton(
                    saved = savedLater,
                    onClick = { WatchLater.toggle(video.toFavorite()) },
                    tint = if (savedLater) Color(0xFF4FC3F7) else Color.White,
                )
                meta?.downloadUrl?.let { url ->
                    IconButton(onClick = {
                        download(ctx, url, video.title)
                    }) {
                        Icon(Icons.Default.Download, contentDescription = "دانلود", tint = Color.White)
                    }
                }
            }

            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White,
                )
            }

            error?.let { message ->
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(message, color = Color.White)
                    Button(onClick = {
                        error = null
                        val target = stream ?: meta?.streamUrl
                        if (target != null) {
                            player.setMediaItem(MediaItem.fromUri(target))
                            player.prepare()
                        }
                    }) { Text("تلاش مجدد") }
                }
            }

            if (zoom > 1.01f) {
                Surface(
                    color = Color(0xCC000000),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(10.dp),
                ) {
                    Text(
                        text = "×" + String.format(Locale.US, "%.1f", zoom),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .clickable { zoomController?.reset() }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            val qualities = meta?.qualities.orEmpty()
            if (qualities.size > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    qualities.forEach { (height, url) ->
                        AssistChip(
                            onClick = { stream = url },
                            label = { Text("${height}p") },
                        )
                    }
                }
            }
        }
    }
}

private fun download(ctx: Context, url: String, title: String) {
    val safe = title.replace(Regex("[^\\p{L}\\p{N}]+"), "_").take(40).ifBlank { "video" }
    val fileName = "$safe-${System.currentTimeMillis()}.mp4"
    val request = DownloadManager.Request(Uri.parse(url))
        .setTitle(title)
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalFilesDir(ctx, Environment.DIRECTORY_DOWNLOADS, fileName)
    (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
}
