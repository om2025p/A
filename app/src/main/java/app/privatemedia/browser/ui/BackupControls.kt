package app.privatemedia.browser.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.privatemedia.browser.core.BackupCodec
import app.privatemedia.browser.core.BackupPayload
import app.privatemedia.browser.core.BackupStats
import app.privatemedia.browser.core.BlockStats
import app.privatemedia.browser.core.Favorites
import app.privatemedia.browser.core.Jalali
import app.privatemedia.browser.core.Prefs
import app.privatemedia.browser.core.Settings
import app.privatemedia.browser.core.Sites
import app.privatemedia.browser.core.WatchLater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupControls(prefs: Prefs, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<BackupPayload?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun appVersion(): String = runCatching {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
    }.getOrNull().orEmpty()

    val createLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val payload = BackupCodec.snapshot(
                prefs = prefs,
                favorites = Favorites.items,
                watchLater = WatchLater.items,
                stats = BackupStats(
                    ads = BlockStats.ads.value,
                    trackers = BlockStats.trackers.value,
                    popups = BlockStats.popups.value,
                ),
                appVersion = appVersion(),
                now = System.currentTimeMillis(),
                sites = Sites.items,
                activeSiteId = Sites.activeId,
            )
            val written = runCatching {
                val text = BackupCodec.encode(payload)
                withContext(Dispatchers.IO) {
                    val stream = runCatching { ctx.contentResolver.openOutputStream(uri, "wt") }
                        .getOrNull()
                        ?: ctx.contentResolver.openOutputStream(uri)
                        ?: error("empty stream")
                    stream.use { out -> out.write(text.toByteArray(Charsets.UTF_8)) }
                }
            }.isSuccess
            busy = false
            message = if (written) {
                "پشتیبان ساخته شد: ${Jalali.toPersianDigits(payload.favorites.size.toString())} ستاره، " +
                    "${Jalali.toPersianDigits(payload.watchLater.size.toString())} دیدن در آینده، تنظیمات و آمار."
            } else {
                "نوشتن فایل ناموفق بود."
            }
        }
    }

    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val text = runCatching {
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
            }.getOrNull()
            busy = false
            val payload = BackupCodec.decode(text)
            if (payload == null) {
                message = "فایل پشتیبان معتبر نیست."
            } else {
                message = ""
                pending = payload
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "پشتیبان شامل تنظیمات، ستاره‌ها، دیدن در آینده و آمار مسدودسازی است. کش و فایل‌های دانلودشده در آن نیستند.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { createLauncher.launch(backupFileName()) },
                enabled = !busy,
                modifier = Modifier.weight(1f),
            ) { Text("ساخت پشتیبان") }
            OutlinedButton(
                onClick = {
                    openLauncher.launch(
                        arrayOf("application/json", "application/octet-stream", "text/plain"),
                    )
                },
                enabled = !busy,
                modifier = Modifier.weight(1f),
            ) { Text("بازیابی") }
        }
        if (message.isNotBlank()) {
            Text(message, style = MaterialTheme.typography.labelSmall)
        }
    }

    pending?.let { payload ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("بازیابی پشتیبان") },
            text = {
                Text(
                    "تنظیمات، ${Jalali.toPersianDigits(payload.favorites.size.toString())} ستاره، " +
                        "${Jalali.toPersianDigits(payload.watchLater.size.toString())} دیدن در آینده" +
                        (if (payload.sites.isNotEmpty()) "، ${Jalali.toPersianDigits(payload.sites.size.toString())} سایت" else "") +
                        " و آمار مسدودسازی جایگزین مقادیر فعلی می‌شوند. ادامه می‌دهید؟",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pending = null
                        scope.launch {
                            busy = true
                            Settings.replaceAll(BackupCodec.toPrefs(payload.settings))
                            Favorites.replaceAll(payload.favorites)
                            WatchLater.replaceAll(payload.watchLater)
                            if (payload.sites.isNotEmpty()) {
                                Sites.replaceAll(payload.sites, payload.activeSiteId)
                            }
                            BlockStats.setAll(
                                ads = payload.blockStats.ads,
                                trackers = payload.blockStats.trackers,
                                popups = payload.blockStats.popups,
                            )
                            busy = false
                            message = "بازیابی انجام شد."
                        }
                    },
                ) { Text("بازیابی") }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text("انصراف") }
            },
        )
    }
}

private fun backupFileName(): String {
    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
    return "PrivateMediaBrowser-backup-$stamp.json"
}
