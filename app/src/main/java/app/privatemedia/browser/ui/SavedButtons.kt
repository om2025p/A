package app.privatemedia.browser.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun WatchLaterButton(
    saved: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
) {
    IconButton(onClick = onClick, modifier = modifier.size(40.dp)) {
        Icon(
            if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
            contentDescription = if (saved) "حذف از دیدن در آینده" else "افزودن به دیدن در آینده",
            tint = tint ?: if (saved) Color(0xFF4FC3F7) else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
