package ir.imana.messenger.ui.screens

import ir.imana.messenger.data.db.TabMember
import ir.imana.messenger.data.model.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabFilteringTest {

    private fun conv(threadId: Long, address: String, unread: Int = 0) = Conversation(
        threadId = threadId,
        address = address,
        displayName = "مخاطب $threadId",
        snippet = "پیام",
        date = threadId * 1000,
        unreadCount = unread,
    )

    private val family = conv(11, "09121110011")
    private val work1 = conv(22, "09122220022")
    private val work2 = conv(33, "+989123330033")
    private val stranger = conv(44, "09354440044")

    private val all = listOf(family, work1, work2, stranger)

    @Test
    fun `all tab keeps every conversation`() {
        val rows = listOf(TabMember(2, "09122220022", 22))
        val result = TabFiltering.apply(all, null, TabFiltering.group(rows))
        assertEquals(all, result)
    }

    @Test
    fun `adding two contacts to the second tab shows exactly those two`() {
        val rows = listOf(
            TabMember(1, "09121110011", 11),
            TabMember(2, "09122220022", 22),
            TabMember(2, "09123330033", 33),
        )
        val grouped = TabFiltering.group(rows)

        val second = TabFiltering.apply(all, 2, grouped)
        assertEquals(listOf(work1, work2), second)
        assertFalse(second.contains(stranger))
        assertFalse(second.contains(family))
    }

    @Test
    fun `tabs do not leak members into each other`() {
        val grouped = TabFiltering.group(
            listOf(
                TabMember(1, "09121110011", 11),
                TabMember(2, "09122220022", 22),
            )
        )
        assertEquals(listOf(family), TabFiltering.apply(all, 1, grouped))
        assertEquals(listOf(work1), TabFiltering.apply(all, 2, grouped))
    }

    @Test
    fun `empty tab shows nothing instead of everything`() {
        val grouped = TabFiltering.group(listOf(TabMember(1, "09121110011", 11)))
        assertTrue(TabFiltering.apply(all, 99, grouped).isEmpty())
    }

    @Test
    fun `legacy rows without threadId match by canonical address`() {
        val grouped = TabFiltering.group(listOf(TabMember(3, "09123330033", 0)))
        assertEquals(listOf(work2), TabFiltering.apply(all, 3, grouped))
    }

    @Test
    fun `international and local formats resolve to the same contact`() {
        val grouped = TabFiltering.group(listOf(TabMember(4, "+989122220022", 0)))
        assertEquals(listOf(work1), TabFiltering.apply(all, 4, grouped))
    }

    @Test
    fun `unread badge counts only members of that tab`() {
        val grouped = TabFiltering.group(
            listOf(
                TabMember(1, "09121110011", 11),
                TabMember(2, "09122220022", 22),
            )
        )
        val list = listOf(family.copy(unreadCount = 3), work1.copy(unreadCount = 5), work2)
        val perTab: Map<Long, Int> = grouped.mapValues { (_, tab) ->
            list.filter { tab.contains(it) }.sumOf { it.unreadCount }
        }
        assertEquals(3, perTab[1])
        assertEquals(5, perTab[2])
    }
}
