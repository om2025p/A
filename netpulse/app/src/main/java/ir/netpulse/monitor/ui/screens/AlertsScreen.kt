package ir.netpulse.monitor.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.netpulse.monitor.domain.Format
import ir.netpulse.monitor.ui.UiState
import ir.netpulse.monitor.ui.components.SectionCard

@Composable
fun AlertsScreen(state: UiState) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("هشدارها و تاریخچه", style = MaterialTheme.typography.titleLarge)
        if (state.alerts.isEmpty()) {
            SectionCard {
                Text(
                    "هنوز هشداری ثبت نشده است. آستانه‌های ۵۰، ۷۵، ۹۰ و ۱۰۰ درصد، عبور از سهمیه روزانه، " +
                        "مصرف غیرعادی و نزدیک شدن به پایان اعتبار به‌صورت خودکار ثبت می‌شوند.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.alerts) { alert ->
                    SectionCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(alert.message, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                when (alert.level) {
                                    "critical" -> "بحرانی"
                                    "warning" -> "هشدار"
                                    else -> "اطلاع"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = when (alert.level) {
                                    "critical" -> MaterialTheme.colorScheme.error
                                    "warning" -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Text(
                            Format.dateTime(alert.ts),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
