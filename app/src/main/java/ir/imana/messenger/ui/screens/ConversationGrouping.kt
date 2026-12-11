package ir.imana.messenger.ui.screens

import ir.imana.messenger.data.model.Conversation
import ir.imana.messenger.util.PhoneNumbers

sealed interface ConversationItem {
    data class Header(
        val key: String,
        val label: String,
        val level: Int,
        val count: Int? = null,
        val expanded: Boolean? = null,
    ) : ConversationItem

    data class Row(val conversation: Conversation) : ConversationItem
}

fun dayLabel(parts: DateParts, today: DateParts, yesterday: DateParts): String = when {
    parts == today -> "امروز"
    parts == yesterday -> "دیروز"
    else -> PhoneNumbers.toPersianDigits(parts.day.toString()) + " " + PersianDate.monthName(parts.month)
}

/** فهرست خطی: هدر چسبان برای هر روز. */
fun flatItems(
    conversations: List<Conversation>,
    partsOf: (Long) -> DateParts,
    today: DateParts,
    yesterday: DateParts,
): List<ConversationItem> {
    val out = ArrayList<ConversationItem>(conversations.size + 8)
    val (pinned, rest) = conversations.partition { it.pinned }

    if (pinned.isNotEmpty()) {
        out += ConversationItem.Header("pinned", "پین‌شده", 0, pinned.size)
        pinned.forEach { out += ConversationItem.Row(it) }
    }

    var lastDay: DateParts? = null
    rest.forEach { conversation ->
        val parts = partsOf(conversation.date)
        if (parts != lastDay) {
            out += ConversationItem.Header("d:$parts", dayLabel(parts, today, yesterday), 2)
            lastDay = parts
        }
        out += ConversationItem.Row(conversation)
    }
    return out
}

/** فهرست درختی: سال ← ماه ← روز، با هدر چسبان روز. */
fun treeItems(
    conversations: List<Conversation>,
    partsOf: (Long) -> DateParts,
    today: DateParts,
    yesterday: DateParts,
    expanded: Set<String>,
): List<ConversationItem> {
    val out = ArrayList<ConversationItem>(conversations.size + 24)
    val (pinned, rest) = conversations.partition { it.pinned }

    if (pinned.isNotEmpty()) {
        out += ConversationItem.Header("pinned", "پین‌شده", 0, pinned.size)
        pinned.forEach { out += ConversationItem.Row(it) }
    }

    val byYear = LinkedHashMap<Int, MutableList<Pair<Conversation, DateParts>>>()
    rest.forEach { conversation ->
        val parts = partsOf(conversation.date)
        byYear.getOrPut(parts.year) { mutableListOf() } += conversation to parts
    }

    byYear.forEach { (year, yearRows) ->
        val yearKey = "y$year"
        val yearOpen = expanded.contains(yearKey)
        out += ConversationItem.Header(
            key = yearKey,
            label = PhoneNumbers.toPersianDigits(year.toString()),
            level = 0,
            count = yearRows.size,
            expanded = yearOpen,
        )
        if (!yearOpen) return@forEach

        val byMonth = LinkedHashMap<Int, MutableList<Pair<Conversation, DateParts>>>()
        yearRows.forEach { row ->
            byMonth.getOrPut(row.second.month) { mutableListOf() } += row
        }

        byMonth.forEach { (month, monthRows) ->
            val monthKey = "m$year-$month"
            val monthOpen = expanded.contains(monthKey)
            out += ConversationItem.Header(
                key = monthKey,
                label = PersianDate.monthName(month) + " " + PhoneNumbers.toPersianDigits(year.toString()),
                level = 1,
                count = monthRows.size,
                expanded = monthOpen,
            )
            if (!monthOpen) return@forEach

            var lastDay: DateParts? = null
            monthRows.forEach { (conversation, parts) ->
                if (parts != lastDay) {
                    out += ConversationItem.Header(
                        key = "d:$parts",
                        label = dayLabel(parts, today, yesterday),
                        level = 2,
                    )
                    lastDay = parts
                }
                out += ConversationItem.Row(conversation)
            }
        }
    }
    return out
}

/**
 * کلیدهای سال/ماهِ جدیدترین گفتگو. همیشه باز نگه داشته می‌شوند تا گفتگوی تازه
 * داخل گروه بسته پنهان نشود.
 */
fun autoExpandKeys(conversations: List<Conversation>, partsOf: (Long) -> DateParts): Set<String> {
    val newest = conversations.maxByOrNull { it.date } ?: return emptySet()
    val parts = partsOf(newest.date)
    return setOf("y" + parts.year, "m" + parts.year + "-" + parts.month)
}
