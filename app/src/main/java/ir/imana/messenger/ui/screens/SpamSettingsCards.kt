package ir.imana.messenger.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import ir.imana.messenger.data.db.StoredMessage
import ir.imana.messenger.ui.screens.PersianDate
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
        KeywordEditor(
            title = "کلیدواژه‌های سپر",
            hint = "اگر در پیام باشند، مسدود نمی‌شود",
            keywords = protected,
            placeholder = "مثلاً بانک، رمز، قبض",
            input = newProtected,
            onInput = { newProtected = it },
            onAdd = { vm.addProtectedKeyword(newProtected); newProtected = "" },
            onRemove = { vm.removeProtectedKeyword(it) },
        )

        Spacer(Modifier.height(12.dp))
        KeywordEditor(
            title = "کلیدواژه‌های تبلیغ",
            hint = "خودت اضافه کن؛ هر پیام حاوی این‌ها مسدود می‌شود",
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
    title: String,
    hint: String,
    keywords: List<String>,
    placeholder: String,
    input: String,
    onInput: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
) {
    CollapsibleSection(title = title, count = keywords.size, hint = hint) {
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
}

@Composable
fun BlockedNumbersCard(vm: SettingsViewModel) {
    val blocked by vm.blocked.collectAsState()
    val counts by vm.addressCounts.collectAsState()
    val countByNumber = remember(counts) {
        counts.associate { PhoneNumbers.canonical(it.address) to it.total }
    }
    val auto = remember(blocked) { blocked.filter { it.auto } }
    val manual = remember(blocked) { blocked.filterNot { it.auto } }
    var tab by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf<String?>(null) }
    var viewing by remember { mutableStateOf<BlockedNumber?>(null) }
    val current = if (tab == 0) auto else manual
    var listOpen by remember { mutableStateOf(true) }

    SettingCard(title = "زندان مسدودها") {
        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0; expanded = null },
                text = { Text("تبلیغات (" + PhoneNumbers.toPersianDigits(auto.size.toString()) + ")") },
            )
            Tab(
                selected = tab == 1,
                onClick = { tab = 1; expanded = null },
                text = { Text("دستی (" + PhoneNumbers.toPersianDigits(manual.size.toString()) + ")") },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "فهرست",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { listOpen = !listOpen; expanded = null }) {
                Text(if (listOpen) "جمع شوند" else "باز شوند")
            }
        }

        if (listOpen && current.isEmpty()) {
            Text(
                if (tab == 0) "هیچ شمارهٔ تبلیغاتی مسدود نشده است" else "هیچ شماره‌ای دستی مسدود نشده است",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (listOpen) {
            Column(Modifier.fillMaxWidth()) {
                current.take(100).forEach { item ->
                    val open = expanded == item.number
                    BlockedHeaderRow(
                        item = item,
                        messageCount = countByNumber[item.number] ?: 0,
                        expanded = open,
                        onToggle = { expanded = if (open) null else item.number },
                        onShowMessages = { viewing = item },
                        onUnblock = { vm.unblock(item.number) },
                    )
                    AnimatedVisibility(visible = open) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 32.dp, bottom = 4.dp),
                        ) {
                            TextButton(onClick = { viewing = item }) { Text("دیدن پیام‌ها") }
                            TextButton(onClick = { vm.unblock(item.number) }) { Text("آزاد کن") }
                        }
                    }
                    HorizontalDivider()
                }
                if (current.size > 100) {
                    Text(
                        "و " + PhoneNumbers.toPersianDigits((current.size - 100).toString()) + " شمارهٔ دیگر…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }

    viewing?.let { item ->
        QuarantineDialog(vm = vm, item = item, onClose = { viewing = null })
    }
}

@Composable
private fun BlockedHeaderRow(
    item: BlockedNumber,
    messageCount: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    onShowMessages: () -> Unit,
    onUnblock: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Filled.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                PhoneNumbers.toEnglishDigits(item.number),
                style = MaterialTheme.typography.bodyMedium,
            )
            val reason = item.reason
            Text(
                text = when {
                    !reason.isNullOrBlank() -> reason
                    else -> dateLabel(item.createdAt)
                },
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (messageCount > 0) {
            Text(
                PhoneNumbers.toPersianDigits(messageCount.toString()) + " پیام",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(4.dp))
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "گزینه‌ها")
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("دیدن پیام‌ها") },
                    onClick = { menuOpen = false; onShowMessages() },
                )
                DropdownMenuItem(
                    text = { Text("آزاد کن") },
                    onClick = { menuOpen = false; onUnblock() },
                )
            }
        }
    }
}

