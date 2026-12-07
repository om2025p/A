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
import ir.imana.messenger.data.model.Conversation
import ir.imana.messenger.data.model.Message
import ir.imana.messenger.data.model.MessageHit
import ir.imana.messenger.data.model.OutboxState
import ir.imana.messenger.util.PhoneNumbers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
    private var syncRunning = false

    fun refresh() {
        tick.value = System.currentTimeMillis()
        scope.launch { runSync() }
    }

    suspend fun runSync() {
        if (syncRunning) return
        syncRunning = true
        syncing.value = true
        try {
            sync.sync()
        } catch (_: Throwable) {
        } finally {
            syncRunning = false
            syncing.value = false
        }
    }

    private data class Acc(
        val threadId: Long,
        var address: String,
        var snippet: String,
        var date: Long,
        var unread: Int,
        var count: Int,
    )

    fun conversationsFlow(): Flow<List<Conversation>> = combine(
        messageDao.summariesFlow(),
        threadFlagDao.all(),
        blockedDao.all(),
        outboxDao.visibleFlow(),
    ) { summaries, flags, blocked, visible ->
        withContext(io) {
            val names = contacts.snapshot()
            val flagMap = flags.associateBy { it.threadId }
            val blockedSet = blocked.map { it.number }.toSet()

            val result = summaries.map { row ->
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
            result
        }
    }

    fun messagesFlow(threadId: Long, address: String): Flow<List<Message>> {
        val rows = if (threadId > 0L) {
            messageDao.flowByThread(threadId)
        } else {
            messageDao.flowByAddress(PhoneNumbers.canonical(address))
        }
        return combine(rows, outboxDao.visibleFlow()) { stored, visible ->
            withContext(io) {
                mergeMessages(threadId, address, stored, visible)
            }
        }
    }

    private suspend fun mergeMessages(
        threadId: Long,
        address: String,
        stored: List<StoredMessage>,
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

        val list = ArrayList<Message>(stored.size + visible.size)
        stored.forEach { row ->
            val outbox = outboxByProvider[row.id]
            val parts = outbox?.let { partsByMessage[it.id] } ?: emptyList()
            list.add(
                Message(
                    id = row.id,
                    threadId = row.threadId,
                    address = row.address,
                    body = row.body,
                    date = row.date,
                    isIncoming = row.isIncoming,
                    read = row.read,
                    failed = row.failed,
                    outboxId = outbox?.id,
                    outboxState = outbox?.state,
                    subscriptionId = row.subscriptionId,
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
                messageDao.search(normalized, limit).map { row ->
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

    suspend fun isBlocked(address: String): Boolean {
        val canonical = PhoneNumbers.canonical(address)
        if (canonical.isEmpty()) return false
        return blockedDao.allOnce().any { PhoneNumbers.sameNumber(it.number, canonical) }
    }
}
