package ir.imana.messenger.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ir.imana.messenger.util.NoticeTimeout

@Composable
fun NoticeTimeoutSection(vm: SettingsViewModel) {
    val messageTimeout by vm.messageNoticeTimeout.collectAsState()
    val spamTimeout by vm.spamNoticeTimeout.collectAsState()

    TimeoutPicker(
        title = "اعلان پیام مخاطبین",
        value = messageTimeout,
        onChange = { vm.setMessageNoticeTimeout(it) },
    )
    Spacer(Modifier.height(10.dp))
    TimeoutPicker(
        title = "اعلان مسدودسازی تبلیغ",
        value = spamTimeout,
        onChange = { vm.setSpamNoticeTimeout(it) },
    )
}

@Composable
private fun TimeoutPicker(title: String, value: Int, onChange: (Int) -> Unit) {
    var custom by remember(value) {
        mutableStateOf(if (NoticeTimeout.isCustom(value)) value.toString() else "")
    }
    val customActive = NoticeTimeout.isCustom(value)

    Column(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NoticeTimeout.OPTIONS.forEach { option ->
                FilterChip(
                    selected = !customActive && value == option,
                    onClick = {
                        custom = ""
                        onChange(option)
                    },
                    label = { Text(NoticeTimeout.label(option)) },
                )
                Spacer(Modifier.width(6.dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = custom,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(4)
                    custom = digits
                    digits.toIntOrNull()?.let { onChange(it) }
                },
                label = { Text("ثانیهٔ دلخواه (۰ = پایدار)", style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(220.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (customActive) "فعلی: " + NoticeTimeout.label(value) else "",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
