package app.privatemedia.browser.gallery

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Share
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
import app.privatemedia.browser.core.MediaUrlRewriter
import app.privatemedia.browser.core.Prefs
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class GalleryController {
    var items by mutableStateOf<List<PhotoItem>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var end by mutableStateOf(false)
        private set

    private var page = 0

    suspend fun loadNext() {
        if (loading || end) return
        loading = true
        error = null
        try {
            val next = GalleryApi.page(page + 1, 60)
            if (next.isEmpty()) {
                end = true
            } else {
                page += 1
                items = (items + next).distinctBy { it.id }
            }
        } catch (e: Exception) {
            error = "بارگذاری گالری ناموفق بود: ${e.message ?: "خطای شبکه"}"
        } finally {
            loading = false
        }
    }
}

@Composable
fun GalleryScreen(prefs: Prefs) {
    val ctx = LocalContext.current
    val controller = remember { GalleryController() }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    var openIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        if (controller.items.isEmpty()) controller.loadNext()
    }

    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collectLatest { last ->
                if (controller.items.isNotEmpty() && last >= controller.items.size - 9) {
                    controller.loadNext()
                }
            }
    }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = gridState,
            contentPadding = PaddingValues(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(controller.items.size, key = { controller.items[it].id }) { index ->
                PhotoCell(controller.items[index], prefs.thumbWidth) { openIndex = index }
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
                        Button(onClick = { scope.launch { controller.loadNext() } }) { Text("تلاش مجدد") }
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

        openIndex?.let { index ->
            if (controller.items.isNotEmpty()) {
                PhotoPager(
                    items = controller.items,
                    startIndex = index.coerceIn(0, controller.items.lastIndex),
                    prefs = prefs,
                    onClose = { openIndex = null },
                )
            }
        }
    }
}

@Composable
private fun PhotoCell(item: PhotoItem, width: Int, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val thumb = remember(item.url, width) { MediaUrlRewriter.thumb(item.url, width) }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .aspectRatio(4f / 5f)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = ImageRequest.Builder(ctx).data(thumb).build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun PhotoPager(items: List<PhotoItem>, startIndex: Int, prefs: Prefs, onClose: () -> Unit) {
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
                IconButton(onClick = {
                    val item = items.getOrNull(pagerState.currentPage) ?: return@IconButton
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, item.permalink.ifBlank { item.url })
                    }
                    ctx.startActivity(Intent.createChooser(send, "اشتراک‌گذاری"))
                }) {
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
