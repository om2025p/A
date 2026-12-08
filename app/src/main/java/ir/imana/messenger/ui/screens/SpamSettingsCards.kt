package ir.imana.messenger.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.imana.messenger.data.db.BlockedNumber
import ir.imana.messenger.util.PhoneNumbers

@Composable
fun SpamFilterCard(vm: SettingsViewModel) {
    val enabled by vm.autoBlockSpam.collectAsState()
    val protected by vm.protectedKeywords.collectAsState()
    val spamWords by vm.spamKeywords.collectAsState()
    val scanning by vm.scanning.collectAsState()
    val result by vm.scanResult.collectAsState()
    var newProtected by remember { mutableStateOf("") }
    var newSpam by remember { mutableStateOf("") }

    SettingCard(title = "فیلتر تبلیغات") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "پیام‌هایی که «لغو ۱۱» دارند، فرستنده‌شان خودکار مسدود شود",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = enabled, onCheckedChange = { vm.setAutoBlockSpam(it) })
        }

        Spacer(Modifier.height(8.dp))
        Text("کلیدواژه‌های سپر (اگر در پیام باشند، مسدود نمی‌شود)",
            style = MaterialTheme.typography.labelLarge)

        KeywordEditor(
            keywords = protected,
            placeholder = "مثلاً بانک، رمز، قبض",
            input = newProtected,
            onInput = { newProtected = it },
            onAdd = { vm.addProtectedKeyword(newProtected); newProtected = "" },
            onRemove = { vm.removeProtectedKeyword(it) },
        )

        Spacer(Modifier.height(12.dp))
        Text("کلیدواژه‌های تبلیغ (خودت اضافه کن)", style = MaterialTheme.typography.labelLarge)
        KeywordEditor(
            keywords = spamWords,
            placeholder = "مثلاً تخفیف، فروش ویژه",
            input = newSpam,
            onInput = { newSpam = it },
            onAdd = { vm.addSpamKeyword(newSpam); newSpam = "" },
            onRemove = { vm.removeSpamKeyword(it) },
        )

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { vm.scanSpam() }, enabled = !scanning) {
                if (scanning) {
                    CircularProgressIndicator(Modifier.width(16.dp).height(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("در حال اسکن…")
                } else {
                    Text("اسکن پیام‌های موجود")
                }
            }
            result?.let {
                Spacer(Modifier.width(10.dp))
                Text(
                    if (it == 0) "چیزی پیدا نشد" else PhoneNumbers.toPersianDigits(it.toString()) + " شماره مسدود شد",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun KeywordEditor(
    keywords: List<String>,
    placeholder: String,
    input: String,
    onInput: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
) {
    Column {
        keywords.forEach { keyword ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    keyword,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = { onRemove(keyword) }) { Text("حذف") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = onInput,
                placeholder = { Text(placeholder, style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = onAdd, enabled = input.isNotBlank()) { Text("افزودن") }
        }
    }
}

@Composable
fun BlockedNumbersCard(vm: SettingsViewModel) {
    val blocked by vm.blocked.collectAsState()
    val auto = remember(blocked) { blocked.filter { it.auto } }
    val manual = remember(blocked) { blocked.filterNot { it.auto } }
    var tab by remember { mutableIntStateOf(0) }
    val current = if (tab == 0) auto else manual

    SettingCard(title = "زندان مسدودها") {
        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                text = { Text("تبلیغات (" + PhoneNumbers.toPersianDigits(auto.size.toString()) + ")") },
            )
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                text = { Text("دستی (" + PhoneNumbers.toPersianDigits(manual.size.toString()) + ")") },
            )
        }
        Spacer(Modifier.height(8.dp))

        if (current.isEmpty()) {
            Text(
                if (tab == 0) "هیچ شمارهٔ تبلیغاتی مسدود نشده است" else "هیچ شماره‌ای دستی مسدود نشده است",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(Modifier.fillMaxWidth()) {
                current.take(30).forEach { item ->
                    BlockedRow(item) { vm.unblock(item.number) }
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun BlockedRow(item: BlockedNumber, onUnblock: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                PhoneNumbers.toEnglishDigits(item.number),
                style = MaterialTheme.typography.bodyMedium,
            )
            val reason = item.reason
            if (!reason.isNullOrBlank()) {
                Text(reason, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Text(
                    dateLabel(item.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TextButton(onClick = onUnblock) { Text("آزاد کن") }
    }
}

private fun dateLabel(millis: Long): String {
    val parts = PersianDate.parts(millis)
    return PhoneNumbers.toPersianDigits(parts.day.toString()) + " " +
        PersianDate.monthName(parts.month) + " " +
        PhoneNumbers.toPersianDigits(parts.year.toString())
}
