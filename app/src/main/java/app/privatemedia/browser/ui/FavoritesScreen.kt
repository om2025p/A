package app.privatemedia.browser.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.privatemedia.browser.core.Favorite
import app.privatemedia.browser.core.FavoriteKind
import app.privatemedia.browser.core.Favorites
import app.privatemedia.browser.core.MediaUrlRewriter
import app.privatemedia.browser.core.Prefs
import app.privatemedia.browser.gallery.PhotoItem
import app.privatemedia.browser.gallery.PhotoPager
import app.privatemedia.browser.video.PlayerScreen
import app.privatemedia.browser.video.VideoCard
import coil3.compose.AsyncImage
import coil3.request.ImageRequest

@Composable
fun FavoritesScreen(prefs: Prefs) {
    val ctx = LocalContext.current
    val all = Favorites.items
    val photos = all.filter { it.kind == FavoriteKind.Photo }
    val videos = all.filter { it.kind == FavoriteKind.Video }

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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (photos.isNotEmpty()) {
            item { SectionTitle("تصاویر (${photos.size})") }
            items(photos.chunked(3)) { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    row.forEach { fav ->
                        FavPhotoCell(
                            fav = fav,
                            modifier = Modifier.weight(1f),
                            onClick = { openKey = fav.key },
                            onLongClick = { menuFor = fav },
                        )
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        if (videos.isNotEmpty()) {
            item { SectionTitle("ویدیوها (${videos.size})") }
            items(videos, key = { "v-" + it.key }) { fav ->
                FavVideoRow(
                    fav = fav,
                    onClick = { playing = fav },
                    onCopy = { copyLink(ctx, fav.key) },
                    onRemove = { Favorites.remove(fav) },
                )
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
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavPhotoCell(
    fav: Favorite,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val ctx = LocalContext.current
    val thumb = remember(fav.mediaUrl) { MediaUrlRewriter.thumb(fav.mediaUrl, 240) }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .aspectRatio(4f / 5f)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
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
private fun FavVideoRow(
    fav: Favorite,
    onClick: () -> Unit,
    onCopy: () -> Unit,
    onRemove: () -> Unit,
) {
    val ctx = LocalContext.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(ctx).data(fav.thumb).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(72.dp)
                    .aspectRatio(3f / 4f)
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp)),
            )
            Text(
                fav.title.ifBlank { "ویدیو" },
                style = MaterialTheme.typography.bodySmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onCopy) {
                Icon(Icons.Default.ContentCopy, contentDescription = "کپی لینک", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "حذف از ستاره‌ها",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
