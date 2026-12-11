package ir.imana.messenger.data.db

import androidx.room.Entity
import androidx.room.Index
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
    /** پاپ‌آپ تمام‌صفحه برای این مخاطب روشن است. */
    val popup: Boolean = false,
)

@Entity(tableName = "blocked_number")
data class BlockedNumber(
    @PrimaryKey val number: String,
    val createdAt: Long = System.currentTimeMillis(),
    /** خودکار به‌خاطر تبلیغات مسدود شده است. */
    val auto: Boolean = false,
    /** تکه‌ای از متن پیام که باعث مسدودسازی شد. */
    val reason: String? = null,
)

@Entity(tableName = "contact_name")
data class ContactNameEntity(
    @PrimaryKey val key: String,
    val name: String,
    val updatedAt: Long,
)

@Entity(
    tableName = "messages",
    indices = [Index("threadId"), Index("date"), Index("address")],
)
data class StoredMessage(
    @PrimaryKey val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val bodyNorm: String,
    val date: Long,
    val isIncoming: Boolean,
    val read: Boolean,
    val failed: Boolean,
    val subscriptionId: Int,
)

data class AddressCount(
    val address: String,
    val total: Int,
)

data class ThreadSummary(
    val threadId: Long,
    val address: String,
    val snippet: String,
    val date: Long,
    val messageCount: Int,
    val unreadCount: Int,
)

@Entity(tableName = "tab_group")
data class TabGroup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val position: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "tab_member",
    primaryKeys = ["tabId", "address"],
    indices = [Index("address")],
)
data class TabMember(
    val tabId: Long,
    val address: String,
    val threadId: Long = 0L,
)

data class TabCount(
    val tabId: Long,
    val total: Int,
)

/** پیام حذف‌شده؛ تا وقتی کاربر سطل را خالی نکند قابل بازگردانی است. */
@Entity(tableName = "trash")
data class TrashEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageId: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val bodyNorm: String,
    val date: Long,
    val isIncoming: Boolean,
    val read: Boolean,
    val failed: Boolean,
    val subscriptionId: Int,
    val deletedAt: Long = System.currentTimeMillis(),
)
