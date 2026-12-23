package ir.imana.messenger.ui

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ActiveChatTest {

    @Before
    fun setUp() = ActiveChat.reset()

    @After
    fun tearDown() = ActiveChat.reset()

    @Test
    fun `the open chat matches its thread`() {
        ActiveChat.enter(7L, "09123456789")

        assertTrue(ActiveChat.isShowing(7L, "09123456789"))
    }

    @Test
    fun `another contact is not suppressed`() {
        ActiveChat.enter(7L, "09123456789")

        assertFalse(ActiveChat.isShowing(8L, "09120000000"))
    }

    @Test
    fun `background chat stops suppressing`() {
        ActiveChat.enter(7L, "09123456789")
        ActiveChat.setVisible(false)

        assertFalse(ActiveChat.isShowing(7L, "09123456789"))

        ActiveChat.setVisible(true)
        assertTrue(ActiveChat.isShowing(7L, "09123456789"))
    }

    @Test
    fun `leaving the chat clears it`() {
        ActiveChat.enter(7L, "09123456789")
        ActiveChat.leave(7L, "09123456789")

        assertFalse(ActiveChat.isShowing(7L, "09123456789"))
    }

    @Test
    fun `a new chat without thread id matches by number`() {
        ActiveChat.enter(0L, "۰۹۱۲۳۴۵۶۷۸۹")

        assertTrue(ActiveChat.isShowing(0L, "09123456789"))
    }
}
