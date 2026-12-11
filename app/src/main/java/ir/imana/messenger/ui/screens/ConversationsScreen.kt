package ir.imana.messenger.ui.screens

import android.app.Application
import android.app.role.RoleManager
import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import ir.imana.messenger.data.db.BlockedNumber
import ir.imana.messenger.data.SmsRepository
import ir.imana.messenger.data.db.ThreadFlag
import ir.imana.messenger.data.db.withArchive
import ir.imana.messenger.data.db.withMute
import ir.imana.messenger.data.db.withPin
import ir.imana.messenger.data.model.Conversation
import ir.imana.messenger.data.model.MessageHit
import ir.imana.messenger.di.ServiceLocator
import ir.imana.messenger.util.PhoneNumbers
import ir.imana.messenger.util.SearchWords
import ir.imana.messenger.util.SimUtils
import ir.imana.messenger.util.TimeFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class ConversationsViewModel(app: Application) : AndroidViewModel(app) {

    private val locator = ServiceLocator.get(app)
    private val flagDao = locator.db.threadFlagDao()
    private val blockedDao = locator.db.blockedDao()
    private val tabDao = locator.db.tabDao()

    val query = MutableStateFlow("")
    val showArchived = MutableStateFlow(false)

    val tabs: StateFlow<List<ir.imana.messenger.data.db.TabGroup>> = tabDao.flowGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selectedTab = MutableStateFlow<Long?>(null)

    val tabMembers: StateFlow<Map<Long, TabMembers>> = tabDao.flowMembers()
        .map { list -> TabFiltering.group(list) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val tabUnread: StateFlow<Map<Long, Int>> = combine(
        locator.smsRepo.conversationsFlow(),
        tabMembers,
    ) { list, members ->
        members.mapValues { (_, tab) ->
            list.filter { !it.blocked && !it.archived && tab.contains(it) }.sumOf { it.unreadCount }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val tabFilter = combine(selectedTab, tabMembers) { id, members -> id to members }

    private val membership = ir.imana.messenger.data.TabMembershipService(
        tabDao = tabDao,
        blockedDao = blockedDao,
        flagDao = flagDao,
    )

    // مسدود و آرشیو هم نشان داده می‌شوند؛ وگرنه مخاطبِ پنهان در فهرست انتخاب پیدا نمی‌شد.
    val pickable: StateFlow<List<Conversation>> = locator.smsRepo.conversationsFlow()
        .map { list -> list.sortedWith(compareBy({ it.blocked }, { it.archived }, { -it.date })) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectTab(id: Long?) {
        selectedTab.value = id
        viewModelScope.launch { locator.settings.setSelectedTab(id) }
    }

    init {
        viewModelScope.launch {
            val saved = locator.settings.selectedTab.first()
            if (saved > 0L) selectedTab.value = saved
        }
    }

    fun createTab(name: String, withAddress: String? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = tabDao.insertGroup(
                ir.imana.messenger.data.db.TabGroup(name = name.trim(), position = tabDao.maxPosition() + 1)
            )
            if (withAddress != null) {
                tabDao.addMember(ir.imana.messenger.data.db.TabMember(id, PhoneNumbers.canonical(withAddress)))
            }
            selectedTab.value = id
        }
    }

    fun renameTab(id: Long, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { tabDao.rename(id, name.trim()) }
    }

    fun deleteTab(id: Long) {
        viewModelScope.launch {
            tabDao.clearMembers(id)
            tabDao.deleteGroup(id)
            if (selectedTab.value == id) selectedTab.value = null
        }
    }

    fun toggleMember(tabId: Long, conversation: Conversation) {
        val canonical = PhoneNumbers.canonical(conversation.address)
        viewModelScope.launch {
            val current = tabMembers.value[tabId]
            if (current != null && current.contains(conversation)) {
                membership.remove(tabId, conversation)
            } else {
                membership.add(tabId, conversation)
            }
        }
    }

    fun isMember(tabId: Long, conversation: Conversation): Boolean =
        tabMembers.value[tabId]?.contains(conversation) ?: false

    val conversations: StateFlow<List<Conversation>> = combine(
        locator.smsRepo.conversationsFlow(),
        locator.settings.allDrafts(),
        query,
        showArchived,
        tabFilter,
    ) { raw, drafts, q, archived, filter ->
        val list = raw.map { c ->
            val draft = drafts[PhoneNumbers.canonical(c.address)]
            if (draft.isNullOrBlank()) c else c.copy(draft = draft)
        }
        val normalized = q.trim()
        val tabId = filter.first
        val members = filter.second
        list.filter { it.archived == archived && !it.blocked }
            .filter { c -> TabFiltering.apply(listOf(c), tabId, members).isNotEmpty() }
            .filter { c ->
                normalized.isEmpty() ||
                    c.title.contains(normalized, ignoreCase = true) ||
                    SearchWords.containsWord(c.snippet, normalized) ||
                    c.address.contains(normalized, ignoreCase = true)
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val confirmTwice: StateFlow<Boolean> = locator.settings.confirmTwiceEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val groupingMode: StateFlow<String> = locator.settings.groupingMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "tree")

    val syncing: StateFlow<Boolean> = locator.smsRepo.syncing

    private val _diagnostics = MutableStateFlow<SmsRepository.Diagnostics?>(null)
    val diagnostics: StateFlow<SmsRepository.Diagnostics?> = _diagnostics

    fun loadDiagnostics(listedCount: Int) {
        viewModelScope.launch { _diagnostics.value = locator.smsRepo.diagnostics(listedCount) }
    }

    fun expandAll(conversations: List<Conversation>) {
        val keys = conversations.map { PersianDate.parts(it.date) }
            .flatMap { setOf("y" + it.year, "m" + it.year + "-" + it.month) }
            .toSet()
        viewModelScope.launch { locator.settings.setExpandedNodes(keys) }
    }

    val expandedNodes: StateFlow<Set<String>> = locator.settings.expandedNodes
        .map { parseNodes(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), defaultNodes())

    fun syncNow(forceFull: Boolean) {
        viewModelScope.launch { locator.smsRepo.runSync(forceFull) }
    }

    fun setGroupingMode(mode: String) {
        viewModelScope.launch { locator.settings.setGroupingMode(mode) }
    }

    fun toggleNode(key: String) {
        viewModelScope.launch {
            val current = parseNodes(locator.settings.expandedNodes.first())
            val next = if (key in current) current - key else current + key
            locator.settings.setExpandedNodes(next)
        }
    }

    private fun defaultNodes(): Set<String> {
        val today = PersianDate.today()
        return setOf("y" + today.year, "m" + today.year + "-" + today.month)
    }

    private fun parseNodes(raw: String): Set<String> = when {
        raw.isBlank() -> defaultNodes()
        raw == "-" -> emptySet()
        else -> raw.split(",").filter { it.isNotBlank() }.toSet()
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val hits: StateFlow<List<MessageHit>> = query
        .debounce(250)
        .map { it.trim() }
        .distinctUntilChanged()
        .flatMapLatest { q: String ->
            kotlinx.coroutines.flow.flow<List<MessageHit>> {
                emit(
                    if (q.length >= 2) locator.smsRepo.searchMessages(q)
                    else emptyList<MessageHit>()
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch { locator.contacts.ensureCache(force = true) }
    }

    fun refresh() = locator.smsRepo.refresh()

    fun togglePin(conversation: Conversation) {
        viewModelScope.launch {
            val current = flagDao.forThread(conversation.threadId)
            flagDao.upsert(current.withPin(conversation.threadId, !(current?.pinned ?: false)))
        }
    }

    fun toggleArchive(conversation: Conversation) {
        viewModelScope.launch {
            val current = flagDao.forThread(conversation.threadId)
            flagDao.upsert(current.withArchive(conversation.threadId, !(current?.archived ?: false)))
        }
    }

    fun toggleMute(conversation: Conversation) {
        viewModelScope.launch {
            val current = flagDao.forThread(conversation.threadId)
            flagDao.upsert(current.withMute(conversation.threadId, !(current?.muted ?: false)))
        }
    }

    fun block(conversation: Conversation) {
        viewModelScope.launch {
            blockedDao.insert(BlockedNumber(PhoneNumbers.canonical(conversation.address)))
            locator.smsRepo.refresh()
        }
    }

    fun delete(conversation: Conversation) {
        viewModelScope.launch {
            locator.smsRepo.deleteThread(conversation.threadId)
            flagDao.delete(conversation.threadId)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ConversationsScreen(
    onOpenChat: (Long, String) -> Unit,
    onOpenMessage: (Long, String, Long) -> Unit,
    onNewMessage: () -> Unit,
    onOpenSettings: () -> Unit,
    vm: ConversationsViewModel = viewModel(),
) {
    val items by vm.conversations.collectAsState()
    val hits by vm.hits.collectAsState()
    val query by vm.query.collectAsState()
    val archived by vm.showArchived.collectAsState()
    var searchOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val topScope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }
    val confirmTwice by vm.confirmTwice.collectAsState()
    val groupingMode by vm.groupingMode.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val diagnostics by vm.diagnostics.collectAsState()
    LaunchedEffect(items.isEmpty()) {
        if (items.isEmpty()) vm.loadDiagnostics(0)
    }
    val expandedNodes by vm.expandedNodes.collectAsState()
    var pendingAction by remember { mutableStateOf<ConfirmAction?>(null) }
    val tabs by vm.tabs.collectAsState()
    val tabUnread by vm.tabUnread.collectAsState()
    val selectedTab by vm.selectedTab.collectAsState()
    val pickable by vm.pickable.collectAsState()
    val tabMembers by vm.tabMembers.collectAsState()
    var newTabOpen by remember { mutableStateOf(false) }
    var addMembersOpen by remember { mutableStateOf(false) }
    var assignTo by remember { mutableStateOf<Conversation?>(null) }
    val activeTab = tabs.firstOrNull { it.id == selectedTab }

    val today = remember { PersianDate.today() }
    val yesterday = remember { PersianDate.yesterday() }
    // گروهِ جدیدترین پیام همیشه باز است، وگرنه گفتگوی تازه داخل گروه بسته گم می‌شود.
    val effectiveExpanded = remember(expandedNodes, items) {
        expandedNodes + autoExpandKeys(items) { PersianDate.parts(it) }
    }
    val grouped = remember(items, groupingMode, effectiveExpanded, query, today, yesterday) {
        val useTree = groupingMode == "tree" && query.isBlank()
        if (useTree) {
            treeItems(items, { PersianDate.parts(it) }, today, yesterday, effectiveExpanded)
        } else {
            flatItems(items, { PersianDate.parts(it) }, today, yesterday)
        }
    }
    val visibleRows = grouped.count { it is ConversationItem.Row }

    val context = LocalContext.current
    var askDefault by remember { mutableStateOf(!SimUtils.isDefaultSmsApp(context)) }
    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { askDefault = !SimUtils.isDefaultSmsApp(context) }

    if (askDefault) {
        AlertDialog(
            onDismissRequest = { askDefault = false },
            title = { Text("ایمانا اپ پیامک پیش‌فرض نیست") },
            text = {
                Text(
                    "تا وقتی ایمانا پیش‌فرض نباشد، پیام‌های تازه در گفتگوها ذخیره نمی‌شوند " +
                        "و پیام‌های ارسالی در دفترچه گوشی نمی‌مانند. با یک ضربه فعالش کن."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val roleManager = context.getSystemService(RoleManager::class.java)
                        roleManager?.createRequestRoleIntent(RoleManager.ROLE_SMS)
                            ?.let { roleLauncher.launch(it) }
                    }
                    askDefault = false
                }) { Text("پیش‌فرض کن") }
            },
            dismissButton = {
                TextButton(onClick = { askDefault = false }) { Text("بعداً") }
            },
        )
    }

    Scaffold(
        topBar = {
            Column {
            if (searchOpen) {
                TextField(
                    value = query,
                    onValueChange = { vm.query.value = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("جستجو در گفتگوها و متن پیام‌ها") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = {
                            searchOpen = false
                            vm.query.value = ""
                        }) { Icon(Icons.Filled.Close, contentDescription = "بستن") }
                    },
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    singleLine = true,
                )
            } else {
                TopAppBar(
                    title = {
                        Text(
                            if (archived) "آرشیو" else "پیام‌رسان ایمانا",
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    actions = {
                        IconButton(onClick = {
                            vm.setGroupingMode(if (groupingMode == "tree") "flat" else "tree")
                        }) {
                            Icon(
                                if (groupingMode == "tree") Icons.Filled.ViewList else Icons.Filled.AccountTree,
                                contentDescription = if (groupingMode == "tree") "نمایش خطی" else "نمایش درختی",
                            )
                        }
                        IconButton(onClick = { searchOpen = true }) {
                            Icon(Icons.Filled.Search, contentDescription = "جستجو")
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "بیشتر")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (archived) "بازگشت به گفتگوها" else "آرشیو") },
                                    leadingIcon = {
                                        Icon(
                                            if (archived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        vm.showArchived.value = !archived
                                        menuOpen = false
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("تنظیمات") },
                                    onClick = {
                                        menuOpen = false
                                        onOpenSettings()
                                    },
                                )
                            }
                        }
                    },
                )
            }
                if (!archived) {
                    TabChipsRow(
                        tabs = tabs,
                        unread = tabUnread,
                        selected = selectedTab,
                        onSelect = { vm.selectTab(it) },
                        onCreate = { newTabOpen = true },
                    )
                    TabScopeBanner(
                        tab = activeTab,
                        shown = items.size,
                        onShowAll = { vm.selectTab(null) },
                    )
                    val hiddenRows = items.size - visibleRows
                    if (groupingMode == "tree" && query.isBlank() && hiddenRows > 0) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { vm.expandAll(items) }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                PhoneNumbers.toPersianDigits(hiddenRows.toString()) +
                                    " گفتگو در گروه‌های بستهٔ تاریخ است",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "باز کردن همه",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            androidx.compose.foundation.layout.Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (activeTab != null) {
                    SmallFloatingActionButton(onClick = { addMembersOpen = true }) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = "افزودن مخاطب")
                    }
                }
                AnimatedVisibility(visible = listState.firstVisibleItemIndex > 3) {
                    SmallFloatingActionButton(
                        onClick = { topScope.launch { listState.animateScrollToItem(0) } },
                    ) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = "برگشت به بالا")
                    }
                }
                ExtendedFloatingActionButton(
                    onClick = onNewMessage,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("پیام جدید") },
                )
            }
        },
    ) { padding ->
        if (items.isEmpty() && hits.isEmpty()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                if (activeTab != null && query.isBlank()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 28.dp),
                    ) {
                        Icon(
                            Icons.Filled.PersonAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(Modifier.size(10.dp))
                        Text(
                            "تب «" + activeTab.name + "» خالی است",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.size(4.dp))
                        Text(
                            "مخاطب‌هایی که می‌خواهی همیشه دم دست باشند را اینجا اضافه کن.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.size(12.dp))
                        Button(onClick = { addMembersOpen = true }) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null)
                            Spacer(Modifier.size(6.dp))
                            Text("افزودن مخاطب")
                        }
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (archived) "آرشیو خالی است" else "هنوز گفتگویی نیست",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            "برای شروع، «پیام جدید» را بزنید",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                if (query.isNotBlank() && hits.isNotEmpty()) {
                    item(key = "hits-header") {
                        Text(
                            "پیام‌ها (" + PhoneNumbers.toPersianDigits(hits.size.toString()) + ")",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    items(hits, key = { "hit-" + it.messageId }) { hit ->
                        MessageHitRow(
                            hit = hit,
                            query = query,
                            onClick = { onOpenMessage(hit.threadId, hit.address, hit.messageId) },
                        )
                    }
                    item(key = "conv-header") {
                        Text(
                            "گفتگوها",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                if (syncing && items.isEmpty()) {
                    item(key = "sync-banner") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "در حال ساخت دفترچه پیام‌ها…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (items.isNotEmpty() && visibleRows == 0 && query.isBlank()) {
                    item(key = "collapsed-notice") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                "همه سال‌ها جمع شده‌اند. برای دیدن گفتگوها بازشان کن.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = { vm.expandAll(items) }) {
                                Text("باز کردن همه")
                            }
                        }
                    }
                }

                if (!syncing && items.isEmpty() && query.isBlank()) {
                    item(key = "empty-state") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                if (archived) "چیزی در آرشیو نیست." else "هیچ گفتگویی نمایش داده نمی‌شود.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val d = diagnostics
                            if (d != null) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "گوشی: " + countText(d.providerCount) +
                                        "  ·  دفترچه: " + countText(d.dbCount) +
                                        "  ·  خلاصه‌ها: " + countText(d.summaryCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (d.error != null) {
                                    Text(
                                        d.error,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            if (!archived) {
                                Spacer(Modifier.width(10.dp))
                                Button(onClick = { vm.syncNow(false) }) {
                                    Text("همگام‌سازی با گوشی")
                                }
                            }
                        }
                    }
                }

                grouped.forEach { item ->
                    when (item) {
                        is ConversationItem.Header -> {
                            if (item.level == 2) {
                                stickyHeader(key = item.key) { DayHeader(item.label) }
                            } else {
                                item(key = item.key) {
                                    SectionHeader(
                                        label = item.label,
                                        count = item.count,
                                        expanded = item.expanded,
                                        onClick = { vm.toggleNode(item.key) },
                                    )
                                }
                            }
                        }
                        is ConversationItem.Row -> {
                            val conversation = item.conversation
                            item(key = "${conversation.threadId}-${conversation.address}") {
                                ConversationRow(
                                    conversation = conversation,
                                    onClick = { onOpenChat(conversation.threadId, conversation.address) },
                                    onPin = { vm.togglePin(conversation) },
                                    onArchive = { vm.toggleArchive(conversation) },
                                    onMute = { vm.toggleMute(conversation) },
                                    onAssignTab = { assignTo = conversation },
                                    onBlock = {
                                        pendingAction = ConfirmAction(
                                            title = "مسدودسازی شماره",
                                            text = "پیام‌های «" + conversation.title + "» دیگر نمایش داده نمی‌شوند و ارسال به این شماره مسدود می‌شود.",
                                            confirmLabel = "مسدود کن",
                                        ) { vm.block(conversation) }
                                    },
                                    onDelete = {
                                        pendingAction = ConfirmAction(
                                            title = "حذف گفتگو",
                                            text = "همه پیام‌های «" + conversation.title + "» حذف می‌شود.",
                                            confirmLabel = "حذف قطعی",
                                        ) { vm.delete(conversation) }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingAction?.let { action ->
        ConfirmTwiceDialog(
            title = action.title,
            text = action.text,
            confirmLabel = action.confirmLabel,
            twoStep = confirmTwice,
            onConfirm = {
                pendingAction = null
                action.action()
            },
            onDismiss = { pendingAction = null },
        )
    }

    if (newTabOpen) {
        NewTabDialog(
            onDismiss = { newTabOpen = false },
            onCreate = { name ->
                vm.createTab(name)
                newTabOpen = false
            },
        )
    }
    if (addMembersOpen && activeTab != null) {
        AddMembersDialog(
            tabName = activeTab.name,
            conversations = pickable,
            members = { c -> tabMembers[activeTab.id]?.contains(c) ?: false },
            onToggle = { vm.toggleMember(activeTab.id, it) },
            onDismiss = { addMembersOpen = false },
        )
    }
    assignTo?.let { conversation ->
        AssignTabsDialog(
            title = conversation.title,
            tabs = tabs,
            isMember = { tabId -> vm.isMember(tabId, conversation) },
            onToggle = { tabId -> vm.toggleMember(tabId, conversation) },
            onCreateTab = {
                assignTo = null
                newTabOpen = true
            },
            onDismiss = { assignTo = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageHitRow(
    hit: MessageHit,
    query: String,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                hit.name ?: PhoneNumbers.toEnglishDigits(hit.address),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                TimeFormat.conversationTime(hit.date),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.size(2.dp))
        Text(
            highlight(snippetAround(hit.body, query), query, Color(0xFFFFF176)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: Conversation,
    onClick: () -> Unit,
    onPin: () -> Unit,
    onArchive: () -> Unit,
    onMute: () -> Unit,
    onAssignTab: () -> Unit,
    onBlock: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = { menu = true })
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(conversation.title, conversation.address)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (conversation.pinned) {
                        Icon(
                            Icons.Filled.PushPin,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    if (conversation.muted) {
                        Icon(
                            Icons.Filled.NotificationsOff,
                            contentDescription = "اعلان خاموش است",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        conversation.displayName ?: PhoneNumbers.toEnglishDigits(conversation.address),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (conversation.unreadCount > 0) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        TimeFormat.conversationTime(conversation.date),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (conversation.unreadCount > 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.size(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (conversation.draft != null) {
                        Text(
                            "پیش‌نویس:",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            conversation.draft,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Text(
                            conversation.snippet.ifBlank { "—" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (conversation.pendingCount > 0) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "در صف",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (conversation.unreadCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 7.dp, vertical = 1.dp),
                        ) {
                            Text(
                                PhoneNumbers.toPersianDigits(conversation.unreadCount.toString()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(if (conversation.pinned) "برداشتن سنجاق" else "سنجاق کردن") },
                leadingIcon = { Icon(Icons.Filled.PushPin, contentDescription = null) },
                onClick = {
                    menu = false
                    onPin()
                },
            )
            DropdownMenuItem(
                text = { Text(if (conversation.archived) "خروج از آرشیو" else "آرشیو") },
                leadingIcon = { Icon(Icons.Filled.Archive, contentDescription = null) },
                onClick = {
                    menu = false
                    onArchive()
                },
            )
            DropdownMenuItem(
                text = { Text("افزودن به تب…") },
                leadingIcon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
                onClick = {
                    menu = false
                    onAssignTab()
                },
            )
            DropdownMenuItem(
                text = { Text(if (conversation.muted) "روشن کردن اعلان" else "خاموش کردن اعلان") },
                leadingIcon = {
                    Icon(
                        if (conversation.muted) Icons.Filled.Notifications else Icons.Filled.NotificationsOff,
                        contentDescription = null,
                    )
                },
                onClick = {
                    menu = false
                    onMute()
                },
            )
            DropdownMenuItem(
                text = { Text("مسدودسازی شماره") },
                leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null) },
                onClick = {
                    menu = false
                    onBlock()
                },
            )
            DropdownMenuItem(
                text = { Text("حذف گفتگو") },
                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                onClick = {
                    menu = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
fun Avatar(title: String, address: String, size: Int = 48) {
    val palette = listOf(
        Color(0xFF0E7C66),
        Color(0xFF1D4ED8),
        Color(0xFF9D174D),
        Color(0xFFB45309),
        Color(0xFF6D28D9),
        Color(0xFF0F766E),
    )
    val color = palette[Math.floorMod(address.hashCode(), palette.size)]
    Surface(
        modifier = Modifier.size(size.dp),
        shape = RoundedCornerShape(16.dp),
        color = color.copy(alpha = 0.18f),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = title.take(1).ifBlank { "؟" },
                style = MaterialTheme.typography.titleMedium,
                color = color,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun SectionHeader(
    label: String,
    count: Int?,
    expanded: Boolean?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (expanded != null) {
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandMore else Icons.Filled.ChevronLeft,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        if (count != null) {
            Text(
                text = PhoneNumbers.toPersianDigits(count.toString()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DayHeader(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

private fun countText(value: Int): String =
    if (value < 0) "خطا" else PhoneNumbers.toPersianDigits(value.toString())
