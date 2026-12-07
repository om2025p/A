package ir.imana.messenger.ui.screens

import ir.imana.messenger.data.model.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationGroupingTest {

    private val today = DateParts(1404, 8, 17)
    private val yesterday = DateParts(1404, 8, 16)

    private fun conv(
        threadId: Long,
        day: Int,
        month: Int = 8,
        year: Int = 1404,
        pinned: Boolean = false,
        address: String = "0912" + threadId,
    ) = Conversation(
        threadId = threadId,
        address = address,
        displayName = null,
        snippet = "s",
        date = threadId,
        unreadCount = 0,
        pinned = pinned,
    ) to DateParts(year, month, day)

    private fun build(rows: List<Pair<Conversation, DateParts>>): (Long) -> DateParts {
        val map = rows.associate { it.first.date to it.second }
        return { millis -> map[millis] ?: today }
    }

    @Test
    fun `flat groups by day and labels today and yesterday`() {
        val rows = listOf(conv(3, 17), conv(2, 16), conv(1, 10))
        val items = flatItems(rows.map { it.first }, build(rows), today, yesterday)

        val headers = items.filterIsInstance<ConversationItem.Header>()
        assertEquals(listOf("امروز", "دیروز", "۱۰ آذر"), headers.map { it.label })
        assertEquals(6, items.size)
    }

    @Test
    fun `flat puts pinned rows first`() {
        val rows = listOf(conv(3, 17), conv(2, 5, pinned = true))
        val items = flatItems(rows.map { it.first }, build(rows), today, yesterday)

        val first = items.first() as ConversationItem.Header
        assertEquals("پین‌شده", first.label)
        assertTrue(items[1] is ConversationItem.Row)
        assertEquals(2L, (items[1] as ConversationItem.Row).conversation.threadId)
    }

    @Test
    fun `tree collapses months that are not expanded`() {
        val rows = listOf(conv(3, 17), conv(2, 16), conv(1, 3, month = 7))
        val items = treeItems(
            rows.map { it.first },
            build(rows),
            today,
            yesterday,
            expanded = setOf("y1404", "m1404-8"),
        )

        val labels = items.filterIsInstance<ConversationItem.Header>().map { it.label }
        assertEquals(listOf("۱۴۰۴", "آذر ۱۴۰۴", "امروز", "دیروز", "آبان ۱۴۰۴"), labels)
        assertEquals(2, items.count { it is ConversationItem.Row })
    }

    @Test
    fun `tree hides months when year is collapsed`() {
        val rows = listOf(conv(1, 17), conv(2, 3, month = 7))
        val items = treeItems(
            rows.map { it.first },
            build(rows),
            today,
            yesterday,
            expanded = emptySet(),
        )

        assertEquals(1, items.size)
        assertEquals("۱۴۰۴", (items[0] as ConversationItem.Header).label)
        assertEquals(2, (items[0] as ConversationItem.Header).count)
    }

    @Test
    fun `tree separates years`() {
        val rows = listOf(conv(1, 17), conv(2, 5, year = 1403))
        val items = treeItems(
            rows.map { it.first },
            build(rows),
            today,
            yesterday,
            expanded = setOf("y1404", "y1403"),
        )

        val years = items.filterIsInstance<ConversationItem.Header>().filter { it.level == 0 }
        assertEquals(listOf("۱۴۰۴", "۱۴۰۳"), years.map { it.label })
    }
}

class PersianDateTest {

    @Test
    fun `converts known nowruz dates`() {
        assertEquals(DateParts(1403, 0, 1), PersianDate.fromGregorian(2024, 3, 20))
        assertEquals(DateParts(1404, 0, 1), PersianDate.fromGregorian(2025, 3, 21))
    }

    @Test
    fun `converts mid year dates`() {
        assertEquals(DateParts(1404, 8, 16), PersianDate.fromGregorian(2025, 12, 7))
        assertEquals(DateParts(1404, 10, 29), PersianDate.fromGregorian(2026, 2, 18))
    }

    @Test
    fun `month names are ordered`() {
        assertEquals("فروردین", PersianDate.monthName(0))
        assertEquals("اسفند", PersianDate.monthName(11))
    }
}
