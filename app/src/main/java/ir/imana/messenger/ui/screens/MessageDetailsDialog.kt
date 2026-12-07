package ir.imana.messenger.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.imana.messenger.data.model.Message
import ir.imana.messenger.data.model.OutboxState
import ir.imana.messenger.util.PhoneNumbers
import ir.imana.messenger.util.TimeFormat

@Composable
fun MessageDetailsDialog(
    message: Message,
    onDismiss: () -> Unit,
) {
    val stats = messageStats(message.body)
    val clipboard = LocalClipboardManager.current
    val fa = PhoneNumbers::toPersianDigits

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("جزئیات پیام") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SelectionContainer {
                    Text(
                        message.body,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                HorizontalDivider(Modifier.fillMaxWidth())
                DetailRow("تعداد کاراکتر", fa(stats.characters.toString()))
                DetailRow("بدون فاصله", fa(stats.charactersWithoutSpaces.toString()))
                DetailRow("تعداد کلمه", fa(stats.words.toString()))
                DetailRow("تعداد خط", fa(stats.lines.toString()))
                DetailRow(
                    "قطعات پیامک",
                    fa(stats.segments.toString()) + " (هر قطعه " + fa(stats.perSegment.toString()) + " کاراکتر)",
                )
                DetailRow("کدگذاری", stats.encodingLabel)
                DetailRow("نوع", if (message.isIncoming) "دریافتی" else "ارسالی")
                DetailRow("تاریخ و ساعت", TimeFormat.fullDateTime(message.date))
                DetailRow("شماره", fa(message.address))
                if (!message.isIncoming) {
                    DetailRow("وضعیت", statusLabel(message))
                    DetailRow(
                        "قطعات ارسال‌شده",
                        fa(message.partsSent.toString()) + " از " + fa(message.partsTotal.toString()),
                    )
                    DetailRow(
                        "قطعات تحویل‌شده",
                        fa(message.partsDelivered.toString()) + " از " + fa(message.partsTotal.toString()),
                    )
                }
                if (message.subscriptionId > 0) {
                    DetailRow("شناسه سیم‌کارت", fa(message.subscriptionId.toString()))
                }
                DetailRow("شناسه پیام", fa(message.id.toString()))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("بستن") }
        },
        dismissButton = {
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(message.body))
                onDismiss()
            }) { Text("کپی متن") }
        },
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}

fun statusLabel(message: Message): String = when (message.outboxState) {
    OutboxState.QUEUED -> if (message.scheduled) "زمان‌بندی شده" else "در صف ارسال"
    OutboxState.SENDING -> "در حال ارسال"
    OutboxState.SENT -> "ارسال شده (بدون گزارش تحویل)"
    OutboxState.DELIVERED -> "تحویل شده"
    OutboxState.PARTIAL -> "بخشی از قطعات ارسال شد"
    OutboxState.FAILED -> "ناموفق"
    OutboxState.CANCELLED -> "لغو شده"
    null -> if (message.isIncoming) "دریافت شده" else "در دفترچه پیامک"
    else -> "نامشخص"
}
