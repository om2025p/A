package ir.imana.messenger.ui.screens

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.TimePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ir.imana.messenger.data.model.Message
import ir.imana.messenger.data.model.OutboxState
import ir.imana.messenger.data.db.ThreadFlag
import ir.imana.messenger.data.db.withPopup
import ir.imana.messenger.di.ServiceLocator
import ir.imana.messenger.ui.ActiveChat
import ir.imana.messenger.outbox.ChatSession
import ir.imana.messenger.outbox.DraftRestore
import ir.imana.messenger.outbox.EnqueueResult
import ir.imana.messenger.sms.GsmUtils
import ir.imana.messenger.util.PhoneNumbers
import ir.imana.messenger.util.SimInfo
import ir.imana.messenger.util.Notifications
import ir.imana.messenger.util.SimUtils
import ir.imana.messenger.util.TimeFormat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PendingUi(
    val batchId: String,
    val remainingSeconds: Long,
    val count: Int,
)

class ChatViewModel(
    app: Application,
    val threadId: Long,
    val address: String,
    val extraRecipients: List<String> = emptyList(),
) : AndroidViewModel(app) {

    private val locator = ServiceLocator.get(app)

    /**
     * محیط ایزوله: نشست این گفتگو فقط همین گیرنده‌ها را می‌شناسد.
     * اگر آدرس معتبر نباشد، نشست ساخته نمی‌شود و ارسال کاملاً بسته است.
     */
    val session: ChatSession? =
        if (threadId > 0L) ChatSession.single(threadId, address)
        else ChatSession.group(0L, listOf(address) + extraRecipients)

    val allRecipients: List<String> = session?.recipients ?: emptyList()

    val isLocked: Boolean = session?.isSingle == true
    val isBlocked: Boolean = session == null

    private val allowMultiple = threadId <= 0L
    private val multiConfirmed = MutableStateFlow(false)
    val pendingConfirm = MutableStateFlow<String?>(null)
    val error = MutableStateFlow<String?>(null)

    /** اگر شناسه گفتگو در دست نبود (مثلاً از اعلان باز شده)، از روی شماره پیدا می‌شود. */
    val effectiveThreadId: Long =
        if (threadId > 0L) threadId else (PhoneNumbers.threadIdFor(app, address) ?: 0L)

    val loaded = MutableStateFlow(false)

    val popupGlobal: StateFlow<Boolean> = locator.settings.popupEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val popupForContact: StateFlow<Boolean> = locator.db.threadFlagDao()
        .flowForThread(effectiveThreadId)
        .map { it?.popup == true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setPopupForContact(enabled: Boolean) {
        if (effectiveThreadId <= 0L) return
        viewModelScope.launch {
            val dao = locator.db.threadFlagDao()
            val current = dao.forThread(effectiveThreadId)
            dao.upsert(current.withPopup(effectiveThreadId, enabled))
        }
    }

    val confirmTwice: StateFlow<Boolean> = locator.settings.confirmTwiceEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val tariff: StateFlow<Int> = locator.settings.smsTariff
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val messages: StateFlow<List<Message>> =
        locator.smsRepo.messagesFlow(effectiveThreadId, address)
            .onEach { loaded.value = true }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _displayName = MutableStateFlow<String?>(null)
    val displayName: StateFlow<String?> = _displayName

    val subId = MutableStateFlow(SimUtils.defaultSmsSubscriptionId(app))

    private val ticker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(300)
        }
    }

    val pending: StateFlow<PendingUi?> = combine(
        locator.db.outboxDao().activeFlow(),
        ticker,
    ) { list, now ->
        val mine = list.filter { msg ->
            !msg.scheduled && allRecipients.any { PhoneNumbers.sameNumber(msg.recipients, it) }
        }
        if (mine.isEmpty()) {
            null
        } else {
            val nearest = mine.minByOrNull { it.sendAt }
            if (nearest == null) {
                null
            } else {
                PendingUi(
                    batchId = nearest.batchId,
                    remainingSeconds = ((nearest.sendAt - now) / 1000L).coerceAtLeast(0L),
                    count = mine.size,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _text = MutableStateFlow("")
    val text: StateFlow<String> = _text
    private var draftJob: Job? = null

    init {
        Notifications.cancelForThread(app, threadId, address)
        // پیش‌نویس زنده تماشا می‌شود: وقتی ارسالی لغو شود، متن بدون بازکردن
        // دوبارهٔ صفحه به کادر برمی‌گردد.
        viewModelScope.launch {
            locator.settings.draft(address).collect { saved ->
                if (saved.isNotEmpty() && _text.value.isEmpty()) _text.value = saved
            }
        }
        if (isBlocked) error.value = "این گفتگو قابل ارسال نیست؛ گیرنده معتبر نیست"
        viewModelScope.launch { _displayName.value = locator.contacts.nameFor(address) }
        if (effectiveThreadId > 0L) {
            viewModelScope.launch { locator.smsRepo.markThreadRead(effectiveThreadId) }
        }
    }

    fun onTextChange(value: String) {
        _text.value = value
        draftJob?.cancel()
        draftJob = viewModelScope.launch {
            delay(350)
            locator.settings.saveDraft(address, value)
        }
    }

    private var pendingScheduleAt: Long? = null

    fun send(text: String) {
        if (isBlocked) {
            error.value = "این گفتگو قابل ارسال نیست؛ گیرنده معتبر نیست"
            return
        }
        val body = text.trim()
        if (body.isEmpty()) return
        if (allRecipients.size > 1 && !multiConfirmed.value) {
            pendingScheduleAt = null
            pendingConfirm.value = body
            return
        }
        dispatch(body)
    }

    fun schedule(text: String, atMillis: Long) {
        if (isBlocked) {
            error.value = "این گفتگو قابل ارسال نیست؛ گیرنده معتبر نیست"
            return
        }
        val body = text.trim()
        if (body.isEmpty()) return
        if (allRecipients.size > 1 && !multiConfirmed.value) {
            pendingScheduleAt = atMillis
            pendingConfirm.value = body
            return
        }
        dispatch(body, atMillis)
    }

    fun cancelScheduled(message: Message) {
        viewModelScope.launch {
            val body = message.outboxId?.let { locator.outbox.cancelScheduled(it) }
            restoreToComposer(body)
        }
    }

    /** لغوشده به کادر برمی‌گردد؛ اگر کاربر در این فاصله چیزی نوشته باشد، زیر آن. */
    private fun restoreToComposer(body: String?) {
        if (body.isNullOrBlank()) return
        val next = DraftRestore.merge(_text.value, body)
        _text.value = next
        draftJob?.cancel()
        viewModelScope.launch { locator.settings.saveDraft(address, next) }
    }

    fun confirmMultiSend() {
        val body = pendingConfirm.value ?: return
        val at = pendingScheduleAt
        pendingScheduleAt = null
        pendingConfirm.value = null
        multiConfirmed.value = true
        dispatch(body, at)
    }

    fun dismissMultiSend() {
        pendingConfirm.value = null
    }

    fun clearError() {
        error.value = null
    }

    fun reload() {
        viewModelScope.launch { locator.smsRepo.refresh() }
    }

    private fun dispatch(body: String, atMillis: Long? = null) {
        viewModelScope.launch {
            val result = locator.outbox.enqueue(
                recipients = allRecipients,
                body = body,
                subscriptionId = subId.value,
                allowMultiple = allowMultiple && multiConfirmed.value,
                session = session,
                sendAt = atMillis,
            )
            when (result) {
                is EnqueueResult.Rejected -> error.value = result.reason
                is EnqueueResult.Success -> {
                    draftJob?.cancel()
                    _text.value = ""
                    locator.settings.clearDraft(address)
                }
            }
        }
    }

    fun cancel(batchId: String) {
        viewModelScope.launch { restoreToComposer(locator.outbox.cancelBatch(batchId)) }
    }

    fun retry(message: Message) {
        viewModelScope.launch {
            message.outboxId?.let { locator.db.outboxDao().delete(it) }
            if (message.id > 0) locator.smsRepo.deleteMessage(message.id)
        }
        send(message.body)
    }

    fun delete(message: Message) {
        viewModelScope.launch {
            if (message.id > 0) locator.smsRepo.deleteMessage(message.id)
            message.outboxId?.let { locator.db.outboxDao().delete(it) }
        }
    }

    fun selectSub(id: Int) {
        subId.value = id
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    threadId: Long,
    address: String,
    extraRecipients: List<String> = emptyList(),
    initialBody: String? = null,
    targetMessageId: Long = 0L,
    onBack: () -> Unit,
) {
    val app = LocalContext.current.applicationContext as Application
    val vm: ChatViewModel = viewModel(
        key = "chat-$threadId-$address-${extraRecipients.size}",
        factory = viewModelFactory {
            initializer { ChatViewModel(app, threadId, address, extraRecipients) }
        },
    )

    val messages by vm.messages.collectAsState()
    val tariff by vm.tariff.collectAsState()
    val confirmTwice by vm.confirmTwice.collectAsState()
    var pendingAction by remember { mutableStateOf<ConfirmAction?>(null) }
    val pending by vm.pending.collectAsState()
    val name by vm.displayName.collectAsState()
    val selectedSub by vm.subId.collectAsState()
    val loaded by vm.loaded.collectAsState()
    val pendingConfirm by vm.pendingConfirm.collectAsState()
    val sendError by vm.error.collectAsState()

    val text by vm.text.collectAsState()
    var sims by remember { mutableStateOf<List<SimInfo>>(emptyList()) }
    var simDialog by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<Long?>(null) }
    val context = LocalContext.current

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(threadId, address) {
        ActiveChat.enter(threadId, address)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> ActiveChat.setVisible(true)
                Lifecycle.Event.ON_STOP -> ActiveChat.setVisible(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            ActiveChat.leave(threadId, address)
        }
    }

    LaunchedEffect(Unit) {
        sims = SimUtils.availableSims(context)
        if (!initialBody.isNullOrBlank() && vm.text.value.isEmpty()) {
            vm.onTextChange(initialBody)
        }
    }

    val chatItems = remember(messages) { buildChatItems(messages) { TimeFormat.dayLabel(it) } }
    val listState = rememberLazyListState()
    val newestId = (chatItems.firstOrNull() as? ChatItem.Msg)?.message?.id
    var highlightId by remember { mutableStateOf(0L) }
    var searchOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val popupGlobal by vm.popupGlobal.collectAsState()
    val popupContact by vm.popupForContact.collectAsState()
    val jumpScope = rememberCoroutineScope()

    fun jumpTo(id: Long) {
        val index = chatItems.indexOfFirst { it is ChatItem.Msg && it.message.id == id }
        if (index < 0) return
        jumpScope.launch {
            listState.scrollToItem(index)
            highlightId = id
            delay(2_600)
            highlightId = 0L
        }
    }

    LaunchedEffect(newestId) {
        if (newestId != null && targetMessageId == 0L) listState.animateScrollToItem(0)
    }

    LaunchedEffect(targetMessageId, chatItems.size) {
        if (targetMessageId != 0L && chatItems.isNotEmpty()) jumpTo(targetMessageId)
    }

    val segments = remember(text) { GsmUtils.analyze(text) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            name ?: PhoneNumbers.toEnglishDigits(address),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        if (vm.isLocked) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(11.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    "محیط ایزوله",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else if (vm.allRecipients.size > 1) {
                            Text(
                                "ارسال به " + PhoneNumbers.toPersianDigits(vm.allRecipients.size.toString()) + " نفر",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        } else if (name != null) {
                            Text(
                                address,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "بازگشت")
                    }
                },
                actions = {
                    IconButton(onClick = { searchOpen = true }) {
                        Icon(Icons.Filled.Search, contentDescription = "جستجو در این گفتگو")
                    }
                    if (sims.size > 1) {
                        IconButton(onClick = { simDialog = true }) {
                            Icon(Icons.Filled.SimCard, contentDescription = "انتخاب سیم‌کارت")
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "بیشتر")
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("پاپ‌آپ تمام‌صفحه")
                                        Text(
                                            if (!popupGlobal) "ابتدا در تنظیمات روشن کن"
                                            else if (popupContact) "برای این مخاطب: روشن"
                                            else "برای این مخاطب: خاموش",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                                trailingIcon = {
                                    Switch(
                                        checked = popupContact,
                                        onCheckedChange = null,
                                    )
                                },
                                enabled = popupGlobal,
                                onClick = {
                                    vm.setPopupForContact(!popupContact)
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            Column(Modifier.imePadding()) {
                sendError?.let { message ->
                    Surface(color = MaterialTheme.colorScheme.errorContainer) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                message,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { vm.clearError() }) { Text("بستن") }
                        }
                    }
                }
                pending?.let { p ->
                    PendingBar(pending = p, onCancel = { vm.cancel(p.batchId) })
                }
                Composer(
                    tariff = tariff,
                    text = text,
                    onTextChange = { vm.onTextChange(it) },
                    segments = segments,
                    enabled = !vm.isBlocked,
                    onSchedule = { showDatePicker = true },
                    onSend = {
                        if (segments.count > 5) {
                            pendingAction = ConfirmAction(
                                title = "ارسال پیام طولانی",
                                text = "این متن " + segments.count + " قطعه پیامک است" +
                                    (if (tariff > 0) " و حدود " + (tariff * segments.count) + " تومان هزینه دارد."
                                    else "؛ هزینه‌اش چند برابر یک پیامک است."),
                                confirmLabel = "ارسال",
                            ) { vm.send(text) }
                        } else {
                            vm.send(text)
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            androidx.compose.animation.AnimatedVisibility(
                visible = listState.firstVisibleItemIndex > 4,
            ) {
                SmallFloatingActionButton(
                    onClick = {
                        jumpScope.launch { listState.animateScrollToItem(0) }
                    },
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "آخرین پیام")
                }
            }
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 12.dp),
            reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(chatItems.size, key = { index ->
                when (val item = chatItems[index]) {
                    is ChatItem.Msg -> "m-" + item.message.id + "-" + (item.message.outboxId ?: 0L)
                    is ChatItem.Day -> "d-" + index
                }
            }) { index ->
                when (val item = chatItems[index]) {
                    is ChatItem.Day -> DaySeparator(item.label)
                    is ChatItem.Msg -> MessageBubble(
                        message = item.message,
                        highlight = item.message.id == highlightId,
                        onRetry = {
                            pendingAction = ConfirmAction(
                                title = "ارسال مجدد",
                                text = "این پیام دوباره برای «" + item.message.address +
                                    "» ارسال می‌شود؛ ممکن است هزینه دوباره پرداخت شود.",
                                confirmLabel = "ارسال مجدد",
                            ) { vm.retry(item.message) }
                        },
                        onDelete = {
                            pendingAction = ConfirmAction(
                                title = "حذف پیام",
                                text = "این پیام برای همیشه حذف می‌شود.",
                                confirmLabel = "حذف قطعی",
                            ) { vm.delete(item.message) }
                        },
                        onCancelSchedule = { vm.cancelScheduled(item.message) },
                    )
                }
            }
        }

        if (loaded && messages.isEmpty()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "پیامی در این گفتگو پیدا نشد",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        "اگر مطمئنی پیام داری، مجوز خواندن پیامک و اپ پیش‌فرض را بررسی کن",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { vm.reload() }) { Text("تلاش مجدد") }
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

    if (searchOpen) {
        ChatSearchDialog(
            messages = messages,
            onPick = { id ->
                searchOpen = false
                jumpTo(id)
            },
            onDismiss = { searchOpen = false },
        )
    }

    if (showDatePicker) {
        val dateState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selected = dateState.selectedDateMillis
                        if (selected != null) {
                            pickedDate = selected
                            showDatePicker = false
                            showTimePicker = true
                        }
                    },
                ) { Text("بعدی") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("انصراف") }
            },
        ) {
            DatePicker(state = dateState)
        }
    }

    if (showTimePicker) {
        val timeState = rememberTimePickerState(is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("ساعت ارسال") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showTimePicker = false
                        vm.schedule(text, combineDateTime(pickedDate, timeState.hour, timeState.minute))
                    },
                ) { Text("زمان‌بندی") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("انصراف") }
            },
        )
    }

    pendingConfirm?.let { body ->
        AlertDialog(
            onDismissRequest = { vm.dismissMultiSend() },
            title = { Text("تأیید ارسال به چند نفر") },
            text = {
                Column {
                    Text("این پیام به ${PhoneNumbers.toPersianDigits(vm.allRecipients.size.toString())} شماره ارسال می‌شود:")
                    Spacer(Modifier.size(6.dp))
                    vm.allRecipients.forEach { recipient ->
                        Text(
                            "• " + PhoneNumbers.toEnglishDigits(recipient),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Spacer(Modifier.size(8.dp))
                    Text(
                        body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmMultiSend() }) { Text("ارسال به همه") }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissMultiSend() }) { Text("انصراف") }
            },
        )
    }

    if (simDialog) {
        AlertDialog(
            onDismissRequest = { simDialog = false },
            title = { Text("ارسال با کدام سیم‌کارت؟") },
            text = {
                Column {
                    sims.forEach { sim ->
                        TextButton(onClick = {
                            vm.selectSub(sim.id)
                            simDialog = false
                        }) {
                            Text(
                                sim.label + if (sim.id == selectedSub) "  ✓" else "",
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { simDialog = false }) { Text("بستن") }
            },
        )
    }
}

private fun combineDateTime(dateMillis: Long?, hour: Int, minute: Int): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = dateMillis ?: System.currentTimeMillis()
    }
    val local = Calendar.getInstance().apply {
        clear()
        set(
            utc.get(Calendar.YEAR),
            utc.get(Calendar.MONTH),
            utc.get(Calendar.DAY_OF_MONTH),
            hour,
            minute,
            0,
        )
    }
    return local.timeInMillis
}

@Composable
private fun DaySeparator(label: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PendingBar(pending: PendingUi, onCancel: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "ارسال در ${PhoneNumbers.toPersianDigits(pending.remainingSeconds.toString())} ثانیه — اگر پشیمانی لغو کن",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCancel) { Text("لغو ارسال") }
            }
            LinearProgressIndicator(
                progress = { (pending.remainingSeconds / 30f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Composer(
    tariff: Int = 0,
    text: String,
    onTextChange: (String) -> Unit,
    segments: GsmUtils.Segments,
    enabled: Boolean,
    onSchedule: () -> Unit,
    onSend: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            if (text.isNotEmpty()) {
                Text(
                    buildString {
                        append(PhoneNumbers.toPersianDigits(segments.count.toString()))
                        append(" قطعه")
                        append(" · ")
                        append(segments.encodingLabel)
                        append(" · ")
                        append(PhoneNumbers.toPersianDigits(segments.remainingInLastSegment.toString()))
                        append(" کاراکتر باقی")
                        if (tariff > 0) {
                            append(" · ≈ ")
                            append(PhoneNumbers.toPersianDigits((tariff * segments.count).toString()))
                            append(" تومان")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (segments.isMultipart) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (segments.isMultipart) {
                    Text(
                        "این متن در ${PhoneNumbers.toPersianDigits(segments.count.toString())} پیامک ارسال می‌شود؛ هزینه‌اش چند برابر یک پیامک است.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    modifier = Modifier.weight(1f),
                    enabled = enabled,
                    placeholder = { Text(if (enabled) "پیام…" else "ارسال در این گفتگو بسته است") },
                    maxLines = 5,
                    shape = RoundedCornerShape(20.dp),
                )
                IconButton(
                    onClick = onSchedule,
                    enabled = enabled && text.isNotBlank(),
                ) {
                    Icon(Icons.Filled.Schedule, contentDescription = "زمان‌بندی ارسال")
                }
                Spacer(Modifier.width(2.dp))
                IconButton(
                    onClick = onSend,
                    enabled = enabled && text.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            if (text.isNotBlank()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(50),
                        ),
                ) {
                    Icon(
                        Icons.Filled.Send,
                        contentDescription = "ارسال",
                        tint = if (text.isNotBlank()) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private const val HOLD_MENU_MS = 1_500L

private fun shareText(context: android.content.Context, body: String) {
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, body)
    }
    try {
        context.startActivity(android.content.Intent.createChooser(intent, "اشتراک‌گذاری پیام"))
    } catch (_: Throwable) {
    }
}

@Composable
private fun MessageBubble(
    message: Message,
    highlight: Boolean,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onCancelSchedule: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    val blink = remember { Animatable(0f) }
    LaunchedEffect(highlight) {
        if (highlight) {
            repeat(3) {
                blink.animateTo(1f, tween(220))
                blink.animateTo(0f, tween(220))
            }
        } else {
            blink.snapTo(0f)
        }
    }
    val baseColor = if (!message.isIncoming) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceVariant
    val bubbleColor = lerp(baseColor, Color(0xFFFFF176), blink.value)
    val haptics = LocalHapticFeedback.current
    val holdScope = rememberCoroutineScope()
    val context = LocalContext.current
    val outgoing = !message.isIncoming
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start,
    ) {
        Box {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = if (outgoing) 18.dp else 4.dp,
                    bottomEnd = if (outgoing) 4.dp else 18.dp,
                ),
                color = bubbleColor,
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .padding(
                        start = if (outgoing) 40.dp else 0.dp,
                        end = if (outgoing) 0.dp else 40.dp,
                    )
                    .pointerInput(message.id) {
                        detectTapGestures(onTap = { menu = true })
                    }
                    .pointerInput(message.id, message.outboxId) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            val hold = holdScope.launch {
                                delay(HOLD_MENU_MS)
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                menu = true
                            }
                            waitForUpOrCancellation()
                            hold.cancel()
                        }
                    },
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(
                        message.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.size(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            TimeFormat.clock(message.date),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (outgoing) {
                            Spacer(Modifier.width(4.dp))
                            StatusIcon(message)
                        }
                        if (outgoing && message.partsTotal > 1) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                PhoneNumbers.toPersianDigits(message.partsSent.toString()) +
                                    "/" + PhoneNumbers.toPersianDigits(message.partsTotal.toString()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (outgoing && message.scheduled && message.scheduledAt != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(11.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                "زمان‌بندی: " + TimeFormat.fullDateTime(message.scheduledAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    if (outgoing && message.errorText != null) {
                        Text(
                            message.errorText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("جزئیات") },
                    leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                    onClick = {
                        menu = false
                        details = true
                    },
                )
                DropdownMenuItem(
                    text = { Text("اشتراک‌گذاری") },
                    leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                    onClick = {
                        menu = false
                        shareText(context, message.body)
                    },
                )
                HorizontalDivider()
                if (message.scheduled && message.outboxState == OutboxState.QUEUED) {
                    DropdownMenuItem(
                        text = { Text("لغو زمان‌بندی") },
                        leadingIcon = { Icon(Icons.Filled.Schedule, contentDescription = null) },
                        onClick = {
                            menu = false
                            onCancelSchedule()
                        },
                    )
                }
                if (message.failed) {
                    DropdownMenuItem(
                        text = { Text("تلاش مجدد") },
                        leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                        onClick = {
                            menu = false
                            onRetry()
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("حذف پیام") },
                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                    onClick = {
                        menu = false
                        onDelete()
                    },
                )
            }
        }
    }

    if (details) {
        MessageDetailsDialog(
            message = message,
            onDismiss = { details = false },
            onResend = onRetry,
        )
    }
}

@Composable
private fun StatusIcon(message: Message) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    when {
        message.failed -> Icon(
            Icons.Filled.ErrorOutline,
            contentDescription = "ناموفق",
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.error,
        )

        message.outboxState == OutboxState.QUEUED ||
            message.outboxState == OutboxState.SENDING -> Icon(
            Icons.Filled.Schedule,
            contentDescription = "در صف ارسال",
            modifier = Modifier.size(14.dp),
            tint = tint,
        )

        message.outboxState == OutboxState.DELIVERED -> Icon(
            Icons.Filled.DoneAll,
            contentDescription = "تحویل شد",
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary,
        )

        else -> Icon(
            Icons.Filled.Check,
            contentDescription = "ارسال شد",
            modifier = Modifier.size(14.dp),
            tint = tint,
        )
    }
}
