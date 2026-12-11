package app.privatemedia.browser.gallery

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.privatemedia.browser.core.Favorite
import app.privatemedia.browser.core.FavoriteKind
import app.privatemedia.browser.core.ColorIndex
import app.privatemedia.browser.core.Favorites
import app.privatemedia.browser.core.MediaUrlRewriter
import app.privatemedia.browser.core.PageMemory
import app.privatemedia.browser.core.SearchMatch
import app.privatemedia.browser.core.SearchParser
import app.privatemedia.browser.core.Sites
import app.privatemedia.browser.core.WatchLater
import app.privatemedia.browser.core.Prefs
import app.privatemedia.browser.ui.MediaActionsDialog
import app.privatemedia.browser.ui.PageJumpChip
import app.privatemedia.browser.search.SearchHub
import app.privatemedia.browser.ui.HiddenSearch
import app.privatemedia.browser.ui.StarButton
import app.privatemedia.browser.ui.WatchLaterButton
import app.privatemedia.browser.ui.copyLink
import app.privatemedia.browser.ui.shareLink
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import kotlinx.coroutines.delay
import java.io.IOException
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class GalleryController {
    private val site = Sites.active
    private val siteId = site.id
    private val engine = Sites.engineOf(site)

    var items by mutableStateOf(itemsBySite[siteId] ?: emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var end by mutableStateOf(endBySite[siteId] ?: false)
        private set
    var pageNumber by mutableStateOf(startPage())
        private set

    /** Index in [items] where the last loaded page starts; used to keep the scroll offset. */
    var lastPageStart by mutableStateOf(0)
        private set

    private var page = startPage()

    fun siteId(): String = siteId

    private fun startPage(): Int = pageBySite[siteId] ?: PageMemory.galleryPage(siteId).coerceAtLeast(1)

    private suspend fun fetch(target: Int): List<PhotoItem> = try {
        if (engine == Sites.KIND_WORDPRESS) {
            WordPressApi.photos(site.url, target)
        } else {
            GalleryApi.page(target, GalleryApi.PAGE_SIZE)
        }
    } catch (e: IOException) {
        // A WordPress archive answers 404 once past the last page.
        if (engine == Sites.KIND_WORDPRESS && e.message?.contains("HTTP 404") == true) emptyList() else throw e
    }

    /** One archive page, used by the global search crawl. */
    suspend fun fetchPage(target: Int): List<PhotoItem> = fetch(target)

    /** Loads the remembered page after a cold start. A network failure keeps that page. */
    suspend fun restoreOrLoad() {
        if (items.isNotEmpty()) return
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
        if (items.isEmpty()) restoreOrLoad() else loadNext()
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
                lastPageStart = items.size
                page += 1
                pageNumber = page
                items = (items + next).distinctBy { it.id }
            }
        } catch (e: Exception) {
            error = "بارگذاری گالری ناموفق بود: ${e.message ?: "خطای شبکه"}"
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
                items = next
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
        itemsBySite[siteId] = items
        pageBySite[siteId] = page
        endBySite[siteId] = end
        PageMemory.setGalleryPage(siteId, page)
    }

    // Keeps each site's loaded pages alive across tab and site switches, so returning to a
    // site restores the same grid instead of refetching page 1.
    private companion object {
        val itemsBySite = mutableMapOf<String, List<PhotoItem>>()
        val pageBySite = mutableMapOf<String, Int>()
        val endBySite = mutableMapOf<String, Boolean>()
    }
}

