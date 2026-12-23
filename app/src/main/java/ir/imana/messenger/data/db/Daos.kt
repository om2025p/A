package ir.imana.messenger.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OutboxDao {

    @Insert
    suspend fun insertMessage(message: OutboxMessage): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertParts(parts: List<OutboxPart>)

    @Query("SELECT * FROM outbox WHERE id = :id")
    suspend fun byId(id: Long): OutboxMessage?

    @Query("SELECT * FROM outbox WHERE state IN ('QUEUED','SENDING') ORDER BY sendAt ASC")
    suspend fun active(): List<OutboxMessage>

    @Query("SELECT * FROM outbox WHERE state IN ('QUEUED','SENDING') ORDER BY sendAt ASC")
    fun activeFlow(): Flow<List<OutboxMessage>>

    @Query(
        "SELECT * FROM outbox WHERE state IN ('QUEUED','SENDING','FAILED') " +
            "AND (threadId = :threadId OR recipients = :recipients) ORDER BY createdAt ASC"
    )
    fun pendingForThread(threadId: Long, recipients: String): Flow<List<OutboxMessage>>

    @Query("SELECT * FROM outbox WHERE state = 'FAILED' ORDER BY createdAt DESC LIMIT 50")
    fun failedFlow(): Flow<List<OutboxMessage>>

    @Query(
        "SELECT * FROM outbox WHERE insertedIntoProvider = 0 AND state != 'CANCELLED' " +
            "ORDER BY createdAt ASC"
    )
    fun visibleFlow(): Flow<List<OutboxMessage>>

    @Query("SELECT * FROM outbox WHERE providerId IS NOT NULL")
    suspend fun allWithProvider(): List<OutboxMessage>

    @Query(
        "SELECT * FROM outbox WHERE insertedIntoProvider = 0 AND state != 'CANCELLED' " +
            "ORDER BY createdAt ASC"
    )
    suspend fun visibleOnce(): List<OutboxMessage>

    @Query("SELECT * FROM outbox WHERE providerId = :providerId LIMIT 1")
    suspend fun byProviderId(providerId: Long): OutboxMessage?

    @Query("UPDATE outbox SET state = :state WHERE id = :id AND state = 'QUEUED'")
    suspend fun claim(id: Long, state: String): Int

    @Query("UPDATE outbox SET state = :state, error = :error WHERE id = :id")
    suspend fun finish(id: Long, state: String, error: String?)

    @Query("UPDATE outbox SET providerId = :providerId, insertedIntoProvider = 1 WHERE id = :id")
    suspend fun setProviderId(id: Long, providerId: Long)

    @Query("UPDATE outbox SET partsTotal = :total WHERE id = :id")
    suspend fun setPartsTotal(id: Long, total: Int)

    @Query("UPDATE outbox SET threadId = :threadId WHERE id = :id")
    suspend fun setThreadId(id: Long, threadId: Long)

    @Query("DELETE FROM outbox WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE outbox SET state = 'CANCELLED' WHERE batchId = :batchId AND state IN ('QUEUED','SENDING')")
    suspend fun cancelBatch(batchId: String): Int

    @Query("SELECT * FROM outbox WHERE state = 'QUEUED' AND sendAt <= :now ORDER BY sendAt ASC")
    suspend fun due(now: Long): List<OutboxMessage>

    @Query("SELECT * FROM outbox WHERE state IN ('QUEUED','SENDING') AND batchId = :batchId LIMIT 1")
    suspend fun activeInBatch(batchId: String): OutboxMessage?

    @Query("DELETE FROM outbox WHERE state = 'CANCELLED' AND createdAt < :before")
    suspend fun purgeCancelled(before: Long)

    @Query(
        "UPDATE outbox_part SET sent = :sent, errorCode = :code, " +
            "sentAt = CASE WHEN :sent = 1 THEN :now ELSE sentAt END " +
            "WHERE messageId = :messageId AND partIndex = :partIndex"
    )
    suspend fun markPartSent(
        messageId: Long,
        partIndex: Int,
        sent: Boolean,
        code: Int?,
        now: Long = System.currentTimeMillis(),
    )

    @Query(
        "UPDATE outbox_part SET delivered = :delivered, " +
            "deliveredAt = CASE WHEN :delivered = 1 THEN :now ELSE deliveredAt END " +
            "WHERE messageId = :messageId AND partIndex = :partIndex"
    )
    suspend fun markPartDelivered(
        messageId: Long,
        partIndex: Int,
        delivered: Boolean,
        now: Long = System.currentTimeMillis(),
    )

    @Query("SELECT * FROM outbox_part WHERE messageId = :messageId ORDER BY partIndex")
    suspend fun parts(messageId: Long): List<OutboxPart>

    @Query("SELECT * FROM outbox_part")
    suspend fun allParts(): List<OutboxPart>

    @Query("SELECT COUNT(*) FROM outbox_part WHERE messageId = :messageId AND sent = 1")
    suspend fun sentCount(messageId: Long): Int

    @Query("SELECT COUNT(*) FROM outbox_part WHERE messageId = :messageId AND delivered = 1")
    suspend fun deliveredCount(messageId: Long): Int
}

