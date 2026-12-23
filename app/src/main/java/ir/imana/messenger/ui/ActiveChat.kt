package ir.imana.messenger.ui

import ir.imana.messenger.util.PhoneNumbers

/**
 * کدام گفتگو همین حالا روی صفحه است.
 *
 * پاپ‌آپ و اعلانِ همان مخاطب لازم نیست، چون پیام جلوی چشم کاربر است.
 * [visible] با ON_START/ON_STOP عوض می‌شود تا وقتی برنامه در پس‌زمینه یا
 * صفحه قفل است، رفتار قبلی برگردد.
 */
object ActiveChat {

    @Volatile
    private var threadId: Long = 0L

    @Volatile
    private var address: String = ""

    @Volatile
    private var visible: Boolean = false

    fun enter(threadId: Long, address: String) {
        this.threadId = threadId
        this.address = address
        visible = true
    }

    fun setVisible(value: Boolean) {
        visible = value
    }

    fun leave(threadId: Long, address: String) {
        if (this.threadId != threadId) return
        if (this.address.isNotEmpty() && !PhoneNumbers.sameNumber(this.address, address)) return
        this.threadId = 0L
        this.address = ""
        visible = false
    }

    /** همان گفتگو باز و در پیش‌زمینه است؟ */
    fun isShowing(threadId: Long, address: String): Boolean {
        if (!visible) return false
        if (threadId > 0 && threadId == this.threadId) return true
        return this.address.isNotEmpty() && PhoneNumbers.sameNumber(this.address, address)
    }

    fun reset() {
        threadId = 0L
        address = ""
        visible = false
    }
}
