package ir.imana.messenger.data.model

object OutboxState {
    const val QUEUED = "QUEUED"
    const val SENDING = "SENDING"
    const val SENT = "SENT"
    const val PARTIAL = "PARTIAL"
    const val DELIVERED = "DELIVERED"
    const val FAILED = "FAILED"
    const val CANCELLED = "CANCELLED"
}

data class Conversation(
    val threadId: Long,
    val address: String,
    val displayName: String?,
    val snippet: String,
    val date: Long,
    val unreadCount: Int,
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val blocked: Boolean = false,
    val muted: Boolean = false,
    val pendingCount: Int = 0,
    val pendingBody: String? = null,
    val messageCount: Int = 0,
    val isGroup: Boolean = false,
    val groupSize: Int = 0,
    val draft: String? = null,
) {
    val title: String
        get() = when {
            displayName != null -> displayName
            isGroup -> "گروه ($groupSize نفر)"
            address.isBlank() -> "ناشناس"
            else -> address
        }
}

data class Message(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    val isIncoming: Boolean,
    val read: Boolean,
    val failed: Boolean,
    val outboxId: Long? = null,
    val outboxState: String? = null,
    val subscriptionId: Int = -1,
    val partsTotal: Int = 1,
    val partsSent: Int = 0,
    val partsDelivered: Int = 0,
    val errorText: String? = null,
    val scheduled: Boolean = false,
    val scheduledAt: Long? = null,
) {
    val isPending: Boolean
        get() = outboxState == OutboxState.QUEUED || outboxState == OutboxState.SENDING
}

data class Contact(
    val name: String,
    val number: String,
    val normalized: String,
)

data class MessageHit(
    val messageId: Long,
    val threadId: Long,
    val address: String,
    val name: String?,
    val body: String,
    val date: Long,
    val isIncoming: Boolean,
) {
    val title: String get() = name ?: address
}
