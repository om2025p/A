package ir.imana.messenger.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogTest {

    private class Boom(message: String) : RuntimeException(message)

    @Test
    fun `format keeps class message and stack`() {
        val text = CrashLog.format(Boom("پاپ‌آپ نشد"))
        assertTrue(text.startsWith("ir.imana.messenger.util.CrashLogTest\$Boom"))
        assertTrue(text.contains("پاپ‌آپ نشد"))
        assertTrue(text.contains("at "))
    }

    @Test
    fun `format walks the cause chain`() {
        val error = IllegalStateException("بیرونی", Boom("درونی"))
        val text = CrashLog.format(error)
        assertTrue(text.contains("Caused by"))
        assertTrue(text.contains("درونی"))
    }

    @Test
    fun `format survives null message`() {
        val text = CrashLog.format(RuntimeException())
        assertFalse(text.isBlank())
    }

    @Test
    fun `trim keeps the newest tail`() {
        val trimmed = CrashLog.trimToLast("الف".repeat(50) + "آخر", max = 10)
        assertEquals(10, trimmed.length)
        assertTrue(trimmed.endsWith("آخر"))
    }

    @Test
    fun `short text is untouched`() {
        assertEquals("كوتاه", CrashLog.trimToLast("كوتاه", max = 100))
    }
}
