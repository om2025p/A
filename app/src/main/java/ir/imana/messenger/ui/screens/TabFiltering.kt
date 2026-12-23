package ir.imana.messenger.ui.screens

import ir.imana.messenger.data.TabKeys
import ir.imana.messenger.data.db.TabMember
import ir.imana.messenger.data.model.Conversation

/** عضویت یک تب: با threadId دقیق، و آدرس canonical برای ردیف‌های قدیمی. */
data class TabMembers(
    val threadIds: Set<Long>,
    val addresses: Set<String>,
) {
    fun contains(conversation: Conversation): Boolean {
        if (conversation.threadId > 0L && threadIds.contains(conversation.threadId)) return true
        val key = TabKeys.of(conversation.address)
        return key.isNotEmpty() && addresses.contains(key)
    }

    companion object {
        fun of(rows: List<TabMember>): TabMembers = TabMembers(
            threadIds = rows.map { it.threadId }.filter { it > 0L }.toSet(),
            addresses = rows.map { TabKeys.of(it.address) }
                .filter { it.isNotEmpty() }
                .toSet(),
        )
    }
}

object TabFiltering {

    fun group(rows: List<TabMember>): Map<Long, TabMembers> =
        rows.groupBy { it.tabId }.mapValues { TabMembers.of(it.value) }

    fun apply(
        conversations: List<Conversation>,
        tabId: Long?,
        members: Map<Long, TabMembers>,
    ): List<Conversation> {
        if (tabId == null) return conversations
        val tab = members[tabId] ?: return emptyList()
        return conversations.filter { tab.contains(it) }
    }
}
