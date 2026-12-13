package ir.netpulse.monitor.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import ir.netpulse.monitor.domain.Format
import ir.netpulse.monitor.ui.UiState
import ir.netpulse.monitor.ui.components.KeyValueRow
import ir.netpulse.monitor.ui.components.SectionCard

@Composable
fun SetupScreen(
    state: UiState,
    onCreatePlan: (name: String, totalBytes: Long, days: Int, mobile: Boolean, wifi: Boolean) -> Unit,
    onGrantAccess: () -> Unit,
    onExport: () -> Unit,
    onTheme: (String) -> Unit,
    onRequestNotifications: () -> Unit = {},
) {
    val scroll = rememberScrollState()
    var name by remember { mutableStateOf("بسته اصلی") }
    var gigabytes by remember { mutableStateOf("100") }
    var days by remember { mutableStateOf("30") }
    var mobile by remember { mutableStateOf(true) }
    var wifi by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.plan == null) {
            SectionCard(title = "تعریف بسته اینترنت") {
                Text(
                    "حجم بسته، مدت اعتبار و نوع اتصال را وارد کنید. رصد از همین لحظه آغاز می‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("نام بسته") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = gigabytes,
                    onValueChange = { input -> gigabytes = input.filter { it.isDigit() || it == '.' } },
                    label = { Text("حجم کل (گیگابایت)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = days,
                    onValueChange = { input -> days = input.filter { it.isDigit() } },
                    label = { Text("مدت اعتبار (روز)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("رصد دیتای سیم‌کارت", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = mobile, onCheckedChange = { mobile = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("رصد وای‌فای", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = wifi, onCheckedChange = { wifi = it })
                }
                val gbValue = gigabytes.toDoubleOrNull() ?: 0.0
                val daysValue = days.toIntOrNull() ?: 0
                Button(
                    onClick = {
                        val bytes = (gbValue * 1024 * 1024 * 1024).toLong()
                        if (bytes > 0 && daysValue > 0 && (mobile || wifi)) {
                            onCreatePlan(name.ifBlank { "بسته اصلی" }, bytes, daysValue, mobile, wifi)
                        }
                    },
                    enabled = gbValue > 0 && daysValue > 0 && (mobile || wifi),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("شروع رصد")
                }
            }
        } else {
            SectionCard(title = "بسته فعال") {
                KeyValueRow("نام", state.plan.name)
                KeyValueRow("حجم کل", Format.bytes(state.plan.totalBytes))
                KeyValueRow("شروع", Format.dateTime(state.plan.startAt))
                KeyValueRow("پایان اعتبار", Format.dateTime(state.plan.endAt))
                KeyValueRow(
                    "اتصال‌های تحت رصد",
                    listOfNotNull(
                        if (state.plan.trackMobile) "سیم‌کارت" else null,
                        if (state.plan.trackWifi) "وای‌فای" else null,
                    ).joinToString("، "),
                )
                OutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth()) {
                    Text("خروجی CSV از تاریخچه")
                }
            }
        }

        SectionCard(title = "دسترسی‌ها") {
            KeyValueRow(
                "دسترسی آمار مصرف",
                if (state.hasAccess) "فعال" else "غیرفعال",
                if (state.hasAccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            Button(onClick = onGrantAccess, modifier = Modifier.fillMaxWidth()) {
                Text("تنظیمات دسترسی آمار مصرف")
            }
            OutlinedButton(onClick = onRequestNotifications, modifier = Modifier.fillMaxWidth()) {
                Text("فعال‌سازی اعلان هشدارها")
            }
            Text(
                "اگر دسترسی فعال نباشد، برنامه از شمارنده ترافیک دستگاه (TrafficStats) استفاده می‌کند. " +
                    "این شمارنده از روشن شدن گوشی محاسبه می‌شود و با مصرف محاسبه‌شده توسط اپراتور تفاوت دارد.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionCard(title = "ظاهر برنامه") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "سیستم", "light" to "روشن", "dark" to "تیره").forEach { (mode, title) ->
                    FilterChip(
                        selected = state.themeMode == mode,
                        onClick = { onTheme(mode) },
                        label = { Text(title) },
                    )
                }
            }
        }

        SectionCard(title = "درباره دقت داده‌ها") {
            Text(
                "اعداد این برنامه از APIهای اندروید خوانده می‌شوند و ممکن است با مصرف محاسبه‌شده اپراتور " +
                    "کمی تفاوت داشته باشند. اختلاف‌های رایج: تأخیر در به‌روزرسانی آمار سیستم، گرد کردن اپراتور، " +
                    "و ترافیک پس‌زمینه پیش از شروع رصد. هیچ عددی به‌عنوان «مصرف قطعی اپراتور» ارائه نمی‌شود.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
