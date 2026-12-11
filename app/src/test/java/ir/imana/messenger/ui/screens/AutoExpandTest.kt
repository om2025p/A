package ir.imana.messenger.ui.screens

import ir.imana.messenger.data.model.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoExpandTest {

    private fun conv(threadId: Long, date: Long) = Conversation(
        threadId = threadId,
        address = "0912000000$threadId",
        displayName = "مخاطب",
        snippet = "پیام",
        date = date,
        unreadCount = 0,
    )

    private fun parts(epoch: Long) = PersianDate.parts(epoch)

    @Test
    fun `newest group stays expanded even when other groups are collapsed`() {
        val now = System.currentTimeMillis()
        val old = now - 400L * 24 * 60 * 60 * 1000
        val list = listOf(conv(1, old), conv(2, now))

        val keys = autoExpandKeys(list, ::parts)
        val newest = parts(now)
        assertTrue(keys.contains("y" + newest.year))
        assertTrue(keys.contains("m" + newest.year + "-" + newest.month))
    }

    @Test
    fun `empty list expands nothing`() {
        assertEquals(emptySet<String>(), autoExpandKeys(emptyList(), ::parts))
    }

    @Test
    fun `collapsed groups hide rows so the banner has a real count`() {
        val now = System.currentTimeMillis()
        val old = now - 400L * 24 * 60 * 60 * 1000
        val list = listOf(conv(1, old), conv(2, now))
        val expanded = autoExpandKeys(list, ::parts)

        val items = treeItems(list, ::parts, parts(now), parts(now), expanded)
        val rows = items.filterIsInstance<ConversationItem.Row>().size
        assertTrue("جدیدترین گفتگو باید دیده شود", rows >= 1)
        assertTrue("گفتگوی قدیمی داخل گروه بسته می‌ماند", rows < list.size)
    }
}
