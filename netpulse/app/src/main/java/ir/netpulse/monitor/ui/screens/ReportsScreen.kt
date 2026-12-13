package ir.netpulse.monitor.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.netpulse.monitor.domain.Analytics
import ir.netpulse.monitor.domain.Format
import ir.netpulse.monitor.ui.UiState
import ir.netpulse.monitor.ui.components.ChartLabels
import ir.netpulse.monitor.ui.components.KeyValueRow
import ir.netpulse.monitor.ui.components.SectionCard
import ir.netpulse.monitor.ui.components.UsageBars

private enum class ReportTab(val title: String) {
    HOURLY("ساعتی"),
    DAILY("روزانه"),
    WEEKLY("هفتگی"),
    MONTHLY("ماهانه"),
}

@Composable
fun ReportsScreen(state: UiState) {
    var tab by remember { mutableStateOf(ReportTab.DAILY) }
    var selected by remember { mutableStateOf<Int?>(null) }
    val slots = when (tab) {
        ReportTab.HOURLY -> state.hourly24
        ReportTab.DAILY -> state.daily30
        ReportTab.WEEKLY -> state.weekly
        ReportTab.MONTHLY -> state.monthly
    }
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportTab.entries.forEach { item ->
                FilterChip(
                    selected = tab == item,
                    onClick = {
                        tab = item
                        selected = null
                    },
                    label = { Text(item.title) },
                )
            }
        }

        SectionCard(title = "نمودار مصرف") {
            UsageBars(slots = slots, selected = selected, onSelect = { selected = it })
            ChartLabels(slots, step = if (slots.size > 12) slots.size / 6 else 1)
            val sel = selected?.let { slots.getOrNull(it) }
            Text(
                if (sel != null) {
                    "${Format.toPersianDigits(sel.label)} — ${Format.bytes(sel.bytes)}"
                } else {
                    "برای جزئیات، روی ستون بزنید"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionCard(title = "خلاصه دوره") {
            val total = slots.sumOf { it.bytes }
            val average = Analytics.average(slots)
            val peak = Analytics.peak(slots)
            val low = slots.minByOrNull { it.bytes }
            KeyValueRow("مجموع دوره", Format.bytes(total))
            KeyValueRow("میانگین", Format.bytes(average))
            KeyValueRow(
                "بیشترین",
                peak?.let { "${Format.toPersianDigits(it.label)} — ${Format.bytes(it.bytes)}" } ?: "—",
            )
            KeyValueRow(
                "کمترین",
                low?.let { "${Format.toPersianDigits(it.label)} — ${Format.bytes(it.bytes)}" } ?: "—",
            )
            KeyValueRow("تعداد بازه", Format.fa(slots.size))
        }

        SectionCard(title = "مقایسه شبکه‌ها") {
            KeyValueRow("دیتای سیم‌کارت", Format.bytes(state.mobileBytes))
            KeyValueRow("وای‌فای", Format.bytes(state.wifiBytes))
        }
    }
}
