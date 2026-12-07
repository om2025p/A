package ir.imana.messenger.outbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SendPolicyTest {

    private fun allowed(result: SendPolicy.Decision): List<String> {
        assertTrue("انتظار مجاز بودن داشتیم اما رد شد: $result", result is SendPolicy.Decision.Allowed)
        return (result as SendPolicy.Decision.Allowed).recipients
    }

    private fun rejected(result: SendPolicy.Decision): String {
        assertTrue("انتظار رد شدن داشتیم اما مجاز شد: $result", result is SendPolicy.Decision.Rejected)
        return (result as SendPolicy.Decision.Rejected).reason
    }

    @Test
    fun singleRecipientIsAllowed() {
        val result = SendPolicy.evaluate(listOf("09121234567"), allowMultiple = false)
        assertEquals(listOf("09121234567"), allowed(result))
    }

    @Test
    fun multipleRecipientsAreRejectedWithoutExplicitConsent() {
        val result = SendPolicy.evaluate(
            listOf("09121234567", "09351112233"),
            allowMultiple = false,
        )
        rejected(result)
    }

    @Test
    fun multipleRecipientsAreAllowedWithExplicitConsent() {
        val result = SendPolicy.evaluate(
            listOf("09121234567", "09351112233"),
            allowMultiple = true,
        )
        assertEquals(2, allowed(result).size)
    }

    @Test
    fun duplicateRecipientsCollapseToOne() {
        val result = SendPolicy.evaluate(
            listOf("09121234567", "+989121234567", "0912 123 4567"),
            allowMultiple = false,
        )
        assertEquals(listOf("09121234567"), allowed(result))
    }

    @Test
    fun emptyListIsRejected() {
        rejected(SendPolicy.evaluate(emptyList(), allowMultiple = true))
    }

    @Test
    fun blankStringsAreRejected() {
        rejected(SendPolicy.evaluate(listOf("   ", ""), allowMultiple = true))
    }

    @Test
    fun invalidNumberIsRejected() {
        val reason = rejected(SendPolicy.evaluate(listOf("سلام"), allowMultiple = false))
        assertTrue(reason.contains("نامعتبر"))
    }

    @Test
    fun tooManyRecipientsAreRejected() {
        val many = (1..(SendPolicy.MAX_RECIPIENTS + 1)).map { "0912000%04d".format(it) }
        rejected(SendPolicy.evaluate(many, allowMultiple = true))
    }

    @Test
    fun compositeAddressIsDetected() {
        assertTrue(SendPolicy.isCompositeAddress("09121234567,09351112233"))
        assertTrue(SendPolicy.isCompositeAddress("09121234567;09351112233"))
        assertFalse(SendPolicy.isCompositeAddress("09121234567"))
    }

    @Test
    fun persianDigitsAreNormalized() {
        val result = SendPolicy.evaluate(listOf("۰۹۱۲۱۲۳۴۵۶۷"), allowMultiple = false)
        assertEquals(listOf("09121234567"), allowed(result))
    }
}
