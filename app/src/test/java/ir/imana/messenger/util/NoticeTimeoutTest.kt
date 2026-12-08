package ir.imana.messenger.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeTimeoutTest {

    @Test
    fun `zero means persistent`() {
        assertEquals("پایدار (دستی)", NoticeTimeout.label(0))
        assertEquals(0L, NoticeTimeout.timeoutMillis(0))
    }

    @Test
    fun `seconds become millis`() {
        assertEquals(15_000L, NoticeTimeout.timeoutMillis(15))
    }

    @Test
    fun `values are clamped`() {
        assertEquals(0, NoticeTimeout.sanitize(-5))
        assertEquals(3600, NoticeTimeout.sanitize(99_999))
    }

    @Test
    fun `custom detection`() {
        assertFalse(NoticeTimeout.isCustom(15))
        assertTrue(NoticeTimeout.isCustom(7))
    }

    @Test
    fun `persian label`() {
        assertEquals("۳۰ ثانیه", NoticeTimeout.label(30))
    }
}
