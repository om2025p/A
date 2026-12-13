package ir.netpulse.monitor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.netpulse.monitor.domain.Format
import ir.netpulse.monitor.ui.UiState

@Composable
fun AppsScreen(state: UiState) {
    val max = state.apps.maxOfOrNull { it.bytes }?.coerceAtLeast(1L) ?: 1L
    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("مصرف اپلیکیشن‌ها", style = MaterialTheme.typography.titleLarge)
        if (state.apps.isEmpty()) {
            Text(
                "داده‌ای برای مصرف اپلیکیشن‌ها ثبت نشده است. این بخش به دسترسی «آمار مصرف» نیاز دارد " +
                    "و روی برخی دستگاه‌ها و نسخه‌های اندروید محدود است.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.apps.take(50)) { app ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(app.label, style = MaterialTheme.typography.bodyMedium)
                            Text(Format.bytes(app.bytes), style = MaterialTheme.typography.bodySmall)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(99.dp)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((app.bytes.toFloat() / max).coerceIn(0.02f, 1f))
                                    .height(8.dp)
                                    .background(MaterialTheme.colorScheme.secondary, RoundedCornerShape(99.dp)),
                            )
                        }
                    }
                }
            }
        }
    }
}
