package app.privatemedia.browser.ui

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class DownloadRow(
    val id: Long,
    val title: String,
    val status: Int,
    val done: Long,
    val total: Long,
    val localUri: String?,
)

@Composable
fun DownloadsScreen() {
    val ctx = LocalContext.current
    var rows by remember { mutableStateOf<List<DownloadRow>>(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(refresh) {
        rows = withContext(Dispatchers.IO) { queryDownloads(ctx) }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("دانلودهای مجاز", style = MaterialTheme.typography.titleMedium)
            Button(onClick = { refresh++ }) { Text("تازه‌سازی") }
        }

        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "فایلی دانلود نشده است. دانلود فقط برای ویدیوهایی فعال است که خود سایت لینک مستقیم می‌دهد.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(24.dp),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            ) {
                items(rows, key = { it.id }) { row ->
                    Card {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(row.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                            Text(
                                statusText(row),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    enabled = row.status == DownloadManager.STATUS_SUCCESSFUL && row.localUri != null,
                                    onClick = {
                                        row.localUri?.let { uri ->
                                            runCatching {
                                                ctx.startActivity(
                                                    Intent(Intent.ACTION_VIEW).apply {
                                                        setDataAndType(Uri.parse(uri), "video/mp4")
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                )
                                            }
                                        }
                                    },
                                ) { Text("پخش") }
                                OutlinedButton(onClick = {
                                    val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                                    dm.remove(row.id)
                                    refresh++
                                }) { Text("حذف") }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun statusText(row: DownloadRow): String = when (row.status) {
    DownloadManager.STATUS_PENDING -> "در انتظار"
    DownloadManager.STATUS_RUNNING -> {
        val pct = if (row.total > 0) (row.done * 100 / row.total) else 0
        "در حال دانلود ($pct٪)"
    }
    DownloadManager.STATUS_PAUSED -> "متوقف"
    DownloadManager.STATUS_SUCCESSFUL -> "کامل شد"
    DownloadManager.STATUS_FAILED -> "ناموفق"
    else -> "نامشخص"
}

private fun queryDownloads(ctx: Context): List<DownloadRow> {
    val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    val cursor = dm.query(DownloadManager.Query()) ?: return emptyList()
    val out = ArrayList<DownloadRow>()
    cursor.use { c ->
        val idIdx = c.getColumnIndex(DownloadManager.COLUMN_ID)
        val titleIdx = c.getColumnIndex(DownloadManager.COLUMN_TITLE)
        val statusIdx = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
        val doneIdx = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
        val totalIdx = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
        val uriIdx = c.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
        while (c.moveToNext()) {
            out.add(
                DownloadRow(
                    id = if (idIdx >= 0) c.getLong(idIdx) else 0L,
                    title = if (titleIdx >= 0) c.getString(titleIdx) ?: "" else "",
                    status = if (statusIdx >= 0) c.getInt(statusIdx) else 0,
                    done = if (doneIdx >= 0) c.getLong(doneIdx) else 0L,
                    total = if (totalIdx >= 0) c.getLong(totalIdx) else 0L,
                    localUri = if (uriIdx >= 0) c.getString(uriIdx) else null,
                )
            )
        }
    }
    return out.sortedByDescending { it.id }
}
