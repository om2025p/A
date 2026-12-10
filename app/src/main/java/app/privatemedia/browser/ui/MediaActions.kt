package app.privatemedia.browser.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

fun copyLink(ctx: Context, url: String, toast: String = "لینک کپی شد") {
    val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("link", url))
    Toast.makeText(ctx, toast, Toast.LENGTH_SHORT).show()
}

fun shareLink(ctx: Context, url: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    ctx.startActivity(Intent.createChooser(send, "اشتراک‌گذاری"))
}

@Composable
fun MediaActionsDialog(
    title: String,
    starred: Boolean,
    onCopyLink: () -> Unit,
    onCopyDirect: (() -> Unit)? = null,
    onShare: () -> Unit,
    onToggleStar: () -> Unit,
    savedForLater: Boolean = false,
    onToggleSaved: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 2) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ActionRow(Icons.Default.ContentCopy, "کپی لینک صفحه") { onCopyLink(); onDismiss() }
                if (onCopyDirect != null) {
                    ActionRow(Icons.Default.Link, "کپی لینک مستقیم فایل") { onCopyDirect(); onDismiss() }
                }
                ActionRow(Icons.Default.Share, "اشتراک‌گذاری") { onShare(); onDismiss() }
                ActionRow(
                    if (starred) Icons.Default.Delete else Icons.Default.Star,
                    if (starred) "حذف از ستاره‌ها" else "افزودن به ستاره‌ها",
                ) { onToggleStar(); onDismiss() }
                if (onToggleSaved != null) {
                    ActionRow(
                        if (savedForLater) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        if (savedForLater) "حذف از دیدن در آینده" else "افزودن به دیدن در آینده",
                    ) { onToggleSaved(); onDismiss() }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
    )
}

@Composable
private fun ActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun StarButton(starred: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, tint: androidx.compose.ui.graphics.Color? = null) {
    IconButton(onClick = onClick, modifier = modifier.size(40.dp)) {
        Icon(
            if (starred) Icons.Default.Star else Icons.Default.StarBorder,
            contentDescription = if (starred) "حذف از ستاره‌ها" else "افزودن به ستاره‌ها",
            tint = tint ?: if (starred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
