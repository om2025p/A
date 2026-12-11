package ir.imana.messenger.data

import ir.imana.messenger.data.db.BlockedDao
import ir.imana.messenger.data.db.TabDao
import ir.imana.messenger.data.db.TabMember
import ir.imana.messenger.data.db.ThreadFlagDao
import ir.imana.messenger.data.db.withArchive
import ir.imana.messenger.data.model.Conversation
import ir.imana.messenger.util.PhoneNumbers

/**
 * افزودن/حذف مخاطب از تب. مخاطب مسدود یا آرشیو پیش از افزودن به فهرست برمی‌گردد،
 * وگرنه در تب هم دیده نمی‌شد.
 */
class TabMembershipService(
    private val tabDao: TabDao,
    private val blockedDao: BlockedDao,
    private val flagDao: ThreadFlagDao,
) {

    suspend fun add(tabId: Long, conversation: Conversation) {
        if (conversation.blocked) {
            blockedDao.delete(PhoneNumbers.canonical(conversation.address))
        }
        if (conversation.archived) {
            val current = flagDao.forThread(conversation.threadId)
            flagDao.upsert(current.withArchive(conversation.threadId, false))
        }
        tabDao.addMember(
            TabMember(
                tabId = tabId,
                address = PhoneNumbers.canonical(conversation.address),
                threadId = conversation.threadId,
            )
        )
    }

    suspend fun remove(tabId: Long, conversation: Conversation) {
        tabDao.removeMember(
            tabId = tabId,
            address = PhoneNumbers.canonical(conversation.address),
            threadId = conversation.threadId,
        )
    }
}
