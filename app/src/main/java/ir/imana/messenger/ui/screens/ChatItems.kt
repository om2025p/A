package ir.imana.messenger.ui.screens

import ir.imana.messenger.data.model.Message

sealed interface ChatItem {
    data class Day(val label: String) : ChatItem
    data class Msg(val message: Message) : ChatItem
}

/**
 * لیست نمایش گفتگو را می‌سازد.
 *
 * ورودی باید زمانی (قدیمی → جدید) باشد. خروجی برعکس است تا با `reverseLayout`
 * آخرین پیام در پایین صفحه و اولین آیتم ایندکس صفر باشد.
 */
fun buildChatItems(
    messages: List<Message>,
    dayLabel: (Long) -> String,
): List<ChatItem> {
    val ordered = messages.sortedBy { it.date }
    val flat = ArrayList<ChatItem>(ordered.size + 8)
    var lastDay: String? = null
    ordered.forEach { message ->
        val day = dayLabel(message.date)
        if (day != lastDay) {
            flat.add(ChatItem.Day(day))
            lastDay = day
        }
        flat.add(ChatItem.Msg(message))
    }
    return flat.asReversed()
}
