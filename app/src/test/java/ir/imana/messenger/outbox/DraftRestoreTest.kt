package ir.imana.messenger.outbox

import org.junit.Assert.assertEquals
import org.junit.Test

class DraftRestoreTest {

    @Test
    fun `an empty composer takes the restored text as is`() {
        assertEquals("سلام", DraftRestore.merge("", "سلام"))
    }

    @Test
    fun `text typed since the send is kept and the restored text follows`() {
        assertEquals("خط اول\nسلام", DraftRestore.merge("خط اول", "سلام"))
    }

    @Test
    fun `nothing restored leaves the composer alone`() {
        assertEquals("خط اول", DraftRestore.merge("خط اول", ""))
    }
}
