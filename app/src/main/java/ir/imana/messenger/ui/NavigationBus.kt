package ir.imana.messenger.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class ChatTarget(
    val threadId: Long,
    val address: String,
    val body: String? = null,
)

/**
 * پل بین Intentهای بیرونی (اعلان، sms:، ارسال از اپ دیگر) و ناوبری Compose.
 * چون MainActivity با singleTop اجرا می‌شود، onNewIntent باید مسیر را عوض کند.
 */
object NavigationBus {

    private val _pending = MutableStateFlow<ChatTarget?>(null)
    val pending: StateFlow<ChatTarget?> = _pending

    fun openChat(threadId: Long, address: String, body: String? = null) {
        _pending.value = ChatTarget(threadId, address, body)
    }

    fun consume() {
        _pending.value = null
    }
}