@Composable
private fun QuarantineDialog(vm: SettingsViewModel, item: BlockedNumber, onClose: () -> Unit) {
    val flow = remember(item.number) { vm.messagesFor(item.number) }
    val messages: List<StoredMessage> by flow.collectAsState(initial = emptyList<StoredMessage>())

    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Column {
                Text(PhoneNumbers.toEnglishDigits(item.number), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (messages.isEmpty()) "پیامی در آرشیو نیست"
                    else PhoneNumbers.toPersianDigits(messages.size.toString()) + " پیام",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            if (messages.isEmpty()) {
                Text(
                    "پیام‌های این شماره در آرشیو گوشی پیدا نشد.",
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    items(messages.asReversed(), key = { it.id }) { message ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text(
                                dateLabel(message.date),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(message.body, style = MaterialTheme.typography.bodyMedium)
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("بستن") } },
        dismissButton = {
            TextButton(onClick = { vm.unblock(item.number); onClose() }) { Text("آزاد کن") }
        },
    )
}

private fun dateLabel(millis: Long): String {
    val parts = PersianDate.parts(millis)
    return PhoneNumbers.toPersianDigits(parts.day.toString()) + " " +
        PersianDate.monthName(parts.month) + " " +
        PhoneNumbers.toPersianDigits(parts.year.toString())
}

@Composable
fun NumberLookupCard(vm: SettingsViewModel) {
    val report by vm.numberReport.collectAsState()
    var query by remember { mutableStateOf("") }

    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text("بررسی یک شماره", style = MaterialTheme.typography.titleSmall)
            Text(
                "اگر مخاطبی در فهرست گفتگوها نیست، شماره‌اش را بزن تا بفهمی مسدود است، آرشیو شده، یا پیامی ندارد.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("مثلاً 09167407500") },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { vm.lookupNumber(query) }) { Text("بررسی") }
            }
            report?.let { r ->
                Spacer(Modifier.height(8.dp))
                if (!r.found) {
                    Text(
                        "هیچ پیامی از این شماره در پایگاه داده نیست. یک‌بار «همگام‌سازی کامل» را بزن.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    Text(
                        "یافت شد: " + PhoneNumbers.toEnglishDigits(r.address ?: "") +
                            " — " + PhoneNumbers.toPersianDigits(r.messageCount.toString()) + " پیام",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "وضعیت: " + when {
                            r.blocked && r.archived -> "مسدود و آرشیو"
                            r.blocked -> "مسدود"
                            r.archived -> "آرشیو"
                            else -> "عادی"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (r.blocked) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "در تب‌ها: " + if (r.tabs.isEmpty()) "هیچ‌کدام" else r.tabs.joinToString("، "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (r.blocked) {
                        TextButton(onClick = { vm.unblockNumber(r.query) }) { Text("رفع مسدودی") }
                    }
                    if (r.archived && r.threadId != null) {
                        TextButton(onClick = { vm.unarchiveThread(r.threadId) }) { Text("خروج از آرشیو") }
                    }
                }
            }
        }
    }
}

@Composable
fun TrashCard(vm: SettingsViewModel) {
    val trash by vm.trash.collectAsState()
    var confirmEmpty by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }

    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("سطل آشغال پیام‌ها", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(
                    PhoneNumbers.toPersianDigits(trash.size.toString()),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "پیام و گفتگویی که پاک می‌کنی، اول اینجا می‌آید و تا خالی نکردن سطل قابل بازگردانی است.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (trash.isEmpty()) {
                Text(
                    "سطل خالی است.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "بستن فهرست" else "دیدن پیام‌ها")
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { confirmEmpty = true }) { Text("خالی کردن سطل") }
                }
                if (expanded) {
                    Column(Modifier.heightIn(max = 320.dp)) {
                        LazyColumn {
                            items(trash, key = { it.id }) { entry ->
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            entry.body.ifBlank { "(بدون متن)" },
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            PhoneNumbers.toEnglishDigits(entry.address),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    TextButton(onClick = { vm.restoreTrash(entry.id) }) { Text("بازگردانی") }
                                    TextButton(onClick = { vm.deleteTrash(entry.id) }) {
                                        Text("حذف", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("خالی کردن سطل آشغال") },
            text = { Text("همهٔ پیام‌های داخل سطل برای همیشه پاک می‌شوند. مطمئنی؟") },
            confirmButton = {
                TextButton(onClick = {
                    vm.emptyTrash()
                    confirmEmpty = false
                }) { Text("خالی کن", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmpty = false }) { Text("بی‌خیال") }
            },
        )
    }
}