@Composable
fun GalleryScreen(prefs: Prefs) {
    val ctx = LocalContext.current
    val controller = remember(Sites.activeId) { GalleryController() }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    var openIndex by remember { mutableStateOf<Int?>(null) }
    var menuFor by remember { mutableStateOf<PhotoItem?>(null) }
    val global = remember(Sites.activeId) { SearchHub.photoTask(controller.siteId()) }
    var query by remember { mutableStateOf(global.query) }
    var activeQuery by remember { mutableStateOf(global.query) }
    val search = remember(activeQuery) { SearchParser.parse(activeQuery) }
    val local = remember(controller.items, search, Favorites.items, WatchLater.items) {
        if (search.isEmpty) controller.items
        else controller.items.filter { item -> matches(item, search) }
    }
    val visible = remember(local, global.results, search) {
        if (search.isEmpty) local else (local + global.results).distinctBy { it.id }
    }
    val ranked = remember(visible, search) {
        if (search.isEmpty) visible else visible.sortedByDescending { scoreOf(it, search) }
    }

    LaunchedEffect(activeQuery) {
        if (search.isEmpty) {
            if (global.query.isNotEmpty()) global.clear()
            return@LaunchedEffect
        }
        // Returning to this screen with a crawl still running must not restart it.
        if (global.query == activeQuery) return@LaunchedEffect
        global.query = activeQuery
        global.start(
            fetch = { page -> fetchForSearch(page, controller, search) },
            match = { item -> matches(item, search) },
            pages = if (search.color != null) COLOR_PAGES else 2000,
        )
    }

    LaunchedEffect(Unit) {
        controller.restoreOrLoad()
    }

    var scrollRestored by remember(Sites.activeId) { mutableStateOf(false) }
    LaunchedEffect(controller.items.size) {
        if (!scrollRestored && controller.items.isNotEmpty()) {
            val saved = PageMemory.galleryIndex(controller.siteId()).coerceIn(0, controller.items.size - 1)
            if (saved > 0) gridState.scrollToItem(saved)
            scrollRestored = true
        }
    }

    LaunchedEffect(gridState, search) {
        if (!search.isEmpty) return@LaunchedEffect
        snapshotFlow { gridState.firstVisibleItemIndex }.collectLatest { index ->
            delay(700)
            // Stored relative to the last loaded page, which is what a cold start re-fetches.
            PageMemory.setGalleryIndex(controller.siteId(), (index - controller.lastPageStart).coerceAtLeast(0))
        }
    }

    LaunchedEffect(gridState, search) {
        if (!search.isEmpty) return@LaunchedEffect
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collectLatest { last ->
                if (controller.items.isNotEmpty() && last >= controller.items.size - 9) {
                    controller.loadNext()
                }
            }
    }

    LaunchedEffect(query) { if (query.isNotBlank()) gridState.scrollToItem(0) }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = gridState,
            contentPadding = PaddingValues(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(ranked.size, key = { ranked[it].id }) { index ->
                val item = ranked[index]
                PhotoCell(
                    item = item,
                    width = prefs.thumbWidth,
                    starred = Favorites.isFavorite(FavoriteKind.Photo, item.pageUrl()),
                    saved = WatchLater.isSaved(FavoriteKind.Photo, item.pageUrl()),
                    onToggleStar = { Favorites.toggle(item.toFavorite()) },
                    onToggleSaved = { WatchLater.toggle(item.toFavorite()) },
                    onClick = { openIndex = index },
                    onLongClick = { menuFor = item },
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
            if (controller.end && controller.items.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "پایان گالری",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    )
                }
            }
        }

        if (search.isEmpty) PageJumpChip(
            currentPage = controller.pageNumber,
            scrolling = gridState.isScrollInProgress,
            perPage = GalleryApi.PAGE_SIZE,
            onJump = { page -> controller.jumpTo(page) },
            onJumped = { scope.launch { gridState.scrollToItem(0) } },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp),
        )

        openIndex?.let { index ->
            if (ranked.isNotEmpty()) {
                PhotoPager(
                    items = ranked,
                    startIndex = index.coerceIn(0, ranked.lastIndex),
                    prefs = prefs,
                    onClose = { openIndex = null },
                )
            }
        }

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
                        match = { item -> matches(item, search) },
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
            showColors = true,
            onMore = {
                global.start(
                    fetch = { page -> fetchForSearch(page, controller, search) },
                    match = { item -> matches(item, search) },
                    fromPage = global.page + 1,
                    pages = if (search.color != null) COLOR_PAGES else 2000,
                )
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 14.dp),
        )

        menuFor?.let { item ->
            MediaActionsDialog(
                title = "تصویر",
                starred = Favorites.isFavorite(FavoriteKind.Photo, item.pageUrl()),
                savedForLater = WatchLater.isSaved(FavoriteKind.Photo, item.pageUrl()),
                onCopyLink = { copyLink(ctx, item.pageUrl()) },
                onCopyDirect = { copyLink(ctx, item.url, "لینک فایل تصویر کپی شد") },
                onShare = { shareLink(ctx, item.pageUrl()) },
                onToggleStar = { Favorites.toggle(item.toFavorite()) },
                onToggleSaved = { WatchLater.toggle(item.toFavorite()) },
                onDismiss = { menuFor = null },
            )
        }
    }
}

internal fun haystack(item: PhotoItem): String =
    SearchMatch.humanize(item.permalink) + " " + SearchMatch.humanize(item.url) + " " + item.timeAgo

internal fun matches(item: PhotoItem, search: app.privatemedia.browser.core.SearchQuery): Boolean {
    search.color?.let { wanted ->
        if (ColorIndex.cached(ColorIndex.photoKey(item.id)) != wanted) return false
    }
    return SearchMatch.matches(
        query = search,
        haystack = haystack(item),
        starred = Favorites.isFavorite(FavoriteKind.Photo, item.pageUrl()),
        saved = WatchLater.isSaved(FavoriteKind.Photo, item.pageUrl()),
        likes = item.likes,
        views = item.views,
    )
}

