package app.privatemedia.browser.ui

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.privatemedia.browser.core.AdBlockEngine
import app.privatemedia.browser.core.BlockStats
import app.privatemedia.browser.core.Net
import app.privatemedia.browser.core.Prefs
import app.privatemedia.browser.core.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(prefs: Prefs, onClearCache: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val ads by BlockStats.ads.collectAsStateWithLifecycle()
    val trackers by BlockStats.trackers.collectAsStateWithLifecycle()
    val popups by BlockStats.popups.collectAsStateWithLifecycle()

    var memText by remember { mutableStateOf("در حال خواندن…") }
    var listUrl by remember(prefs.blocklistUrl) { mutableStateOf(prefs.blocklistUrl) }
    var status by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        while (true) {
            memText = readMemory(ctx)
            delay(2500)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { SectionTitle("سایت‌ها") }

        item { SitesSection() }

        item { SectionTitle("مسدودسازی") }

        item {
            SwitchRow(
                title = "AdBlock",
                subtitle = "مسدودسازی تبلیغ، ردیاب و پاپ‌آپ در WebView",
                checked = prefs.adblockEnabled,
                onChange = { scope.launch { Settings.setAdblock(it) } },
            )
        }

        item {
            Card {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("آمار مسدودسازی", style = MaterialTheme.typography.titleSmall)
                    Text("تبلیغ: $ads    ردیاب: $trackers    پاپ‌آپ: $popups")
                    Text(
                        "نسخهٔ فهرست: ${prefs.blocklistVersion}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = listUrl,
                    onValueChange = { listUrl = it },
                    label = { Text("نشانی به‌روزرسانی فهرست (متن ساده، هر خط یک دامنه)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scope.launch {
                            Settings.setBlocklistUrl(listUrl.trim())
                            if (listUrl.isBlank()) {
                                status = "نشانی خالی است."
                                return@launch
                            }
                            status = "در حال دریافت…"
                            val text = withContext(Dispatchers.IO) { Net.getOrNull(listUrl.trim()) }
                            if (text == null) {
                                status = "دریافت ناموفق بود."
                            } else {
                                AdBlockEngine.loadAds(text)
                                val version = "remote-" + (System.currentTimeMillis() / 1000)
                                Settings.setBlocklistVersion(version)
                                status = "به‌روزرسانی شد: ${text.lineSequence().count { it.isNotBlank() }} خط"
                            }
                        }
                    }) { Text("به‌روزرسانی") }
                    OutlinedButton(onClick = {
                        scope.launch {
                            AdBlockEngine.init(ctx)
                            Settings.setBlocklistVersion("builtin-1")
                            status = "فهرست داخلی بازگردانده شد."
                        }
                    }) { Text("فهرست داخلی") }
                }
                if (status.isNotBlank()) {
                    Text(status, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        item { SectionTitle("تصاویر و حافظه") }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("عرض بندانگشتی (px)", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(240, 360, 480).forEach { w ->
                        FilterChip(
                            selected = prefs.thumbWidth == w,
                            onClick = { scope.launch { Settings.setThumbWidth(w) } },
                            label = { Text(w.toString()) },
                        )
                    }
                }
            }
        }

        item {
            SwitchRow(
                title = "پیش‌بارگذاری محدود",
                subtitle = "بارگذاری تصویر جاری و دو تصویر مجاور در نمایش تمام‌صفحه",
                checked = prefs.prefetch,
                onChange = { scope.launch { Settings.setPrefetch(it) } },
            )
        }

        item {
            SwitchRow(
                title = "حالت صرفه‌جویی در حافظه",
                subtitle = "بندانگشتی ۲۴۰px، آزادسازی تهاجمی‌تر تصاویر دور از دید",
                checked = prefs.memorySaver,
                onChange = { scope.launch { Settings.setMemorySaver(it) } },
            )
        }

        item {
            Card {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("مصرف حافظه (واقعی)", style = MaterialTheme.typography.titleSmall)
                    Text(memText, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item {
            OutlinedButton(
                onClick = {
                    onClearCache()
                    status = "کش پاک شد."
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("پاک‌کردن کش و داده‌های موقت") }
        }

        item { SectionTitle("ویدیو") }

        item {
            SwitchRow(
                title = "پخش خودکار",
                subtitle = "اگر خاموش باشد، پخش با تأیید شما آغاز می‌شود",
                checked = prefs.autoplay,
                onChange = { scope.launch { Settings.setAutoplay(it) } },
            )
        }

        item { SectionTitle("مرور") }

        item {
            SwitchRow(
                title = "حفظ موقعیت اسکرول",
                subtitle = "بازگشت به همان نقطه پس از رفتن به صفحهٔ دیگر",
                checked = prefs.saveScroll,
                onChange = { scope.launch { Settings.setSaveScroll(it) } },
            )
        }

        item {
            SwitchRow(
                title = "بازکردن لینک‌های خارجی داخل برنامه",
                subtitle = "به‌طور پیش‌فرض لینک‌های خارج از سایت مسدود می‌شوند",
                checked = prefs.externalLinksInApp,
                onChange = { scope.launch { Settings.setExternalInApp(it) } },
            )
        }

        item { SectionTitle("پشتیبان‌گیری") }

        item { BackupControls(prefs) }

        item { SectionTitle("بازنشانی") }

        item {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        Settings.reset()
                        BlockStats.reset()
                        status = "تنظیمات بازنشانی شد."
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("بازنشانی همهٔ تنظیمات و آمار") }
        }

        item {
            HorizontalDivider()
            Text(
                "حریم خصوصی: هیچ داده‌ای به سرور خارجی ارسال نمی‌شود؛ تاریخچه فقط روی همین دستگاه است. " +
                    "برنامه محتوای سایت را بازتوزیع نمی‌کند و محدودیت سنی/دسترسی سایت را دور نمی‌زند.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private fun readMemory(ctx: Context): String {
    return try {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val pss = am.getProcessMemoryInfo(intArrayOf(Process.myPid()))
            .firstOrNull()?.totalPss?.toLong()?.times(1024) ?: 0L
        "سیستم: ${fmt(info.availMem)} آزاد از ${fmt(info.totalMem)}  •  این برنامه: ${fmt(pss)}"
    } catch (e: Exception) {
        "نامشخص"
    }
}

private fun fmt(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024) String.format("%.2f GB", mb / 1024.0) else String.format("%.0f MB", mb)
}