@Dao
interface ThreadFlagDao {
    @Query("SELECT * FROM thread_flag")
    fun all(): Flow<List<ThreadFlag>>

    @Query("SELECT * FROM thread_flag")
    suspend fun allOnce(): List<ThreadFlag>

    @Query("SELECT * FROM thread_flag WHERE threadId = :threadId")
    suspend fun forThread(threadId: Long): ThreadFlag?

    @Query("SELECT * FROM thread_flag WHERE threadId = :threadId")
    fun flowForThread(threadId: Long): Flow<ThreadFlag?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(flag: ThreadFlag)

    @Query("DELETE FROM thread_flag WHERE threadId = :threadId")
    suspend fun delete(threadId: Long)
}

@Dao
interface BlockedDao {
    @Query("SELECT * FROM blocked_number")
    fun all(): Flow<List<BlockedNumber>>

    @Query("SELECT * FROM blocked_number")
    suspend fun allOnce(): List<BlockedNumber>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(number: BlockedNumber)

    @Query("DELETE FROM blocked_number WHERE number = :number")
    suspend fun delete(number: String)
}

/** یک اسکن + گروه‌بندی؛ روی ۷۰ هزار پیام حدود ۱۳۰ میلی‌ثانیه. */
internal const val SUMMARIES_SQL = """
SELECT m.threadId AS threadId, m.address AS address, m.body AS snippet, m.date AS date,
       c.cnt AS messageCount, c.unread AS unreadCount
FROM messages m
JOIN (SELECT threadId, COUNT(*) AS cnt,
             SUM(CASE WHEN read = 0 AND isIncoming = 1 THEN 1 ELSE 0 END) AS unread,
             MAX(date) AS mx
      FROM messages GROUP BY threadId) c
  ON c.threadId = m.threadId AND c.mx = m.date
GROUP BY m.threadId
ORDER BY m.date DESC
"""

@Dao
interface MessageDao {

    @Query("SELECT * FROM messages WHERE threadId = :threadId ORDER BY date ASC")
    fun flowByThread(threadId: Long): Flow<List<StoredMessage>>

    @Query("SELECT * FROM messages WHERE address = :address ORDER BY date ASC")
    fun flowByAddress(address: String): Flow<List<StoredMessage>>

    @Query("SELECT * FROM messages WHERE threadId = :threadId ORDER BY date ASC")
    suspend fun byThreadOnce(threadId: Long): List<StoredMessage>

    @Query("SELECT * FROM messages WHERE address = :address ORDER BY date ASC")
    suspend fun byAddressOnce(address: String): List<StoredMessage>

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun byId(id: Long): StoredMessage?

    @Query("SELECT DISTINCT address FROM messages")
    suspend fun distinctAddresses(): List<String>

    @Query("SELECT threadId FROM messages WHERE address = :address LIMIT 1")
    suspend fun threadIdForAddress(address: String): Long?

    @Query("SELECT COUNT(*) FROM messages WHERE address = :address")
    suspend fun countForAddress(address: String): Int

    @Query("SELECT * FROM messages WHERE address IN (:addresses) ORDER BY date ASC")
    fun flowByAddresses(addresses: List<String>): Flow<List<StoredMessage>>

    @Query("SELECT address AS address, COUNT(*) AS total FROM messages GROUP BY address")
    fun countsByAddress(): Flow<List<AddressCount>>

    @Query("SELECT COUNT(DISTINCT threadId) FROM messages")
    suspend fun threadCount(): Int

    @Query("SELECT COUNT(*) FROM messages WHERE date < 946684800000")
    suspend fun bogusDateCount(): Int

