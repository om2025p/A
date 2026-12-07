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

    @Query(
        """
        SELECT m.threadId AS threadId, m.address AS address, m.body AS snippet, m.date AS date,
               (SELECT COUNT(*) FROM messages x WHERE x.threadId = m.threadId) AS messageCount,
               (SELECT COUNT(*) FROM messages x WHERE x.threadId = m.threadId
                   AND x.read = 0 AND x.isIncoming = 1) AS unreadCount
        FROM messages m
        WHERE m.date = (SELECT MAX(y.date) FROM messages y WHERE y.threadId = m.threadId)
        """
    )
    fun summariesFlow(): Flow<List<ThreadSummary>>

    @Query(
        """
        SELECT m.threadId AS threadId, m.address AS address, m.body AS snippet, m.date AS date,
               (SELECT COUNT(*) FROM messages x WHERE x.threadId = m.threadId) AS messageCount,
               (SELECT COUNT(*) FROM messages x WHERE x.threadId = m.threadId
                   AND x.read = 0 AND x.isIncoming = 1) AS unreadCount
        FROM messages m
        WHERE m.date = (SELECT MAX(y.date) FROM messages y WHERE y.threadId = m.threadId)
        """
    )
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
