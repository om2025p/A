package app.privatemedia.browser.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.privatemedia.browser.core.Favorite
import app.privatemedia.browser.core.FavoriteKind
import app.privatemedia.browser.core.Favorites
import app.privatemedia.browser.core.Jalali
import app.privatemedia.browser.core.MediaUrlRewriter
import app.privatemedia.browser.core.Prefs
import app.privatemedia.browser.gallery.PhotoItem
import app.privatemedia.browser.gallery.PhotoPager
import app.privatemedia.browser.video.PlayerScreen
import app.privatemedia.browser.video.VideoCard
import coil3.compose.AsyncImage
import coil3.request.ImageRequest

private const val COLUMNS = 3

@Composable
fun FavoritesScreen(prefs: Prefs) {
    val ctx = LocalContext.current
    val all = Favorites.items
    val photos = all.filter { it.kind == FavoriteKind.Photo }

    var openKey by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<Favorite?>(null) }
    var menuFor by remember { mutableStateOf<Favorite?>(null) }

    if (all.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(32.dp),
            ) {
                Icon(
                    Icons.Default.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(40.dp),
                )
                Text("هنوز چیزی ستاره نکرده‌اید", style = MaterialTheme.typography.titleSmall)
                Text(
                    "روی کارت تصویر یا ویدیو ضربهٔ طولانی بزنید یا آیکون ستاره را لمس کنید.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    // Newest first, then grouped by local calendar day so each header matches the day
    // the item was starred.
    val byDay = all.sortedByDescending { it.addedAt }.groupBy { Jalali.dayStart(it.addedAt) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        byDay.forEach { (day, dayItems) ->
            item(key = "day-$day") { DayHeader(day, dayItems) }
            items(
                dayItems.chunked(COLUMNS),
                key = { row -> "row-$day-" + row.joinToString("|") { it.kind.name + it.key } },
            ) { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    row.forEach { fav ->
                        FavMediaCell(
                            fav = fav,
                            isVideo = fav.kind == FavoriteKind.Video,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (fav.kind == FavoriteKind.Photo) openKey = fav.key else playing = fav
                            },
                            onLongClick = { menuFor = fav },
                        )
                    }
                    repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        item {
            TextButton(
                onClick = { Favorites.clear() },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("پاک‌کردن همهٔ ستاره‌ها") }
        }
    }

    openKey?.let { key ->
        val index = photos.indexOfFirst { it.key == key }
        if (index >= 0) {
            PhotoPager(
                items = photos.map { it.toPhotoItem() },
                startIndex = index,
                prefs = prefs,
                onClose = { openKey = null },
            )
        }
    }

    playing?.let { fav ->
        PlayerScreen(
            video = VideoCard(url = fav.mediaUrl, title = fav.title, thumb = fav.thumb),
            autoplay = prefs.autoplay,
            onClose = { playing = null },
        )
    }

    menuFor?.let { fav ->
        MediaActionsDialog(
            title = fav.title.ifBlank { if (fav.kind == FavoriteKind.Photo) "تصویر" else "ویدیو" },
            starred = Favorites.isFavorite(fav.kind, fav.key),
            onCopyLink = { copyLink(ctx, fav.key) },
            onShare = { shareLink(ctx, fav.key) },
            onToggleStar = { Favorites.toggle(fav) },
            onDismiss = { menuFor = null },
        )
    }
}

private fun Favorite.toPhotoItem() = PhotoItem(id = addedAt, url = mediaUrl, permalink = key)

@Composable
private fun DayHeader(day: Long, items: List<Favorite>) {
    val photoCount = items.count { it.kind == FavoriteKind.Photo }
    val videoCount = items.count { it.kind == FavoriteKind.Video }
    val counts = buildList {
        if (photoCount > 0) add("${Jalali.toPersianDigits(photoCount.toString())} تصویر")
        if (videoCount > 0) add("${Jalali.toPersianDigits(videoCount.toString())} ویدیو")
    }.joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            Jalali.dayLabel(day),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            counts,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavMediaCell(
    fav: Favorite,
    isVideo: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val ctx = LocalContext.current
    val source = remember(fav.mediaUrl, fav.thumb) {
        if (isVideo && fav.thumb.isNotBlank()) fav.thumb else MediaUrlRewriter.thumb(fav.mediaUrl, 240)
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .aspectRatio(4f / 5f)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box(Modifier.fillMaxSize()) {
            AsyncImage(
                model = ImageRequest.Builder(ctx).data(source).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (isVideo) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(34.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "ویدیو",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}