    @Query("SELECT MIN(date) FROM messages")
    suspend fun oldestDate(): Long

    @Query("SELECT IFNULL(MAX(id), 0) FROM messages")
    suspend fun maxId(): Long

    @Query("SELECT COUNT(*) FROM messages")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM messages WHERE isIncoming = 1")
    suspend fun incomingCount(): Int

    @Query("SELECT COUNT(*) FROM messages WHERE isIncoming = 0")
    suspend fun outgoingCount(): Int

    @Query("SELECT COUNT(*) FROM messages WHERE read = 0 AND isIncoming = 1")
    suspend fun unreadCount(): Int

    @Query("SELECT date FROM messages")
    suspend fun allDates(): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<StoredMessage>)

    @Query("UPDATE messages SET read = 1 WHERE threadId = :threadId")
    suspend fun markThreadRead(threadId: Long)

    @Query("SELECT id FROM messages WHERE read = 0")
    suspend fun unreadIds(): List<Long>

    @Query("UPDATE messages SET read = 1 WHERE id IN (:ids)")
    suspend fun markRead(ids: List<Long>)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM messages WHERE threadId = :threadId")
    suspend fun deleteThread(threadId: Long)

    @Query("DELETE FROM messages")
    suspend fun clearAll()

    @Query(SUMMARIES_SQL)
    fun summariesFlow(): Flow<List<ThreadSummary>>

    @Query(SUMMARIES_SQL)
    suspend fun summariesOnce(): List<ThreadSummary>

    @Query(
        "SELECT * FROM messages WHERE bodyNorm LIKE '%' || :q || '%' " +
            "OR address LIKE '%' || :q || '%' ORDER BY date DESC LIMIT :limit"
    )
    suspend fun search(q: String, limit: Int): List<StoredMessage>
}

@Dao
interface ContactNameDao {
    @Query("SELECT * FROM contact_name")
    suspend fun allOnce(): List<ContactNameEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<ContactNameEntity>)

    @Query("DELETE FROM contact_name")
    suspend fun clear()
}

@Dao
interface TabDao {

    @Query("SELECT * FROM tab_group ORDER BY position ASC, id ASC")
    fun flowGroups(): Flow<List<TabGroup>>

    @Query("SELECT * FROM tab_member")
    fun flowMembers(): Flow<List<TabMember>>

    @Query("SELECT tabId, COUNT(*) AS total FROM tab_member GROUP BY tabId")
    fun flowCounts(): Flow<List<TabCount>>

    @Insert
    suspend fun insertGroup(group: TabGroup): Long

    @Query("UPDATE tab_group SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM tab_group WHERE id = :id")
    suspend fun deleteGroup(id: Long)

    @Query(
        "SELECT g.name FROM tab_group g JOIN tab_member m ON m.tabId = g.id " +
            "WHERE (m.threadId = :threadId AND :threadId > 0) OR m.address = :address"
    )
    suspend fun tabNamesFor(threadId: Long, address: String): List<String>

    @Query("DELETE FROM tab_member WHERE tabId = :tabId")
    suspend fun clearMembers(tabId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addMember(member: TabMember)

    // شرط threadId فقط برای گفتگوی شناخته‌شده؛ وگرنه ردیف‌های threadId=0 هم پاک می‌شدند.
    @Query(
        "DELETE FROM tab_member WHERE tabId = :tabId " +
            "AND (address = :address OR (:threadId > 0 AND threadId = :threadId))"
    )
    suspend fun removeMember(tabId: Long, address: String, threadId: Long)

    @Query("SELECT IFNULL(MAX(position), -1) FROM tab_group")
    suspend fun maxPosition(): Int
}

@Dao
interface TrashDao {
    @Insert
    suspend fun insert(entry: TrashEntry): Long

    @Insert
    suspend fun insertAll(entries: List<TrashEntry>)

    @Query("SELECT * FROM trash ORDER BY deletedAt DESC")
    fun flowAll(): Flow<List<TrashEntry>>

    @Query("SELECT * FROM trash ORDER BY deletedAt DESC")
    suspend fun allOnce(): List<TrashEntry>

    @Query("SELECT * FROM trash WHERE id = :id")
    suspend fun byId(id: Long): TrashEntry?

    @Query("DELETE FROM trash WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM trash")
    suspend fun clear()
}
