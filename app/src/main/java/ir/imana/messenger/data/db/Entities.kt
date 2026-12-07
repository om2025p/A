package ir.imana.messenger.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import ir.imana.messenger.data.model.OutboxState

@Entity(tableName = "outbox")
data class OutboxMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipients: String,
    val batchId: String = "",
    val body: String,
    val subscriptionId: Int = -1,
    val threadId: Long? = null,
    val partsTotal: Int = 1,
    val encoding: String = "UCS2",
    val createdAt: Long = System.currentTimeMillis(),
    val sendAt: Long = System.currentTimeMillis(),
    val state: String = OutboxState.QUEUED,
    val error: String? = null,
    val providerId: Long? = null,
    val insertedIntoProvider: Boolean = false,
    val scheduled: Boolean = false,
)

@Entity(
    tableName = "outbox_part",
    primaryKeys = ["messageId", "partIndex"],
    foreignKeys = [
        ForeignKey(
            entity = OutboxMessage::class,
            parentColumns = ["id"],
            childColumns = ["messageId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class OutboxPart(
    val messageId: Long,
    val partIndex: Int,
    val sent: Boolean = false,
    val delivered: Boolean = false,
    val errorCode: Int? = null,
    val sentAt: Long? = null,
    val deliveredAt: Long? = null,
)

@Entity(tableName = "thread_flag")
data class ThreadFlag(
    @PrimaryKey val threadId: Long,
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val muted: Boolean = false,
)

@Entity(tableName = "blocked_number")
data class BlockedNumber(
    @PrimaryKey val number: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "conversation_cache")
data class ConversationCacheEntity(
    @PrimaryKey val threadId: Long,
    val address: String,
    val displayName: String?,
    val snippet: String,
    val date: Long,
    val unreadCount: Int,
    val pinned: Boolean,
    val archived: Boolean,
    val blocked: Boolean,
    val messageCount: Int,
)

@Entity(tableName = "contact_name")
data class ContactNameEntity(
    @PrimaryKey val key: String,
    val name: String,
    val updatedAt: Long,
)

@Entity(tableName = "cached_message")
data class CachedMessageEntity(
    @PrimaryKey val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    val isIncoming: Boolean,
    val read: Boolean,
    val failed: Boolean,
    val subscriptionId: Int,
)
