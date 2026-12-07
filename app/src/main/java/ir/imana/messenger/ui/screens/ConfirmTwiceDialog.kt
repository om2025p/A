package ir.imana.messenger.ui.screens

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

data class ConfirmAction(
    val title: String,
    val text: String,
    val confirmLabel: String,
    val action: () -> Unit,
)

@Composable
fun ConfirmTwiceDialog(
    title: String,
    text: String,
    confirmLabel: String,
    twoStep: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    var step by remember { mutableStateOf(1) }

    if (step == 1) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(title) },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = {
                    if (twoStep) step = 2 else onConfirm()
                }) { Text(if (twoStep) "ادامه" else confirmLabel) }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("انصراف") }
            },
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("آخرین تأیید") },
            text = {
                Text(
                    text + "\n\nاین کار قابل بازگشت نیست.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirm) { Text(confirmLabel) }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("انصراف") }
            },
        )
    }
}
