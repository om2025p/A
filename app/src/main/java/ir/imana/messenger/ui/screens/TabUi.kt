package ir.imana.messenger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Surface
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.imana.messenger.data.db.TabGroup
import ir.imana.messenger.data.model.Conversation
import ir.imana.messenger.util.PhoneNumbers

@Composable
fun TabChipsRow(
    tabs: List<TabGroup>,
    unread: Map<Long, Int>,
    selected: Long?,
    onSelect: (Long?) -> Unit,
    onCreate: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AssistChip(
            onClick = { onSelect(null) },
            label = { Text("همه") },
            colors = chipColors(selected == null),
        )
        tabs.forEach { tab ->
            val unreadCount = unread[tab.id] ?: 0
            AssistChip(
                onClick = { onSelect(tab.id) },
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tab.name)
                        if (unreadCount > 0) {
                            Spacer(Modifier.width(6.dp))
                            Box(
                                Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    PhoneNumbers.toPersianDigits(unreadCount.toString()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                        }
                    }
                },
                colors = chipColors(selected == tab.id),
            )
        }
        AssistChip(
            onClick = onCreate,
            label = { Text("+ تب تازه") },
            colors = chipColors(false),
        )
    }
}

@Composable
private fun chipColors(active: Boolean) = AssistChipDefaults.assistChipColors(
    containerColor = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
    labelColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
fun NewTabDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تب تازه") },
        text = {
            Column {
                Text(
                    "یک نام کوتاه بگذار؛ مثلاً «خانواده»، «کار»، «پزشک»",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(20) },
                    singleLine = true,
                    label = { Text("نام تب") },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name.trim()) }, enabled = name.isNotBlank()) {
                Text("ساختن")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } },
    )
}