internal fun scoreOf(item: PhotoItem, search: app.privatemedia.browser.core.SearchQuery): Int =
    SearchMatch.score(haystack(item), search)

/** Colour search has to look at pixels, so each run covers a bounded slice of the archive. */
internal const val COLOR_PAGES = 5

internal suspend fun fetchForSearch(
    page: Int,
    controller: GalleryController,
    search: app.privatemedia.browser.core.SearchQuery,
): List<PhotoItem> {
    val items = controller.fetchPage(page)
    if (search.color != null) {
        ColorIndex.annotate(items.map { ColorIndex.photoKey(it.id) to it.url })
    }
    return items
}

internal fun PhotoItem.pageUrl(): String = permalink.ifBlank { url }

internal fun PhotoItem.toFavorite() = Favorite(
    kind = FavoriteKind.Photo,
    key = pageUrl(),
    mediaUrl = url,
    thumb = url,
    title = timeAgo,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoCell(
    item: PhotoItem,
    width: Int,
    starred: Boolean,
    saved: Boolean,
    onToggleStar: () -> Unit,
    onToggleSaved: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val ctx = LocalContext.current
    val thumb = remember(item.url, width) { MediaUrlRewriter.thumb(item.url, width) }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .aspectRatio(4f / 5f)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box {
            AsyncImage(
                model = ImageRequest.Builder(ctx).data(thumb).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (starred) {
                IconButton(
                    onClick = onToggleStar,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(28.dp),
                ) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = "حذف از ستاره‌ها",
                        tint = Color(0xFFFFC107),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            WatchLaterButton(
                saved = saved,
                onClick = onToggleSaved,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(28.dp),
                tint = if (saved) Color(0xFF4FC3F7) else Color.White,
            )
        }
    }
}

@Composable
internal fun PhotoPager(items: List<PhotoItem>, startIndex: Int, prefs: Prefs, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val pagerState = rememberPagerState(initialPage = startIndex) { items.size }
    var zoomed by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.currentPage) {
        if (!prefs.prefetch) return@LaunchedEffect
        val loader = ctx.imageLoader
        listOf(pagerState.currentPage - 1, pagerState.currentPage + 1).forEach { i ->
            items.getOrNull(i)?.let { item ->
                loader.enqueue(ImageRequest.Builder(ctx).data(item.url).build())
            }
        }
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
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !zoomed,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                ZoomableImage(items[page].url) { zoomed = it }
            }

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
                    "${pagerState.currentPage + 1} / ${items.size}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                val current = items.getOrNull(pagerState.currentPage)
                IconButton(onClick = { current?.let { copyLink(ctx, it.pageUrl()) } }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "کپی لینک", tint = Color.White)
                }
                if (current != null) {
                    val starred = Favorites.isFavorite(FavoriteKind.Photo, current.pageUrl())
                    StarButton(
                        starred = starred,
                        onClick = { Favorites.toggle(current.toFavorite()) },
                        tint = if (starred) Color(0xFFFFC107) else Color.White,
                    )
                    val saved = WatchLater.isSaved(FavoriteKind.Photo, current.pageUrl())
                    WatchLaterButton(
                        saved = saved,
                        onClick = { WatchLater.toggle(current.toFavorite()) },
                        tint = if (saved) Color(0xFF4FC3F7) else Color.White,
                    )
                }
                IconButton(onClick = { current?.let { shareLink(ctx, it.pageUrl()) } }) {
                    Icon(Icons.Default.Share, contentDescription = "اشتراک", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ZoomableImage(url: String, onZoomChanged: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(scale) { onZoomChanged(scale > 1.01f) }

    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1f) {
                        scale = 1f
                        offset = Offset.Zero
                    } else {
                        scale = 2.5f
                    }
                })
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    var multiTouch = false
                    var event = awaitPointerEvent()
                    while (true) {
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            multiTouch = true
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            scale = (scale * zoom).coerceIn(1f, 6f)
                            offset = if (scale > 1f) offset + pan else Offset.Zero
                            event.changes.forEach { it.consume() }
                        } else if (multiTouch && scale > 1f) {
                            offset += event.calculatePan()
                            event.changes.forEach { it.consume() }
                        } else if (multiTouch) {
                            event.changes.forEach { it.consume() }
                        }
                        if (event.changes.none { it.pressed }) break
                        event = awaitPointerEvent()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(url).build(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            loading = {
                CircularProgressIndicator(modifier = Modifier.size(36.dp), color = Color.White)
            },
            error = {
                Text("بارگذاری تصویر ناموفق بود", color = Color.White)
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                ),
        )
    }
}
