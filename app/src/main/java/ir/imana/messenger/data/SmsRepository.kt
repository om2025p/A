package ir.imana.messenger.data

import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import ir.imana.messenger.data.db.BlockedDao
import ir.imana.messenger.data.db.MessageDao
import ir.imana.messenger.data.db.OutboxDao
import ir.imana.messenger.data.db.OutboxMessage
import ir.imana.messenger.data.db.StoredMessage
import ir.imana.messenger.data.db.ThreadFlagDao
import ir.imana.messenger.data.db.ThreadSummary
import ir.imana.messenger.data.db.TrashDao
import ir.imana.messenger.data.db.TrashEntry
import ir.imana.messenger.data.model.Conversation
import ir.imana.messenger.data.model.Message
import ir.imana.messenger.data.model.MessageHit
import ir.imana.messenger.data.model.OutboxState
import ir.imana.messenger.util.PhoneNumbers
import ir.imana.messenger.util.SearchWords
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SmsRepository(
    private val context: Context,
    private val contacts: ContactsRepository,
    private val outboxDao: OutboxDao,
    private val threadFlagDao: ThreadFlagDao,
    private val blockedDao: BlockedDao,
    private val messageDao: MessageDao,
    private val trashDao: TrashDao,
    private val sync: SmsSync,
    private val scope: CoroutineScope,
) {

    private val resolver = context.contentResolver
    private val tick = MutableStateFlow(0L)
    private val io = Dispatchers.IO
    private val handler = Handler(Looper.getMainLooper())
    private val refreshRunnable = Runnable { refresh() }

    init {
        try {
            resolver.registerContentObserver(
                Telephony.Sms.CONTENT_URI,
                true,
                object : ContentObserver(handler) {
                    override fun onChange(selfChange: Boolean) {
                        // چند تغییر پشت سر هم (مثلاً ثبت و به‌روزرسانی یک پیام) فقط یک بازخوانی می‌سازد
                        handler.removeCallbacks(refreshRunnable)
                        handler.postDelayed(refreshRunnable, 250)
                    }
                },
            )
        } catch (_: Throwable) {
        }
    }

    val syncing = MutableStateFlow(false)
    val lastSyncAt = MutableStateFlow(0L)
    val lastError = MutableStateFlow<String?>(null)
    val storedCount = MutableStateFlow(0)
    val providerTotal = MutableStateFlow(-1)
    val skippedRows = MutableStateFlow(0)
    val rowError = MutableStateFlow<String?>(null)
    private var syncRunning = false

    fun refresh() {
        tick.value = System.currentTimeMillis()
        scope.launch { runSync() }
    }

    data class Diagnostics(
        val providerCount: Int,
        val dbCount: Int,
        val summaryCount: Int,
        val listedCount: Int,
        val error: String?,
        val threadCount: Int = -1,
        val bogusDateCount: Int = -1,
        val oldestDate: Long = 0,
        val skippedRows: Int = 0,
        val rowError: String? = null,
    )

    suspend fun diagnostics(listedCount: Int): Diagnostics = withContext(io) {
        val provider = try {
            resolver.query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms._ID), null, null, null)
                ?.use { it.count } ?: -1
        } catch (e: Throwable) {
            -1
        }
        val dbCount = try {
            messageDao.count()
        } catch (e: Throwable) {
            -1
        }
        val summaries = try {
            messageDao.summariesOnce().size
        } catch (e: Throwable) {
            -1
        }
        val threads = try {
            messageDao.threadCount()
        } catch (_: Throwable) {
            -1
        }
        val bogus = try {
            messageDao.bogusDateCount()
        } catch (_: Throwable) {
            -1
        }
        val oldest = try {
            messageDao.oldestDate()
        } catch (_: Throwable) {
            0L
        }
        Diagnostics(
            provider, dbCount, summaries, listedCount, lastError.value,
            threads, bogus, oldest, skippedRows.value, rowError.value,
        )
    }

    suspend fun refreshCounters() {
        storedCount.value = try {
            messageDao.count()
        } catch (_: Throwable) {
            0
        }
    }

    suspend fun runSync(forceFull: Boolean = false) {
        if (syncRunning) return
        syncRunning = true
        syncing.value = true
        try {
            var pass = 0
            while (pass < 8) {
                val result = sync.sync(forceFull && pass == 0)
                pass++
                lastError.value = result.error
                skippedRows.value += result.skipped
                if (result.rowError != null) rowError.value = result.rowError
                if (result.providerTotal >= 0) providerTotal.value = result.providerTotal
                refreshCounters()
                val stored = storedCount.value
                if (result.imported == 0) break
                // اگر هنوز چیزی از دفترچه گوشی نرسیده، دوباره ادامه می‌دهیم
                if (providerTotal.value in 0..stored) break
            }
        } catch (e: Throwable) {
            lastError.value = e.message
        } finally {
            lastSyncAt.value = System.currentTimeMillis()
            syncRunning = false
            syncing.value = false
        }
    }

    private fun triggers(initialDelayMs: Long): Flow<Unit> = merge(
        flow { emit(Unit) },
        flow {
            delay(initialDelayMs)
            emit(Unit)
        },
        tick.map { },
    )

    fun conversationsFlow(): Flow<List<Conversation>> = merge(
        triggers(1_200L),
        messageDao.summariesFlow().map { }.catch { },
        // سنجاق/آرشیو/سکوت/پاپ‌آپ باید بدون انتظار برای پیام تازه دیده شوند.
        threadFlagDao.all().map { }.catch { },
        blockedDao.all().map { }.catch { },
    )
        .map { buildConversations() }
        .distinctUntilChanged()
        .catch { emit(emptyList()) }

    private suspend fun buildConversations(): List<Conversation> = withContext(io) {
        val flags = try {
            threadFlagDao.allOnce()
        } catch (_: Throwable) {
            emptyList()
        }
        val blocked = try {
            blockedDao.allOnce()
        } catch (_: Throwable) {
            emptyList()
        }
        val visible = try {
            outboxDao.visibleOnce()
        } catch (_: Throwable) {
            emptyList()
        }
        val summaries = try {
            messageDao.summariesOnce()
        } catch (_: Throwable) {
            emptyList()
        }
        val rows = if (summaries.isEmpty()) providerSummaries() else summaries
        val names = contacts.snapshot()
        val flagMap = flags.associateBy { it.threadId }
        val blockedSet = blocked.map { it.number }.toSet()

        val result = rows.map { row ->
            val canonical = PhoneNumbers.canonical(row.address)
            val flag = flagMap[row.threadId]
            Conversation(
                threadId = row.threadId,
                address = row.address,
                displayName = names[canonical] ?: names[row.address],
                snippet = row.snippet,
                date = row.date,
                unreadCount = row.unreadCount,
                pinned = flag?.pinned ?: false,
                archived = flag?.archived ?: false,
                blocked = blockedSet.contains(canonical),
                muted = flag?.muted ?: false,
                messageCount = row.messageCount,
            )
        }.distinctBy { it.threadId }.toMutableList()

        val activeStates = setOf(OutboxState.QUEUED, OutboxState.SENDING)
        visible.forEach { msg ->
            val active = msg.state in activeStates
            val canonical = PhoneNumbers.canonical(msg.recipients)
            val index = result.indexOfFirst {
                PhoneNumbers.sameNumber(it.address, msg.recipients)
            }
            if (index >= 0) {
                val existing = result[index]
                result[index] = existing.copy(
                    pendingCount = existing.pendingCount + if (active) 1 else 0,
                    pendingBody = msg.body,
                    date = maxOf(existing.date, msg.createdAt),
                    snippet = msg.body,
                )
            } else {
                result.add(
                    Conversation(
                        threadId = msg.threadId ?: 0L,
                        address = msg.recipients,
                        displayName = names[canonical],
                        snippet = msg.body,
                        date = msg.createdAt,
                        unreadCount = 0,
                        pinned = false,
                        archived = false,
                        blocked = blockedSet.contains(canonical),
                        pendingCount = if (active) 1 else 0,
                        pendingBody = msg.body,
                        messageCount = 1,
                    )
                )
            }
        }

        result.sortWith(
            compareByDescending<Conversation> { it.pinned }.thenByDescending { it.date }
        )
        result.toList()
    }

    /** خواندن فهرست گفتگوها از دفترچه گوشی، فقط برای زمانی که دفترچه محلی خالی است. */
    private fun providerSummaries(): List<ThreadSummary> {
        val map = LinkedHashMap<Long, ThreadSummary>()
        try {
            resolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(
                    Telephony.Sms.THREAD_ID,
                    Telephony.Sms.ADDRESS,
                    Telephony.Sms.DATE,
                    Telephony.Sms.READ,
                ),
                null,
                null,
                Telephony.Sms.DATE + " DESC",
            )?.use { c ->
                var scanned = 0
                while (c.moveToNext() && scanned < 200_000) {
                    scanned++
                    val threadId = c.getLong(0)
                    if (threadId <= 0) continue
                    val old = map[threadId]
                    map[threadId] = if (old == null) {
                        ThreadSummary(
                            threadId = threadId,
                            address = c.getString(1) ?: "",
                            snippet = "",
                            date = c.getLong(2),
                            messageCount = 1,
                            unreadCount = if (c.getInt(3) == 1) 0 else 1,
                        )
                    } else {
                        old.copy(
                            messageCount = old.messageCount + 1,
                            unreadCount = old.unreadCount + if (c.getInt(3) == 1) 0 else 1,
                        )
                    }
                }
            }
        } catch (_: Throwable) {
        }
        try {
            resolver.query(
                Telephony.Sms.Conversations.CONTENT_URI,
                arrayOf("thread_id", "snippet"),
                null,
                null,
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val tid = c.getLong(0)
                    val snippet = c.getString(1)
                    val old = map[tid] ?: continue
                    if (!snippet.isNullOrBlank()) map[tid] = old.copy(snippet = snippet)
                }
            }
        } catch (_: Throwable) {
        }
        return map.values.sortedByDescending { it.date }
    }

    fun messagesFlow(threadId: Long, address: String): Flow<List<Message>> = merge(
        triggers(400L),
        messageDao.summariesFlow().map { }.catch { },
    )
        .map { buildMessages(threadId, address) }
        .distinctUntilChanged()
        .catch { emit(emptyList<Message>()) }

    private suspend fun buildMessages(threadId: Long, address: String): List<Message> =
        withContext(io) {
            val stored = try {
                if (threadId > 0L) {
                    messageDao.byThreadOnce(threadId)
                } else {
                    messageDao.byAddressOnce(PhoneNumbers.canonical(address))
                }
            } catch (_: Throwable) {
                emptyList()
            }
            val visible = try {
                outboxDao.visibleOnce()
            } catch (_: Throwable) {
                emptyList()
            }
            val base = if (stored.isEmpty()) {
                providerMessages(threadId, address)
            } else {
                stored.map { it.toMessage() }
            }
            mergeMessages(threadId, address, base, visible)
        }

    private fun providerMessages(threadId: Long, address: String): List<Message> {
        val list = ArrayList<Message>()
        val selection: String
        val args: Array<String>
        if (threadId > 0L) {
            selection = Telephony.Sms.THREAD_ID + " = ?"
            args = arrayOf(threadId.toString())
        } else {
            selection = Telephony.Sms.ADDRESS + " = ?"
            args = arrayOf(address)
        }
        try {
            resolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(
                    Telephony.Sms._ID,
                    Telephony.Sms.THREAD_ID,
                    Telephony.Sms.ADDRESS,
                    Telephony.Sms.BODY,
                    Telephony.Sms.DATE,
                    Telephony.Sms.READ,
                    Telephony.Sms.TYPE,
                ),
                selection,
                args,
                Telephony.Sms.DATE + " ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val type = c.getInt(6)
                    list.add(
                        Message(
                            id = c.getLong(0),
                            threadId = c.getLong(1),
                            address = c.getString(2) ?: address,
                            body = c.getString(3) ?: "",
                            date = c.getLong(4),
                            isIncoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX,
                            read = c.getInt(5) == 1,
                            failed = type == Telephony.Sms.MESSAGE_TYPE_FAILED,
                        )
                    )
                }
            }
        } catch (_: Throwable) {
        }
        return list
    }

    private fun StoredMessage.toMessage(): Message = Message(
        id = id,
        threadId = threadId,
        address = address,
        body = body,
        date = date,
        isIncoming = isIncoming,
        read = read,
        failed = failed,
        subscriptionId = subscriptionId,
    )

    private suspend fun mergeMessages(
        threadId: Long,
        address: String,
        base: List<Message>,
        visible: List<OutboxMessage>,
    ): List<Message> {
        val outboxByProvider = try {
            outboxDao.allWithProvider().associateBy { it.providerId }
        } catch (_: Throwable) {
            emptyMap()
        }
        val partsByMessage = try {
            outboxDao.allParts().groupBy { it.messageId }
        } catch (_: Throwable) {
            emptyMap()
        }

        val list = ArrayList<Message>(base.size + visible.size)
        base.forEach { row ->
            val outbox = outboxByProvider[row.id]
            val parts = outbox?.let { partsByMessage[it.id] } ?: emptyList()
            list.add(
                row.copy(
                    outboxId = outbox?.id,
                    outboxState = outbox?.state,
                    partsTotal = outbox?.partsTotal ?: 1,
                    partsSent = parts.count { it.sent },
                    partsDelivered = parts.count { it.delivered },
                    errorText = outbox?.error,
                )
            )
        }

        visible
            .filter { msg ->
                msg.threadId == threadId || PhoneNumbers.sameNumber(msg.recipients, address)
            }
            .forEach { msg ->
                val parts = partsByMessage[msg.id] ?: emptyList()
                list.add(
                    Message(
                        id = -msg.id,
                        threadId = threadId,
                        address = msg.recipients,
                        body = msg.body,
                        date = msg.createdAt,
                        isIncoming = false,
                        read = true,
                        failed = msg.state == OutboxState.FAILED,
                        outboxId = msg.id,
                        outboxState = msg.state,
                        scheduled = msg.scheduled,
                        scheduledAt = if (msg.scheduled) msg.sendAt else null,
                        subscriptionId = msg.subscriptionId,
                        partsTotal = msg.partsTotal,
                        partsSent = parts.count { it.sent },
                        partsDelivered = parts.count { it.delivered },
                        errorText = msg.error,
                    )
                )
            }

        list.sortBy { it.date }
        return list
    }

    suspend fun searchMessages(query: String, limit: Int = 200): List<MessageHit> =
        withContext(io) {
            val normalized = TextNormalizer.normalize(query.trim())
            if (normalized.length < 2) return@withContext emptyList()
            val names = contacts.snapshot()
            try {
                // LIKE فقط پیش‌فیلتر است؛ «کلمهٔ کامل» در همین‌جا غربال می‌شود.
                val fetchLimit = (limit * 5).coerceAtMost(2_000)
                messageDao.search(normalized, fetchLimit)
                    .filter { row ->
                        SearchWords.containsWord(row.body, normalized) ||
                            TextNormalizer.normalize(row.address).contains(normalized)
                    }
                    .take(limit)
                    .map { row ->
                        MessageHit(
                            messageId = row.id,
                            threadId = row.threadId,
                            address = row.address,
                            name = names[PhoneNumbers.canonical(row.address)],
                            body = row.body,
                            date = row.date,
                            isIncoming = row.isIncoming,
                        )
                    }
            } catch (_: Throwable) {
                emptyList()
            }
        }

    suspend fun markThreadRead(threadId: Long) = withContext(io) {
        try {
            val values = ContentValues().apply {
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }
            resolver.update(
                Telephony.Sms.CONTENT_URI,
                values,
                Telephony.Sms.THREAD_ID + " = ? AND " + Telephony.Sms.READ + " = 0",
                arrayOf(threadId.toString()),
            )
        } catch (_: Throwable) {
        }
        try {
            messageDao.markThreadRead(threadId)
        } catch (_: Throwable) {
        }
        refresh()
    }

    suspend fun deleteMessage(id: Long) = withContext(io) {
        try {
            messageDao.byId(id)?.let { trashDao.insert(it.toTrash()) }
        } catch (_: Throwable) {
        }
        try {
            resolver.delete(Telephony.Sms.CONTENT_URI, Telephony.Sms._ID + " = ?", arrayOf(id.toString()))
        } catch (_: Throwable) {
        }
        try {
            messageDao.delete(id)
        } catch (_: Throwable) {
        }
        refresh()
    }

    suspend fun deleteThread(threadId: Long) = withContext(io) {
        try {
            val rows = messageDao.byThreadOnce(threadId)
            if (rows.isNotEmpty()) trashDao.insertAll(rows.map { it.toTrash() })
        } catch (_: Throwable) {
        }
        try {
            resolver.delete(
                Telephony.Sms.CONTENT_URI,
                Telephony.Sms.THREAD_ID + " = ?",
                arrayOf(threadId.toString()),
            )
        } catch (_: Throwable) {
        }
        try {
            messageDao.deleteThread(threadId)
        } catch (_: Throwable) {
        }
        refresh()
    }

    suspend fun restoreTrash(entryId: Long) = withContext(io) {
        val entry = trashDao.byId(entryId) ?: return@withContext
        try {
            messageDao.insertAll(listOf(entry.toStored()))
        } catch (_: Throwable) {
        }
        trashDao.delete(entryId)
        refresh()
    }

    suspend fun emptyTrash() = withContext(io) {
        trashDao.clear()
    }

    suspend fun insertOutgoing(
        address: String,
        body: String,
        date: Long,
        subscriptionId: Int,
        status: Int = Telephony.Sms.STATUS_PENDING,
    ): Long? = withContext(io) {
        try {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, date)
                put(Telephony.Sms.DATE_SENT, date)
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
                put(Telephony.Sms.STATUS, status)
                if (subscriptionId > 0) put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
            }
            resolver.insert(Telephony.Sms.CONTENT_URI, values)?.lastPathSegment?.toLongOrNull()
        } catch (_: Throwable) {
            null
        } finally {
            refresh()
        }
    }

    suspend fun updateProviderStatus(providerId: Long, status: Int) = withContext(io) {
        try {
            val values = ContentValues().apply { put(Telephony.Sms.STATUS, status) }
            resolver.update(
                Telephony.Sms.CONTENT_URI,
                values,
                Telephony.Sms._ID + " = ?",
                arrayOf(providerId.toString()),
            )
        } catch (_: Throwable) {
        }
        refresh()
    }

    suspend fun insertIncoming(
        address: String,
        body: String,
        date: Long,
        subscriptionId: Int,
    ) = withContext(io) {
        try {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, date)
                put(Telephony.Sms.DATE_SENT, date)
                put(Telephony.Sms.READ, 0)
                put(Telephony.Sms.SEEN, 0)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
                if (subscriptionId > 0) put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
            }
            val uri = resolver.insert(Telephony.Sms.CONTENT_URI, values)
            val newId = uri?.lastPathSegment?.toLongOrNull()
            if (newId != null && newId > 0) {
                messageDao.insertAll(
                    listOf(
                        StoredMessage(
                            id = newId,
                            threadId = try {
                                Telephony.Threads.getOrCreateThreadId(context, address)
                            } catch (_: Throwable) {
                                0L
                            },
                            address = address,
                            body = body,
                            bodyNorm = TextNormalizer.normalize(body),
                            date = date,
                            isIncoming = true,
                            read = false,
                            failed = false,
                            subscriptionId = subscriptionId,
                        )
                    )
                )
            }
        } catch (_: Throwable) {
        } finally {
            refresh()
        }
    }

    suspend fun isMuted(threadId: Long): Boolean =
        runCatching { threadFlagDao.forThread(threadId)?.muted ?: false }.getOrDefault(false)

    suspend fun isBlocked(address: String): Boolean {
        val canonical = PhoneNumbers.canonical(address)
        if (canonical.isEmpty()) return false
        return blockedDao.allOnce().any { PhoneNumbers.sameNumber(it.number, canonical) }
    }
}

/** پیام پیش از حذف در سطل آشغال نگه داشته می‌شود. */
fun StoredMessage.toTrash(): TrashEntry = TrashEntry(
    messageId = id,
    threadId = threadId,
    address = address,
    body = body,
    bodyNorm = bodyNorm,
    date = date,
    isIncoming = isIncoming,
    read = read,
    failed = failed,
    subscriptionId = subscriptionId,
)

fun TrashEntry.toStored(): StoredMessage = StoredMessage(
    id = messageId,
    threadId = threadId,
    address = address,
    body = body,
    bodyNorm = bodyNorm,
    date = date,
    isIncoming = isIncoming,
    read = read,
    failed = failed,
    subscriptionId = subscriptionId,
)
