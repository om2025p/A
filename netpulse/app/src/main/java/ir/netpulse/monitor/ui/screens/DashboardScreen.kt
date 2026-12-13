package ir.netpulse.monitor.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.netpulse.monitor.domain.Format
import ir.netpulse.monitor.domain.Slot
import ir.netpulse.monitor.domain.Verdict
import ir.netpulse.monitor.ui.UiState
import ir.netpulse.monitor.ui.components.ChartLabels
import ir.netpulse.monitor.ui.components.KeyValueRow
import ir.netpulse.monitor.ui.components.RingProgress
import ir.netpulse.monitor.ui.components.SectionCard
import ir.netpulse.monitor.ui.components.StatCard
import ir.netpulse.monitor.ui.components.UsageBars

@Composable
fun DashboardScreen(
    state: UiState,
    onSample: () -> Unit,
    onGrantAccess: () -> Unit,
) {
    val scroll = rememberScrollState()
    var selectedHour by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "باقی‌مانده بسته",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(Format.bytes(state.remainingBytes), style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "مصرف‌شده: ${Format.bytes(state.usedBytes)} از ${Format.bytes(state.plan?.totalBytes ?: 0)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                RingProgress(
                    ratio = state.ratio,
                    centerTop = Format.percent(state.ratio),
                    centerBottom = "${Format.fa(state.daysLeft.toInt())} روز مانده",
                    color = when {
                        state.ratio >= 0.9 -> MaterialTheme.colorScheme.error
                        state.ratio >= 0.75 -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    },
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                "سهمیه امروز",
                Format.bytes(state.budget?.dailyAllowance ?: 0),
                "باقی امروز: ${Format.bytes(state.budget?.todayRemaining ?: 0)}",
                modifier = Modifier.weight(1f),
            )
            StatCard(
                "سهمیه ساعتی",
                Format.bytes(state.budget?.hourlyAllowance ?: 0),
                "بر اساس ${Format.fa(state.daysLeft.toInt())} روز",
                modifier = Modifier.weight(1f),
            )
        }

        SectionCard(title = "پیش‌بینی اتمام بسته") {
            val f = state.forecast
            val verdictText = when (f?.verdict) {
                Verdict.SAFE -> "روند فعلی تا پایان اعتبار کافی است"
                Verdict.TIGHT -> "نزدیک مرز است؛ با همین روند می‌رسد ولی حاشیه امن کم است"
                Verdict.WILL_EXHAUST -> "با روند فعلی، بسته پیش از پایان اعتبار تمام می‌شود"
                Verdict.NO_DATA, null -> "برای پیش‌بینی، داده کافی ثبت نشده است"
            }
            KeyValueRow(
                "سرعت مصرف",
                if ((f?.burnBytesPerHour ?: 0.0) > 0) "${Format.bytes((f?.burnBytesPerHour ?: 0.0).toLong())} در ساعت" else "—",
            )
            KeyValueRow("زمان تقریبی اتمام", f?.hoursToExhaust?.let { Format.hours(it) } ?: "—")
            KeyValueRow("روزهای باقی‌مانده اعتبار", "${Format.fa(state.daysLeft.toInt())} روز")
            Text(
                verdictText,
                style = MaterialTheme.typography.bodySmall,
                color = if (f?.verdict == Verdict.WILL_EXHAUST) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }

        SectionCard(title = "مصرف ۲۴ ساعت گذشته") {
            UsageBars(slots = state.hourly24, selected = selectedHour, onSelect = { selectedHour = it })
            ChartLabels(state.hourly24, step = 4)
            val sel = selectedHour?.let { state.hourly24.getOrNull(it) }
            Text(
                text = if (sel != null) {
                    "ساعت ${Format.toPersianDigits(sel.label)} — ${Format.bytes(sel.bytes)}"
                } else {
                    "برای دیدن مقدار هر ساعت، روی ستون بزنید"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionCard(title = "تفکیک شبکه") {
            KeyValueRow("دیتای سیم‌کارت", Format.bytes(state.mobileBytes))
            KeyValueRow("وای‌فای", Format.bytes(state.wifiBytes))
            val total = (state.mobileBytes + state.wifiBytes).coerceAtLeast(1)
            UsageBars(
                slots = listOf(
                    Slot(0, "سیم‌کارت", state.mobileBytes),
                    Slot(1, "وای‌فای", state.wifiBytes),
                ),
                selected = null,
                onSelect = {},
                barColor = MaterialTheme.colorScheme.secondary,
            )
            Text(
                "سهم سیم‌کارت: ${Format.percent(state.mobileBytes.toDouble() / total)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (!state.hasAccess) {
            SectionCard(title = "دسترسی به آمار مصرف لازم است") {
                Text(
                    "برای خواندن آمار واقعی مصرف، اجازه «دسترسی به آمار مصرف» را فعال کنید. " +
                        "بدون آن، برنامه از شمارنده ترافیک دستگاه استفاده می‌کند که دقت کمتری دارد.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(onClick = onGrantAccess, modifier = Modifier.fillMaxWidth()) {
                    Text("فعال‌سازی دسترسی")
                }
            }
        }

        if (state.anomalies.isNotEmpty()) {
            SectionCard(title = "مصرف غیرعادی") {
                state.anomalies.takeLast(3).reversed().forEach { a ->
                    Text(
                        "${Format.dateTime(a.hourStart)} — ${Format.bytes(a.bytes)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        Button(onClick = onSample, modifier = Modifier.fillMaxWidth()) {
            Text("ثبت نمونه جدید")
        }
        Text(
            text = if (state.lastSampleAt > 0) {
                "آخرین ثبت: ${Format.dateTime(state.lastSampleAt)}"
            } else {
                "هنوز نمونه‌ای ثبت نشده"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
