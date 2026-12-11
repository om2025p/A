package ir.imana.messenger.ui.screens

import android.Manifest
import android.app.Application
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.viewmodel.compose.viewModel
import ir.imana.messenger.data.SettingsRepository
import ir.imana.messenger.data.SmsRepository
import java.util.Locale
import ir.imana.messenger.data.db.BlockedNumber
import ir.imana.messenger.data.db.withArchive
import ir.imana.messenger.di.ServiceLocator
import ir.imana.messenger.util.PhoneNumbers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val locator = ServiceLocator.get(app)

    val undoDelay: StateFlow<Int> = locator.settings.undoDelaySeconds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepository.DEFAULT_UNDO)

    val themeMode: StateFlow<String> = locator.settings.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "system")

    val notifications: StateFlow<Boolean> = locator.settings.notificationsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val deliveryReports: StateFlow<Boolean> = locator.settings.deliveryReportsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val syncing: StateFlow<Boolean> = locator.smsRepo.syncing
    val storedCountFlow: StateFlow<Int> = locator.smsRepo.storedCount
    val lastErrorFlow: StateFlow<String?> = locator.smsRepo.lastError
    val lastSyncFlow: StateFlow<Long> = locator.smsRepo.lastSyncAt
    val providerTotalFlow: StateFlow<Int> = locator.smsRepo.providerTotal
    private val _diagnostics = MutableStateFlow<SmsRepository.Diagnostics?>(null)
    val diagnostics: StateFlow<SmsRepository.Diagnostics?> = _diagnostics

    fun loadDiagnostics() {
        viewModelScope.launch { _diagnostics.value = locator.smsRepo.diagnostics(0) }
    }

    fun syncNow(forceFull: Boolean) {
        viewModelScope.launch { locator.smsRepo.runSync(forceFull) }
    }

    fun refreshCounters() {
        viewModelScope.launch { locator.smsRepo.refreshCounters() }
    }

    val groupingMode: StateFlow<String> = locator.settings.groupingMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "tree")

    fun setGroupingMode(mode: String) {
        viewModelScope.launch { locator.settings.setGroupingMode(mode) }
    }

    suspend fun loadStats(): SettingsStats = withContext(Dispatchers.IO) {
        val dao = locator.db.messageDao()
        val total = runCatchingCount { dao.count() }
        val incoming = runCatchingCount { dao.incomingCount() }
        val outgoing = runCatchingCount { dao.outgoingCount() }
        val unread = runCatchingCount { dao.unreadCount() }
        val years = try {
            val buckets = LinkedHashMap<Int, Int>()
            dao.allDates().forEach { millis ->
                val year = PersianDate.parts(millis).year
                buckets[year] = (buckets[year] ?: 0) + 1
            }
            buckets.entries.sortedByDescending { it.key }.map { it.key to it.value }
        } catch (_: Throwable) {
            emptyList()
        }
        val app = getApplication<Application>()
        val dbFile = app.getDatabasePath("imana.db")
        val bytes = listOf("", "-wal", "-shm").sumOf { suffix ->
            try {
                val file = java.io.File(dbFile.path + suffix)
                if (file.exists()) file.length() else 0L
            } catch (_: Throwable) {
                0L
            }
        }
        SettingsStats(total, incoming, outgoing, unread, years, bytes)
    }

    private suspend fun runCatchingCount(block: suspend () -> Int): Int =
        try {
            block()
        } catch (_: Throwable) {
            0
        }

    val confirmTwice: StateFlow<Boolean> = locator.settings.confirmTwiceEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val tariff: StateFlow<Int> = locator.settings.smsTariff
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val trash: StateFlow<List<ir.imana.messenger.data.db.TrashEntry>> =
        locator.db.trashDao().flowAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun restoreTrash(id: Long) {
        viewModelScope.launch { locator.smsRepo.restoreTrash(id) }
    }

    fun deleteTrash(id: Long) {
        viewModelScope.launch { locator.db.trashDao().delete(id) }
    }

    fun emptyTrash() {
        viewModelScope.launch { locator.smsRepo.emptyTrash() }
    }

    val blocked: StateFlow<List<BlockedNumber>> = locator.db.blockedDao().all()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    data class NumberReport(
        val query: String,
        val canonical: String,
        val address: String?,
        val threadId: Long?,
        val messageCount: Int,
        val blocked: Boolean,
        val archived: Boolean,
        val tabs: List<String>,
    ) {
        val found: Boolean get() = address != null
    }

    private val _numberReport = MutableStateFlow<NumberReport?>(null)
    val numberReport: StateFlow<NumberReport?> = _numberReport

    fun lookupNumber(raw: String) {
        viewModelScope.launch {
            val canonical = PhoneNumbers.canonical(raw)
            if (canonical.isEmpty()) {
                _numberReport.value = NumberReport(raw, canonical, null, null, 0, false, false, emptyList())
                return@launch
            }
            val messageDao = locator.db.messageDao()
            val address = messageDao.distinctAddresses()
                .firstOrNull { PhoneNumbers.canonical(it) == canonical }
            val threadId = address?.let { messageDao.threadIdForAddress(it) }
            val count = address?.let { messageDao.countForAddress(it) } ?: 0
            val blocked = locator.db.blockedDao().allOnce()
                .any { PhoneNumbers.canonical(it.number) == canonical }
            val archived = threadId?.let { locator.db.threadFlagDao().forThread(it)?.archived } ?: false
            val tabs = locator.db.tabDao().tabNamesFor(threadId ?: 0L, canonical)
            _numberReport.value = NumberReport(
                query = raw,
                canonical = canonical,
                address = address,
                threadId = threadId,
                messageCount = count,
                blocked = blocked,
                archived = archived,
                tabs = tabs,
            )
        }
    }

    fun unblockNumber(raw: String) {
        viewModelScope.launch {
            locator.db.blockedDao().delete(PhoneNumbers.canonical(raw))
            lookupNumber(raw)
        }
    }

    fun unarchiveThread(threadId: Long) {
        viewModelScope.launch {
            val current = locator.db.threadFlagDao().forThread(threadId)
            locator.db.threadFlagDao().upsert(current.withArchive(threadId, false))
            _numberReport.value?.let { lookupNumber(it.query) }
        }
    }

    val tabs: StateFlow<List<ir.imana.messenger.data.db.TabGroup>> =
        locator.db.tabDao().flowGroups()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tabCounts: StateFlow<Map<Long, Int>> =
        locator.db.tabDao().flowCounts()
            .map { list -> list.associate { it.tabId to it.total } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun createTab(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val dao = locator.db.tabDao()
            dao.insertGroup(
                ir.imana.messenger.data.db.TabGroup(name = name.trim(), position = dao.maxPosition() + 1)
            )
        }
    }

    fun renameTab(id: Long, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { locator.db.tabDao().rename(id, name.trim()) }
    }

    fun deleteTab(id: Long) {
        viewModelScope.launch {
            val dao = locator.db.tabDao()
            dao.clearMembers(id)
            dao.deleteGroup(id)
        }
    }

    val addressCounts: StateFlow<List<ir.imana.messenger.data.db.AddressCount>> =
        locator.db.messageDao().countsByAddress()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun messagesFor(number: String): Flow<List<ir.imana.messenger.data.db.StoredMessage>> = flow {
        val addresses = withContext(Dispatchers.IO) {
            runCatching { locator.db.messageDao().distinctAddresses() }.getOrDefault(emptyList())
        }.filter { ir.imana.messenger.util.PhoneNumbers.sameNumber(it, number) }
        if (addresses.isEmpty()) emit(emptyList())
        else emitAll(locator.db.messageDao().flowByAddresses(addresses))
    }

    val messageNoticeTimeout: StateFlow<Int> = locator.settings.messageNoticeTimeout
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ir.imana.messenger.util.NoticeTimeout.DEFAULT_MESSAGES)

    val spamNoticeTimeout: StateFlow<Int> = locator.settings.spamNoticeTimeout
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ir.imana.messenger.util.NoticeTimeout.DEFAULT_SPAM)

    fun setMessageNoticeTimeout(seconds: Int) = viewModelScope.launch { locator.settings.setMessageNoticeTimeout(seconds) }
    fun setSpamNoticeTimeout(seconds: Int) = viewModelScope.launch { locator.settings.setSpamNoticeTimeout(seconds) }

    val autoBlockSpam: StateFlow<Boolean> = locator.settings.autoBlockSpamEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val protectedKeywords: StateFlow<List<String>> = locator.settings.protectedKeywords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ir.imana.messenger.util.SpamDetector.DEFAULT_PROTECTED)

    val spamKeywords: StateFlow<List<String>> = locator.settings.spamKeywords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning

    private val _scanResult = MutableStateFlow<Int?>(null)
    val scanResult: StateFlow<Int?> = _scanResult

    fun setAutoBlockSpam(enabled: Boolean) = viewModelScope.launch { locator.settings.setAutoBlockSpam(enabled) }
    fun addProtectedKeyword(keyword: String) = viewModelScope.launch { locator.settings.addProtectedKeyword(keyword) }
    fun removeProtectedKeyword(keyword: String) = viewModelScope.launch { locator.settings.removeProtectedKeyword(keyword) }
    fun addSpamKeyword(keyword: String) = viewModelScope.launch { locator.settings.addSpamKeyword(keyword) }
    fun removeSpamKeyword(keyword: String) = viewModelScope.launch { locator.settings.removeSpamKeyword(keyword) }

    fun scanSpam() {
        if (_scanning.value) return
        viewModelScope.launch {
            _scanning.value = true
            val count = runCatchingCount { locator.spamBlocker.scanExisting() }
            _scanResult.value = count
            locator.settings.markSpamScanDone()
            _scanning.value = false
        }
    }

    val popupEnabled: StateFlow<Boolean> = locator.settings.popupEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val popupClose: StateFlow<Int> = locator.settings.popupCloseSeconds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepository.DEFAULT_POPUP_CLOSE)

    fun canDrawOverlays(): Boolean = ir.imana.messenger.popup.PopupRouter.canShow(getApplication())

    suspend fun lastCrash(): String? = withContext(Dispatchers.IO) {
        ir.imana.messenger.util.CrashLog.last(getApplication())
    }

    fun clearCrash() = viewModelScope.launch {
        withContext(Dispatchers.IO) { ir.imana.messenger.util.CrashLog.clear(getApplication()) }
        _lastCrash.value = null
    }

    private val _lastCrash = MutableStateFlow<String?>(null)
    val lastCrashFlow: StateFlow<String?> = _lastCrash

    fun loadCrash() = viewModelScope.launch {
        _lastCrash.value = withContext(Dispatchers.IO) {
            ir.imana.messenger.util.CrashLog.last(getApplication())
        }
    }

    fun setPopupEnabled(enabled: Boolean) = viewModelScope.launch { locator.settings.setPopupEnabled(enabled) }
    fun setPopupClose(seconds: Int) = viewModelScope.launch { locator.settings.setPopupCloseSeconds(seconds) }

    fun setUndoDelay(seconds: Int) = viewModelScope.launch { locator.settings.setUndoDelay(seconds) }
    fun setTheme(mode: String) = viewModelScope.launch { locator.settings.setTheme(mode) }
    fun setNotifications(enabled: Boolean) = viewModelScope.launch { locator.settings.setNotifications(enabled) }
    fun setDeliveryReports(enabled: Boolean) = viewModelScope.launch { locator.settings.setDeliveryReports(enabled) }
    fun setTariff(value: Int) = viewModelScope.launch { locator.settings.setTariff(value) }
    fun setConfirmTwice(enabled: Boolean) = viewModelScope.launch { locator.settings.setConfirmTwice(enabled) }

    fun unblock(number: String) = viewModelScope.launch {
        locator.db.blockedDao().delete(number)
        locator.smsRepo.refresh()
    }
}

