package ir.imana.messenger.outbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatSessionTest {

    @Test
    fun singleSessionAllowsOnlyItsOwnContact() {
        val session = ChatSession.single(7L, "09121234567")
        assertNotNull(session)
        val decision = session!!.validate(listOf("09121234567"))
        assertTrue(decision is SendPolicy.Decision.Allowed)
    }

    @Test
    fun singleSessionRejectsSecondRecipient() {
        val session = ChatSession.single(7L, "09121234567")!!
        val decision = session.validate(listOf("09121234567", "09351112233"))
        assertTrue(decision is SendPolicy.Decision.Rejected)
    }

    @Test
    fun singleSessionRejectsAnotherContact() {
        val session = ChatSession.single(7L, "09121234567")!!
        val decision = session.validate(listOf("09351112233"))
        assertTrue(decision is SendPolicy.Decision.Rejected)
    }

    @Test
    fun singleSessionNormalizesEquivalentFormats() {
        val session = ChatSession.single(7L, "+989121234567")!!
        val decision = session.validate(listOf("۰۹۱۲۱۲۳۴۵۶۷"))
        assertEquals(
            listOf("09121234567"),
            (decision as SendPolicy.Decision.Allowed).recipients,
        )
    }

    @Test
    fun groupSessionAllowsItsMembers() {
        val session = ChatSession.group(0L, listOf("09121234567", "09351112233"))!!
        val decision = session.validate(listOf("09121234567", "09351112233"))
        assertEquals(2, (decision as SendPolicy.Decision.Allowed).recipients.size)
    }

    @Test
    fun groupSessionRejectsOutsider() {
        val session = ChatSession.group(0L, listOf("09121234567", "09351112233"))!!
        val decision = session.validate(listOf("09121234567", "09190000000"))
        assertTrue(decision is SendPolicy.Decision.Rejected)
    }

    @Test
    fun compositeAddressCannotOpenIsolatedSession() {
        assertNull(ChatSession.single(1L, "09121234567,09351112233"))
    }

    @Test
    fun blankAddressCannotOpenIsolatedSession() {
        assertNull(ChatSession.single(1L, "   "))
    }

    @Test
    fun sessionKnowsItIsSingle() {
        assertTrue(ChatSession.single(1L, "09121234567")!!.isSingle)
        assertEquals(
            false,
            ChatSession.group(0L, listOf("09121234567", "09351112233"))!!.isSingle,
        )
    }
}
