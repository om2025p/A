package ir.imana.messenger.data

import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import ir.imana.messenger.data.db.BlockedDao
import ir.imana.messenger.data.db.CachedMessageDao
import ir.imana.messenger.data.db.CachedMessageEntity
import ir.imana.messenger.data.db.ConversationCacheDao
import ir.imana.messenger.data.db.ConversationCacheEntity
import ir.imana.messenger.data.db.OutboxDao
import ir.imana.messenger.data.db.OutboxMessage
import ir.imana.messenger.data.db.ThreadFlagDao
import ir.imana.messenger.data.model.Conversation
import ir.imana.messenger.data.model.Message
import ir.imana.messenger.data.model.MessageHit
import ir.imana.messenger.data.model.OutboxState
import ir.imana.messenger.util.PhoneNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

class SmsRepository(
    private val context: Context,
    private val contacts: ContactsRepository,
    private val outboxDao: OutboxDao,
    private val threadFlagDao: ThreadFlagDao,
    private val blockedDao: BlockedDao,
    private val conversationCacheDao: ConversationCacheDao,
    private val cachedMessageDao: CachedMessageDao,
) {

    private val resolver = context.contentResolver
    private val tick = MutableStateFlow(0L)
    private val io = Dispatchers.IO
    private val handler = Handler(Looper.getMainLooper())
    private val refreshRunnable = Runnable { tick.value = System.currentTimeMillis() }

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

    fun refresh() {
        tick.value = System.currentTimeMillis()
    }

    private data class Acc(
        val threadId: Long,
        var address: String,
        var snippet: String,
        var date: Long,
        var unread: Int,
        var count: Int,
    )

    fun conversationsFlow(): Flow<List<Conversation>> = flow {
        val cached = withContext(io) {
            try {
                conversationCacheDao.allOnce().map { it.toConversation() }
            } catch (_: Throwable) {
                emptyList()
            }
        }
        if (cached.isNotEmpty()) emit(cached)
        emitAll(scanConversations())
    }

    private fun scanConversations(): Flow<List<Conversation>> = combine(
        tick,
        threadFlagDao.all(),
        blockedDao.all(),
        outboxDao.visibleFlow(),
    ) { _, flags, blocked, visible ->
        withContext(io) {
            val names = contacts.snapshot()
            val map = LinkedHashMap<Long, Acc>()
            // بدون ستون BODY: کل تاریخچه خوانده می‌شود، نه فقط چند هزار پیام آخر.
            val projection = arrayOf(
                Telephony.Sms.THREAD_ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.DATE,
                Telephony.Sms.READ,
            )
            try {
                resolver.query(
                    Telephony.Sms.CONTENT_URI,
                    projection,
                    null,
                    null,
                    Telephony.Sms.DATE + " DESC",
                )?.use { c ->
                    var scanned = 0
                    while (c.moveToNext() && scanned < 200_000) {
                        scanned++
                        val threadId = c.getLong(0)
                        if (threadId <= 0) continue
                        val acc = map[threadId]
                        if (acc == null) {
                            map[threadId] = Acc(
                                threadId = threadId,
                                address = c.getString(1) ?: "",
                                snippet = "",
                                date = c.getLong(2),
                                unread = if (c.getInt(3) == 1) 0 else 1,
                                count = 1,
                            )
                        } else {
                            acc.count++
                            if (c.getInt(3) != 1) acc.unread++
                        }
                    }
                }
            } catch (_: Throwable) {
            }

            // متن آخرین پیام هر گفتگو، با یک پرس‌وجوی سبک روی جدول conversations
            try {
                resolver.query(
                    Telephony.Sms.Conversations.CONTENT_URI,
                    arrayOf("thread_id", "snippet"),
                    null,
                    null,
                    null,
                )?.use { c ->
                    while (c.moveToNext()) {
                        val acc = map[c.getLong(0)] ?: continue
                        val snippet = c.getString(1)
                        if (!snippet.isNullOrBlank()) acc.snippet = snippet
                    }
                }
            } catch (_: Throwable) {
            }

            val flagMap = flags.associateBy { it.threadId }
            val blockedSet = blocked.map { it.number }.toSet()

            val result = map.values.map { acc ->
                val canonical = PhoneNumbers.canonical(acc.address)
                val flag = flagMap[acc.threadId]
                Conversation(
                    threadId = acc.threadId,
                    address = acc.address,
                    displayName = names[canonical] ?: names[acc.address],
                    snippet = acc.snippet,
                    date = acc.date,
                    unreadCount = acc.unread,
                    pinned = flag?.pinned ?: false,
                    archived = flag?.archived ?: false,
                    blocked = blockedSet.contains(canonical),
                    messageCount = acc.count,
                )
            }.toMutableList()

            // مکالماتی که فقط در صف ارسال هستند (هنوز در دفترچه گوشی ثبت نشده‌اند)
            val activeStates = setOf(OutboxState.QUEUED, OutboxState.SENDING)

            visible.forEach { msg ->
                val active = msg.state in activeStates
                val canonical = PhoneNumbers.canonical(msg.recipients)
                val existing = result.firstOrNull {
                    PhoneNumbers.sameNumber(it.address, msg.recipients)
                }
                if (existing != null) {
                    val idx = result.indexOf(existing)
                    result[idx] = existing.copy(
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
            try {
                conversationCacheDao.clear()
                conversationCacheDao.insertAll(result.map { it.toCacheEntity() })
            } catch (_: Throwable) {
            }
            result
        }
    }

    fun messagesFlow(threadId: Long, address: String): Flow<List<Message>> = flow {
        val cached = withContext(io) {
            try {
                val rows = if (threadId > 0L) {
                    cachedMessageDao.byThread(threadId, 300)
                } else {
                    cachedMessageDao.byAddress(PhoneNumbers.canonical(address), 300)
                }
                rows.map { it.toMessage() }.sortedBy { it.date }
            } catch (_: Throwable) {
                emptyList()
            }
        }
        if (cached.isNotEmpty()) emit(cached)
        emitAll(scanMessages(threadId, address))
    }

    private fun scanMessages(threadId: Long, address: String): Flow<List<Message>> = combine(
        tick,
        outboxDao.visibleFlow(),
    ) { _, visible ->
        withContext(io) {
            val list = buildMessages(threadId, address, visible.filter { msg ->
                msg.threadId == threadId || PhoneNumbers.sameNumber(msg.recipients, address)
            })
            try {
                val real = list.filter { it.id > 0L }
                if (real.isNotEmpty()) {
                    if (threadId > 0L) cachedMessageDao.clearThread(threadId)
                    cachedMessageDao.insertAll(real.map { it.toCacheEntity(threadId) })
                }
            } catch (_: Throwable) {
            }
            list
        }
    }

    private suspend fun buildMessages(
        threadId: Long,
        address: String,
        pending: List<OutboxMessage>,
    ): List<Message> {
        val list = ArrayList<Message>()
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
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.READ,
            Telephony.Sms.TYPE,
            Telephony.Sms.STATUS,
            Telephony.Sms.SUBSCRIPTION_ID,
        )
        fun readRows(selection: String?, args: Array<String>?) {
            try {
                resolver.query(
                    Telephony.Sms.CONTENT_URI,
                    projection,
                    selection,
                    args,
                    Telephony.Sms.DATE + " DESC",
                )?.use { c ->
                    var scanned = 0
                    while (c.moveToNext() && scanned < 5000) {
                        scanned++
                        val type = c.getInt(6)
                        val status = c.getInt(7)
                        val rowId = c.getLong(0)
                        val outbox = outboxByProvider[rowId]
                        val parts = outbox?.let { partsByMessage[it.id] } ?: emptyList()
                        list.add(
                            Message(
                                id = rowId,
                                threadId = c.getLong(1),
                                address = c.getString(2) ?: address,
                                body = c.getString(3) ?: "",
                                date = c.getLong(4),
                                isIncoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX,
                                read = c.getInt(5) == 1,
                                failed = type == Telephony.Sms.MESSAGE_TYPE_FAILED ||
                                    status == Telephony.Sms.STATUS_FAILED,
                                outboxId = outbox?.id,
                                outboxState = outbox?.state,
                                subscriptionId = c.getInt(8),
                                partsTotal = outbox?.partsTotal ?: 1,
                                partsSent = parts.count { it.sent },
                                partsDelivered = parts.count { it.delivered },
                                errorText = outbox?.error,
                            )
                        )
                    }
                }
            } catch (_: Throwable) {
            }
        }

        if (threadId > 0L) {
            readRows(Telephony.Sms.THREAD_ID + " = ?", arrayOf(threadId.toString()))
        }
        if (list.isEmpty() && address.isNotBlank()) {
            val canonical = PhoneNumbers.canonical(address)
            readRows(
                Telephony.Sms.ADDRESS + " IN (?, ?)",
                arrayOf(address, canonical),
            )
        }

        pending.forEach { msg ->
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

    suspend fun searchMessages(query: String, limit: Int = 120): List<MessageHit> =
        withContext(io) {
            val q = query.trim()
            if (q.length < 2) return@withContext emptyList()
            val out = ArrayList<MessageHit>()
            try {
                resolver.query(
                    Telephony.Sms.CONTENT_URI,
                    arrayOf(
                        Telephony.Sms._ID,
                        Telephony.Sms.THREAD_ID,
                        Telephony.Sms.ADDRESS,
                        Telephony.Sms.BODY,
                        Telephony.Sms.DATE,
                        Telephony.Sms.TYPE,
                    ),
                    Telephony.Sms.BODY + " LIKE ?",
                    arrayOf("%" + q + "%"),
                    Telephony.Sms.DATE + " DESC",
                )?.use { c ->
                    while (c.moveToNext() && out.size < limit) {
                        val address = c.getString(2) ?: ""
                        out.add(
                            MessageHit(
                                messageId = c.getLong(0),
                                threadId = c.getLong(1),
                                address = address,
                                name = contacts.nameFor(address),
                                body = c.getString(3) ?: "",
                                date = c.getLong(4),
                                isIncoming = c.getInt(5) == Telephony.Sms.MESSAGE_TYPE_INBOX,
                            )
                        )
                    }
                }
            } catch (_: Throwable) {
            }
            out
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
        refresh()
    }

    suspend fun deleteMessage(id: Long) = withContext(io) {
        try {
            resolver.delete(Telephony.Sms.CONTENT_URI, Telephony.Sms._ID + " = ?", arrayOf(id.toString()))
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
            resolver.insert(Telephony.Sms.CONTENT_URI, values)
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

private fun ConversationCacheEntity.toConversation() = Conversation(
    threadId = threadId,
    address = address,
    displayName = displayName,
    snippet = snippet,
    date = date,
    unreadCount = unreadCount,
    pinned = pinned,
    archived = archived,
    blocked = blocked,
    messageCount = messageCount,
)

private fun Conversation.toCacheEntity() = ConversationCacheEntity(
    threadId = threadId,
    address = address,
    displayName = displayName,
    snippet = snippet,
    date = date,
    unreadCount = unreadCount,
    pinned = pinned,
    archived = archived,
    blocked = blocked,
    messageCount = messageCount,
)

private fun CachedMessageEntity.toMessage() = Message(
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

private fun Message.toCacheEntity(threadId: Long) = CachedMessageEntity(
    id = id,
    threadId = if (this.threadId > 0L) this.threadId else threadId,
    address = address,
    body = body,
    date = date,
    isIncoming = isIncoming,
    read = read,
    failed = failed,
    subscriptionId = subscriptionId,
)
