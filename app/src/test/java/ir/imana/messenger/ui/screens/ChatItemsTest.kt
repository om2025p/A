package ir.imana.messenger.ui.screens

import ir.imana.messenger.data.model.Message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatItemsTest {

    private fun message(id: Long, date: Long) = Message(
        id = id,
        threadId = 1L,
        address = "09121234567",
        body = "متن $id",
        date = date,
        isIncoming = false,
        read = true,
        failed = false,
    )

    @Test
    fun newestMessageIsFirstItemSoItAppearsAtBottom() {
        val items = buildChatItems(
            listOf(message(1, 1_000), message(2, 2_000), message(3, 3_000)),
        ) { "امروز" }

        val first = items.first()
        assertTrue(first is ChatItem.Msg)
        assertEquals(3L, (first as ChatItem.Msg).message.id)
    }

    @Test
    fun oldestMessageComesBeforeTrailingDaySeparator() {
        val items = buildChatItems(
            listOf(message(1, 1_000), message(2, 2_000), message(3, 3_000)),
        ) { "امروز" }

        val lastMessage = items.filterIsInstance<ChatItem.Msg>().last()
        assertEquals(1L, lastMessage.message.id)
        assertTrue(items.last() is ChatItem.Day)
    }

    @Test
    fun unorderedInputStillEndsWithNewestFirst() {
        val items = buildChatItems(
            listOf(message(3, 3_000), message(1, 1_000), message(2, 2_000)),
        ) { "امروز" }

        val first = items.first()
        assertTrue(first is ChatItem.Msg)
        assertEquals(3L, (first as ChatItem.Msg).message.id)
    }

    @Test
    fun daySeparatorSitsAboveItsGroup() {
        val items = buildChatItems(
            listOf(message(1, 1_000), message(2, 2_000), message(3, 3_000)),
        ) { if (it < 2_500) "دیروز" else "امروز" }

        assertTrue(items[0] is ChatItem.Msg)
        val second = items[1]
        assertTrue(second is ChatItem.Day)
        assertEquals("امروز", (second as ChatItem.Day).label)

        val last = items.last()
        assertTrue(last is ChatItem.Day)
        assertEquals("دیروز", (last as ChatItem.Day).label)
    }

    @Test
    fun everyMessageIsPresentExactlyOnce() {
        val messages = (1L..25L).map { message(it, it * 1_000) }
        val items = buildChatItems(messages) { "امروز" }

        val ids = items.filterIsInstance<ChatItem.Msg>().map { it.message.id }
        assertEquals(messages.size, ids.size)
        assertEquals(messages.map { it.id }.toSet(), ids.toSet())
    }

    @Test
    fun emptyConversationProducesNoItems() {
        assertTrue(buildChatItems(emptyList()) { "امروز" }.isEmpty())
    }
}