private fun popupCloseLabel(seconds: Int): String = when {
    seconds <= 0 -> "دستی"
    seconds == 20 -> "۲۰ ثانیه"
    seconds == 30 -> "۳۰ ثانیه"
    seconds == 45 -> "۴۵ ثانیه"
    seconds == 60 -> "۶۰ ثانیه"
    else -> PhoneNumbers.toPersianDigits(seconds.toString()) + " ثانیه"
}

private fun delayLabel(seconds: Int): String = when (seconds) {
    0 -> "بدون تأخیر"
    else -> PhoneNumbers.toPersianDigits(seconds.toString()) + " ثانیه"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: SettingsViewModel = viewModel()) {
    val context = LocalContext.current
    val undoDelay by vm.undoDelay.collectAsState()
    val themeMode by vm.themeMode.collectAsState()
    val notifications by vm.notifications.collectAsState()
    val deliveryReports by vm.deliveryReports.collectAsState()
    val blocked by vm.blocked.collectAsState()
    val tariff by vm.tariff.collectAsState()
    val confirmTwice by vm.confirmTwice.collectAsState()
    val groupingMode by vm.groupingMode.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val storedCount by vm.storedCountFlow.collectAsState()
    val lastError by vm.lastErrorFlow.collectAsState()
    val lastSyncMillis by vm.lastSyncFlow.collectAsState()
    val providerTotal by vm.providerTotalFlow.collectAsState()
    val diagnostics by vm.diagnostics.collectAsState()
    val lastCrash by vm.lastCrashFlow.collectAsState()
    LaunchedEffect(Unit) { vm.loadCrash() }
    val popupEnabled by vm.popupEnabled.collectAsState()
    val popupClose by vm.popupClose.collectAsState()
    var overlayOk by remember { mutableStateOf(vm.canDrawOverlays()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) overlayOk = vm.canDrawOverlays()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var showDiagnostics by remember { mutableStateOf(false) }
    LaunchedEffect(showDiagnostics) {
        if (showDiagnostics) vm.loadDiagnostics()
    }
    var tab by remember { mutableIntStateOf(0) }
    var showRebuild by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refreshCounters() }
    var statsOpen by remember { mutableStateOf(false) }
    var stats by remember { mutableStateOf<SettingsStats?>(null) }
    LaunchedEffect(statsOpen) {
        if (statsOpen) stats = vm.loadStats()
    }
    var showTariffDialog by remember { mutableStateOf(false) }
    var tariffInput by remember { mutableStateOf("") }

    var permissionTick by remember { mutableIntStateOf(0) }
    var showDelayDialog by remember { mutableStateOf(false) }
    var customDelay by remember { mutableStateOf("") }
    var showCustom by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissionTick++ }

    val roleManager = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(RoleManager::class.java)
        } else {
            null
        }
    }
    var isDefaultSms by remember(permissionTick) {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                roleManager?.isRoleHeld(RoleManager.ROLE_SMS) == true
            } else {
                false
            }
        )
    }
    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            isDefaultSms = roleManager?.isRoleHeld(RoleManager.ROLE_SMS) == true
        }
        permissionTick++
    }

    val requiredPermissions = remember {
        mutableListOf(
            Manifest.permission.SEND_SMS,
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.READ_SMS,
            Manifest.permission.READ_CONTACTS,
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    val missingPermissions = remember(permissionTick) {
        requiredPermissions.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("تنظیمات", fontWeight = FontWeight.Bold) }) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val tabTitles = remember { listOf("پیام‌ها", "ارسال", "نمایش", "بیشتر") }
            TabRow(selectedTabIndex = tab) {
                tabTitles.forEachIndexed { index, title ->
                    Tab(
                        selected = tab == index,
                        onClick = { tab = index },
                        text = { Text(title) },
                    )
                }
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {

            when (tab) {
                0 -> {
            SettingCard(title = "اپ پیامک پیش‌فرض") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (isDefaultSms) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = if (isDefaultSms) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isDefaultSms) "ایمانا اپ پیامک پیش‌فرض است"
                        else "ایمانا اپ پیامک پیش‌فرض نیست",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    "برای دریافت و ذخیره پیامک‌ها، برنامه باید اپ پیامک پیش‌فرض باشد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!isDefaultSms && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Spacer(Modifier.width(4.dp))
                    Button(onClick = {
                        val intent = roleManager?.createRequestRoleIntent(RoleManager.ROLE_SMS)
                        if (intent != null) roleLauncher.launch(intent)
                    }) { Text("درخواست اپ پیش‌فرض") }
                }
            }

            SettingCard(title = "مجوزها") {
                if (missingPermissions.isEmpty()) {
                    Text(
                        "همه مجوزهای لازم داده شده است",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    Text(
                        "بدون این مجوزها، ارسال و دریافت پیامک کار نمی‌کند",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.width(4.dp))
                    Button(onClick = { permissionLauncher.launch(missingPermissions.toTypedArray()) }) {
                        Text("دادن مجوزها")
                    }
                }
            }

            SettingCard(title = "همگام‌سازی پیام‌ها") {
                Text(
                    if (syncing) "در حال همگام‌سازی با دفترچه گوشی…"
                    else if (lastError != null) "آخرین تلاش ناموفق: " + lastError
                    else "همگام‌سازی خودکار فعال است. اگر پیامی در فهرست نیست، یک‌بار دستی اجرا کن.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (lastError != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    "گوشی: " + PhoneNumbers.toPersianDigits(providerTotal.toString()) +
                        "  ·  ذخیره‌شده: " + PhoneNumbers.toPersianDigits(storedCount.toString()) +
                        if (lastSyncMillis > 0) "  ·  آخرین: " + timeText(lastSyncMillis) else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (providerTotal in 0 until storedCount) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (providerTotal > storedCount && storedCount >= 0) {
                    Text(
                        "همگام‌سازی کامل نشده؛ دکمه «همگام‌سازی الان» را دوباره بزن.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.size(8.dp))
                Row {
                    Button(onClick = { vm.syncNow(false) }, enabled = !syncing) {
                        Text("همگام‌سازی الان")
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { showRebuild = true }, enabled = !syncing) {
                        Text("بازسازی کامل")
                    }
                }
            }

            SettingCard(title = "تشخیص") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDiagnostics = !showDiagnostics },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "اعداد دقیق برای عیب‌یابی",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (showDiagnostics) Icons.Filled.ExpandLess
                        else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (showDiagnostics) {
                    Spacer(Modifier.size(8.dp))
                    val d = diagnostics
                    if (d == null) {
                        Text(
                            "در حال خواندن…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val rows = listOf(
                            "پیام‌های گوشی" to d.providerCount,
                            "پیام‌های ذخیره‌شده" to d.dbCount,
                            "گفتگوها در دفترچه" to d.threadCount,
                            "گفتگوهای ساخته‌شده" to d.summaryCount,
                            "پیام با تاریخ نامعتبر (قبل ۲۰۰۰)" to d.bogusDateCount,
                            "ردیف‌های رد‌شده در آخرین همگام‌سازی" to d.skippedRows,
                        )
                        rows.forEach { (label, value) ->
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    if (value < 0) "خطا" else PhoneNumbers.toPersianDigits(
                                        value.toString()
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (value < 0) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        if (d.oldestDate > 0) {
                            Text(
                                "قدیمی‌ترین پیام: " + timeText(d.oldestDate),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (d.error != null) {
                            Text(
                                "خطای همگام‌سازی: " + d.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        if (d.rowError != null) {
                            Text(
                                "ردیف معیوب: " + d.rowError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        Spacer(Modifier.size(8.dp))
                        OutlinedButton(onClick = { vm.loadDiagnostics() }) {
                            Text("تازه‌سازی اعداد")
                        }
                    }
                }
            }

            SettingCard(title = "آخرین خطا") {
                val crashText = lastCrash
                if (crashText.isNullOrBlank()) {
                    Text(
                        "خطای ثبت‌شده‌ای نیست",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        crashText.takeLast(1_500),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row {
                        TextButton(onClick = {
                            runCatching {
                                val clipboard = context.getSystemService(
                                    android.content.ClipboardManager::class.java,
                                )
                                clipboard?.setPrimaryClip(
                                    android.content.ClipData.newPlainText("crash", crashText),
                                )
                            }
                        }) { Text("کپی متن") }
                        TextButton(onClick = { vm.clearCrash() }) { Text("پاک کردن") }
                    }
                }
                TextButton(onClick = { vm.loadCrash() }) { Text("تازه‌سازی") }
            }

            SettingCard(title = "آمار پیام‌ها") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { statsOpen = !statsOpen },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (statsOpen) "بستن تفکیک" else "دیدن تفکیک",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (statsOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (statsOpen) {
                    Spacer(Modifier.size(8.dp))
                    val current = stats
                    if (current == null) {
                        Text(
                            "در حال محاسبه…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        StatRow("کل پیام‌ها", formatCount(current.total), bold = true)
                        StatRow("دریافتی", formatCount(current.incoming))
                        StatRow("ارسالی", formatCount(current.outgoing))
                        StatRow("خوانده‌نشده", formatCount(current.unread))
                        Spacer(Modifier.size(8.dp))
                        Text(
                            "به تفکیک سال",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (current.years.isEmpty()) {
                            Text(
                                "هنوز پیامی ثبت نشده است.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            current.years.forEach { (year, count) ->
                                StatRow("سال " + PhoneNumbers.toPersianDigits(year.toString()), formatCount(count))
                            }
                        }
                        Spacer(Modifier.size(8.dp))
                        StatRow("حجم دفترچه", formatBytes(current.dbBytes))
                    }
                }
            }

                }
                1 -> {
            SettingCard(title = "زمان لغو ارسال") {
                Text(
                    "پیام بعد از زدن دکمه ارسال، این مدت در صف می‌ماند تا بتوانی لغو کنی. الان: ${delayLabel(undoDelay)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(4.dp))
                Button(onClick = { showDelayDialog = true }) { Text("تغییر زمان") }
            }

            SettingCard(title = "تعرفه پیامک") {
                Text(
                    if (tariff > 0) {
                        "هر قطعه پیامک " + PhoneNumbers.toPersianDigits(tariff.toString()) +
                            " تومان؛ هزینه تقریبی پیام‌ها محاسبه می‌شود."
                    } else {
                        "اگر تعرفه را وارد کنی، هزینه تقریبی هر پیام قبل و بعد از ارسال نمایش داده می‌شود."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(4.dp))
                Button(onClick = {
                    tariffInput = if (tariff > 0) tariff.toString() else ""
                    showTariffDialog = true
                }) { Text("تنظیم تعرفه") }
            }

            SettingCard(title = "گزارش تحویل") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "درخواست گزارش تحویل از شبکه (اگر اپراتور پشتیبانی کند، دو تیک نمایش داده می‌شود)",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = deliveryReports,
                        onCheckedChange = { vm.setDeliveryReports(it) },
                    )
                }
            }

                }
                2 -> {
            SettingCard(title = "گروه‌بندی فهرست گفتگوها") {
                Text(
                    if (groupingMode == "tree") {
                        "درختی: سال و ماه جمع می‌شوند و داخل هر ماه، پیام‌ها بر اساس روز گروه‌بندی می‌شوند."
                    } else {
                        "خطی: همه گفتگوها پشت سر هم، با سرصفحه امروز / دیروز / تاریخ."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = groupingMode == "tree",
                        onClick = { vm.setGroupingMode("tree") },
                        label = { Text("درختی") },
                    )
                    Spacer(Modifier.width(8.dp))
                    FilterChip(
                        selected = groupingMode == "flat",
                        onClick = { vm.setGroupingMode("flat") },
                        label = { Text("خطی") },
                    )
                }
            }

            SettingCard(title = "اعلان‌ها") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "نمایش اعلان برای پیام‌های دریافتی",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = notifications,
                        onCheckedChange = { vm.setNotifications(it) },
                    )
                }

                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                NoticeTimeoutSection(vm)
            }

            SettingCard(title = "پاپ‌آپ تمام‌صفحه") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "پیام مخاطبان انتخاب‌شده روی همه برنامه‌ها تمام‌صفحه نشان داده شود",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = popupEnabled,
                        onCheckedChange = { vm.setPopupEnabled(it) },
                    )
                }

                Spacer(Modifier.height(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (overlayOk) "مجوز نمایش روی برنامه‌های دیگر: داده شده"
                        else "مجوز نمایش روی برنامه‌های دیگر: داده نشده",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (overlayOk) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:" + context.packageName),
                                ),
                            )
                        }
                        overlayOk = vm.canDrawOverlays()
                    }) {
                        Text(if (overlayOk) "تغییر" else "دادن مجوز")
                    }
                }

                Text(
                    "برای هر مخاطب جداگانه: داخل گفتگو منوی ⋮ ← «پاپ‌آپ تمام‌صفحه»",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    "بستن خودکار پاپ‌آپ",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SettingsRepository.POPUP_CLOSE_OPTIONS.forEach { seconds ->
                        FilterChip(
                            selected = popupClose == seconds,
                            onClick = { vm.setPopupClose(seconds) },
                            label = { Text(popupCloseLabel(seconds)) },
                        )
                    }
                }

                if (!overlayOk) {
                    Text(
                        "بدون این مجوز، به‌جای پاپ‌آپ اعلان با دکمه «پاسخ» نمایش داده می‌شود.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(6.dp))

                TextButton(onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                        )
                    }
                }) {
                    Text("مستثنی‌کردن از بهینه‌سازی باتری")
                }
            }

            SettingCard(title = "ظاهر برنامه") {
                listOf(
                    "system" to "مطابق سیستم",
                    "light" to "روشن",
                    "dark" to "تاریک",
                ).forEach { (mode, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = themeMode == mode,
                            onClick = { vm.setTheme(mode) },
                        )
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

                }
                else -> {
            SettingCard(title = "تأیید دو مرحله‌ای") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "برای حذف پیام، حذف گفتگو، مسدودسازی و ارسال مجدد دو بار تأیید گرفته شود",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = confirmTwice,
                        onCheckedChange = { vm.setConfirmTwice(it) },
                    )
                }
            }

            TabsSettingsCard(vm)

            SpamFilterCard(vm)

            TrashCard(vm)
            NumberLookupCard(vm)
            BlockedNumbersCard(vm)

            SettingCard(title = "درباره") {
                Text(
                    "پیام‌رسان ایمانا — نسخه " +
                        PhoneNumbers.toPersianDigits(ir.imana.messenger.BuildConfig.VERSION_NAME) +
                        " (" + PhoneNumbers.toPersianDigits(ir.imana.messenger.BuildConfig.VERSION_CODE.toString()) + ")",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "پیام‌ها فقط روی همین گوشی ذخیره می‌شوند و هیچ داده‌ای به سرور بیرونی فرستاده نمی‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

                }
            }
            Spacer(Modifier.width(16.dp))
            }
        }
    }

    if (showRebuild) {
        AlertDialog(
            onDismissRequest = { showRebuild = false },
            title = { Text("بازسازی دفترچه پیام‌ها") },
            text = {
                Text(
                    "پیام‌های ذخیره‌شده در ایمانا پاک و دوباره از دفترچه گوشی خوانده می‌شوند. " +
                        "هیچ پیامی از گوشی حذف نمی‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showRebuild = false
                    vm.syncNow(true)
                }) { Text("بازسازی کن") }
            },
            dismissButton = {
                TextButton(onClick = { showRebuild = false }) { Text("انصراف") }
            },
        )
    }

    if (showTariffDialog) {
        AlertDialog(
            onDismissRequest = { showTariffDialog = false },
            title = { Text("تعرفه هر قطعه پیامک") },
            text = {
                Column {
                    Text(
                        "مبلغ هر قطعه پیامک را به تومان وارد کن (۰ = غیرفعال).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = tariffInput,
                        onValueChange = { input -> tariffInput = input.filter { it.isDigit() }.take(6) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.setTariff(tariffInput.toIntOrNull() ?: 0)
                    showTariffDialog = false
                }) { Text("ذخیره") }
            },
            dismissButton = {
                TextButton(onClick = { showTariffDialog = false }) { Text("انصراف") }
            },
        )
    }

    if (showDelayDialog) {
        AlertDialog(
            onDismissRequest = { showDelayDialog = false },
            title = { Text("زمان لغو ارسال") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    SettingsRepository.UNDO_OPTIONS.forEach { option ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = undoDelay == option,
                                onClick = {
                                    vm.setUndoDelay(option)
                                    showDelayDialog = false
                                },
                            )
                            Text(delayLabel(option), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Divider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = undoDelay !in SettingsRepository.UNDO_OPTIONS,
                            onClick = { showCustom = true },
                        )
                        Text(
                            "مقدار سفارشی" + if (undoDelay !in SettingsRepository.UNDO_OPTIONS)
                                " (${delayLabel(undoDelay)})" else "",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (showCustom) {
                        OutlinedTextField(
                            value = customDelay,
                            onValueChange = { customDelay = it.filter { ch -> ch.isDigit() } },
                            label = { Text("ثانیه (۰ تا ۶۰۰)") },
                            singleLine = true,
                        )
                        Button(onClick = {
                            val value = customDelay.toIntOrNull() ?: 30
                            vm.setUndoDelay(value)
                            showCustom = false
                            showDelayDialog = false
                        }) { Text("ذخیره") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDelayDialog = false }) { Text("بستن") }
            },
        )
    }
}

@Composable
internal fun SettingCard(title: String, content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(6.dp))
            content()
        }
    }
}

data class SettingsStats(
    val total: Int,
    val incoming: Int,
    val outgoing: Int,
    val unread: Int,
    val years: List<Pair<Int, Int>>,
    val dbBytes: Long,
)

@Composable
private fun StatRow(label: String, value: String, bold: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun formatCount(value: Int): String {
    val raw = value.toString()
    val grouped = StringBuilder()
    raw.forEachIndexed { index, ch ->
        if (index > 0 && (raw.length - index) % 3 == 0) grouped.append('\u066C')
        grouped.append(ch)
    }
    return PhoneNumbers.toPersianDigits(grouped.toString())
}

private fun formatBytes(bytes: Long): String {
    val kb = bytes / 1024.0
    return if (kb < 1024) {
        String.format(Locale.US, "%.0f کیلوبایت", kb)
    } else {
        String.format(Locale.US, "%.1f مگابایت", kb / 1024.0)
    }
}

private fun timeText(millis: Long): String {
    val text = try {
        java.text.SimpleDateFormat("HH:mm", Locale.US).format(java.util.Date(millis))
    } catch (_: Throwable) {
        ""
    }
    return PhoneNumbers.toPersianDigits(text)
}
