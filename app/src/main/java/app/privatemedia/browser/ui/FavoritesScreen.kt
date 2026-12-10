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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import app.privatemedia.browser.core.SavedFilter
import app.privatemedia.browser.core.WatchLater
import app.privatemedia.browser.gallery.PhotoItem
import app.privatemedia.browser.gallery.PhotoPager
import app.privatemedia.browser.video.PlayerScreen
import app.privatemedia.browser.video.VideoCard
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import java.util.TimeZone

private const val COLUMNS = 3

private enum class Shelf(val label: String) {
    Stars("ستاره‌ها"),
    Later("دیدن در آینده"),
}

@Composable
fun FavoritesScreen(prefs: Prefs) {
    val ctx = LocalContext.current
    val tz = remember { TimeZone.getDefault() }

    var shelf by remember { mutableStateOf(Shelf.Stars) }
    var day by remember { mutableStateOf<Long?>(null) }
    var hour by remember { mutableStateOf<Int?>(null) }

    val source = if (shelf == Shelf.Stars) Favorites.items else WatchLater.items
    val days = remember(source) { SavedFilter.days(source, tz) }
    val hours = remember(source, day) { SavedFilter.hours(source, day, tz) }
    val visible = remember(source, day, hour) {
        SavedFilter.apply(source, day, hour, tz).sortedByDescending { it.addedAt }
    }

    // Drop a filter whose day or hour disappeared, e.g. after removing the last item.
    LaunchedEffect(days) { if (day != null && day !in days) day = null }
    LaunchedEffect(hours) { if (hour != null && hour !in hours) hour = null }

    var openKey by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<Favorite?>(null) }
    var menuFor by remember { mutableStateOf<Favorite?>(null) }

    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = shelf.ordinal) {
            Shelf.entries.forEach { item ->
                Tab(
                    selected = shelf == item,
                    onClick = {
                        shelf = item
                        day = null
                        hour = null
                    },
                    text = { Text(item.label) },
                )
            }
        }

        if (source.isEmpty()) {
            EmptyShelf(shelf)
        } else {
            FilterBar(
                days = days,
                hours = hours,
                selectedDay = day,
                selectedHour = hour,
                tz = tz,
                count = visible.size,
                onDay = { day = it; hour = null },
                onHour = { hour = it },
            )

            val byDay = visible.groupBy { SavedFilter.day(it.addedAt, tz) }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (visible.isEmpty()) {
                    item {
                        Text(
                            "برای این فیلتر چیزی ثبت نشده است.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }
                byDay.forEach { (dayStart, dayItems) ->
                    item(key = "day-$dayStart") { DayHeader(dayStart, dayItems) }
                    items(
                        dayItems.chunked(COLUMNS),
                        key = { row -> "row-$dayStart-" + row.joinToString("|") { it.kind.name + it.key } },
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
            }
        }
    }

    openKey?.let { key ->
        val photos = visible.filter { it.kind == FavoriteKind.Photo }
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
        val isStar = Favorites.isFavorite(fav.kind, fav.key)
        val isLater = WatchLater.isSaved(fav.kind, fav.key)
        MediaActionsDialog(
            title = fav.title.ifBlank { if (fav.kind == FavoriteKind.Photo) "تصویر" else "ویدیو" },
            starred = isStar,
            savedForLater = isLater,
            onCopyLink = { copyLink(ctx, fav.key) },
            onShare = { shareLink(ctx, fav.key) },
            onToggleStar = {
                if (isStar) Favorites.remove(fav) else Favorites.toggle(fav)
            },
            onToggleSaved = {
                if (isLater) WatchLater.remove(fav) else WatchLater.toggle(fav)
            },
            onDismiss = { menuFor = null },
        )
    }
}

@Composable
private fun EmptyShelf(shelf: Shelf) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            Icon(
                if (shelf == Shelf.Stars) Icons.Default.Star else Icons.Default.Bookmark,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp),
            )
            Text(
                if (shelf == Shelf.Stars) "هنوز چیزی ستاره نکرده‌اید" else "لیست دیدن در آینده خالی است",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                if (shelf == Shelf.Stars) {
                    "روی کارت تصویر یا ویدیو ضربهٔ طولانی بزنید یا آیکون ستاره را لمس کنید."
                } else {
                    "آیکون نشانک روی هر کارت، آن را برای دیدن در آینده نگه می‌دارد."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FilterBar(
    days: List<Long>,
    hours: List<Int>,
    selectedDay: Long?,
    selectedHour: Int?,
    tz: TimeZone,
    count: Int,
    onDay: (Long?) -> Unit,
    onHour: (Int?) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                FilterChip(
                    selected = selectedDay == null,
                    onClick = { onDay(null) },
                    label = { Text("همه روزها") },
                )
            }
            items(days) { day ->
                FilterChip(
                    selected = selectedDay == day,
                    onClick = { onDay(day) },
                    label = { Text(Jalali.dayLabel(day, tz = tz)) },
                )
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                FilterChip(
                    selected = selectedHour == null,
                    onClick = { onHour(null) },
                    label = { Text("همه ساعت‌ها") },
                )
            }
            items(hours) { h ->
                FilterChip(
                    selected = selectedHour == h,
                    onClick = { onHour(h) },
                    label = { Text(Jalali.toPersianDigits(h.toString().padStart(2, '0'))) },
                )
            }
        }
        Text(
            "${Jalali.toPersianDigits(count.toString())} مورد" +
                (selectedHour?.let { " در ساعت ${Jalali.toPersianDigits(it.toString().padStart(2, '0'))}" } ?: ""),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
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
            if (fav.addedAt > 0L) {
                Text(
                    Jalali.timeLabel(fav.addedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                        .background(Color(0xCC000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
    }
}