/** محتوای انتخاب مخاطب: کل ردیف کلیک‌پذیر است، نه فقط مربع تیک. */
@Composable
fun MembersPickerContent(
    tabName: String,
    conversations: List<Conversation>,
    isMember: (Conversation) -> Boolean,
    onToggle: (Conversation) -> Unit,
    onClose: () -> Unit,
) {
    var q by remember { mutableStateOf("") }
    val filtered = remember(conversations, q) {
        val needle = q.trim()
        if (needle.isEmpty()) conversations
        else conversations.filter {
            it.title.contains(needle, ignoreCase = true) ||
                PhoneNumbers.toEnglishDigits(it.address).contains(PhoneNumbers.toEnglishDigits(needle))
        }
    }
    val chosen = conversations.count { isMember(it) }
    val hidden = conversations.count { it.blocked || it.archived }

    Column(Modifier.fillMaxWidth()) {
        Text(
            "افزودن مخاطب به «" + tabName + "»",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
        )
        OutlinedTextField(
            value = q,
            onValueChange = { q = it },
            singleLine = true,
            placeholder = { Text("جستجوی نام یا شماره") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
        )
        if (hidden > 0) {
            Text(
                "مخاطب مسدود یا آرشیو با افزودن، خودکار به فهرست گفتگوها برمی‌گردد.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
            )
        }
        if (filtered.isEmpty()) {
            Text(
                "گفتگویی پیدا نشد.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(18.dp),
            )
        } else {
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                items(filtered, key = { it.threadId.toString() + "|" + it.address }) { c ->
                    val checked = isMember(c)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(c) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Column(Modifier.weight(1f)) {
                            Text(
                                c.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    PhoneNumbers.toEnglishDigits(c.address),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (c.blocked) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "مسدود",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                                if (c.archived) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "آرشیو",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (chosen > 0) PhoneNumbers.toPersianDigits(chosen.toString()) + " مخاطب در این تب"
                else "روی هر مخاطب بزن تا اضافه شود",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClose) { Text("تمام") }
        }
    }
}

/** انتخاب مخاطب‌های یک تب از فهرست همهٔ گفتگوها (تمام‌صفحه). */
@Composable
fun AddMembersDialog(
    tabName: String,
    conversations: List<Conversation>,
    members: (Conversation) -> Boolean,
    onToggle: (Conversation) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 560.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            MembersPickerContent(
                tabName = tabName,
                conversations = conversations,
                isMember = members,
                onToggle = onToggle,
                onClose = onDismiss,
            )
        }
    }
}

/** منوی «افزودن به تب…» برای یک مخاطب. */
@Composable
fun AssignTabsDialog(
    title: String,
    tabs: List<TabGroup>,
    isMember: (Long) -> Boolean,
    onToggle: (Long) -> Unit,
    onCreateTab: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("افزودن «" + title + "» به تب") },
        text = {
            Column {
                if (tabs.isEmpty()) {
                    Text(
                        "هنوز تبی نساخته‌ای. با «تب تازه» شروع کن.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                tabs.forEach { tab ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(tab.id) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = isMember(tab.id), onCheckedChange = null)
                        Text(tab.name, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.width(6.dp))
                TextButton(onClick = onCreateTab) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("تب تازه…")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("تمام") } },
    )
}

/** کارت تنظیمات: ساخت، نام‌گذاری و حذف تب‌ها. */
@Composable
fun TabsSettingsCard(vm: SettingsViewModel) {
    val tabs by vm.tabs.collectAsState()
    val counts by vm.tabCounts.collectAsState()
    var newTab by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<TabGroup?>(null) }
    var deleting by remember { mutableStateOf<TabGroup?>(null) }

    SettingCard(title = "تب‌های من") {
        Text(
            "تب‌ها فقط برای دسترسی سریع‌اند؛ پیام‌ها جابه‌جا نمی‌شوند.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))

        CollapsibleSection(
            title = "فهرست تب‌ها",
            count = tabs.size,
            initiallyExpanded = true,
        ) {
            Column(Modifier.fillMaxWidth()) {
                if (tabs.isEmpty()) {
                    Text(
                        "هنوز تبی نساخته‌ای.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                }
                tabs.forEach { tab ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(tab.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(
                            PhoneNumbers.toPersianDigits((counts[tab.id] ?: 0).toString()) + " مخاطب",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        IconButton(onClick = { renaming = tab }) {
                            Icon(Icons.Filled.Edit, contentDescription = "تغییر نام")
                        }
                        IconButton(onClick = { deleting = tab }) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف تب")
                        }
                    }
                    HorizontalDivider()
                }
                TextButton(onClick = { newTab = true }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("تب تازه")
                }
            }
        }
    }

    if (newTab) {
        NewTabDialog(
            onDismiss = { newTab = false },
            onCreate = { name -> vm.createTab(name); newTab = false },
        )
    }
    renaming?.let { tab ->
        var value by remember(tab.id) { mutableStateOf(tab.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("تغییر نام تب") },
            text = {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it.take(20) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { vm.renameTab(tab.id, value.trim()); renaming = null },
                    enabled = value.isNotBlank(),
                ) { Text("ذخیره") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("لغو") } },
        )
    }
    deleting?.let { tab ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("حذف تب «" + tab.name + "»") },
            text = { Text("تب حذف می‌شود، ولی گفتگوها و پیام‌ها دست‌نخورده می‌مانند.") },
            confirmButton = {
                TextButton(onClick = { vm.deleteTab(tab.id); deleting = null }) { Text("حذف") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("لغو") } },
        )
    }
}

/** نوار هشدار: «الان فقط مخاطب‌های این تب دیده می‌شوند». */
@Composable
fun TabScopeBanner(
    tab: TabGroup?,
    shown: Int,
    onShowAll: () -> Unit,
) {
    if (tab == null) return
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onShowAll)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "فقط مخاطب‌های تب «" + tab.name + "» — " +
                PhoneNumbers.toPersianDigits(shown.toString()) + " گفتگو",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.weight(1f),
        )
        Text(
            "نمایش همه",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
