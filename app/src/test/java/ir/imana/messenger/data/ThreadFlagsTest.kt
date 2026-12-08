package ir.imana.messenger.data

import ir.imana.messenger.data.db.ThreadFlag
import ir.imana.messenger.data.db.withArchive
import ir.imana.messenger.data.db.withMute
import ir.imana.messenger.data.db.withPin
import ir.imana.messenger.data.db.withPopup
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadFlagsTest {

    @Test
    fun `pinning keeps the popup flag`() {
        val saved = ThreadFlag(threadId = 7L, popup = true)
        val updated = saved.withPin(7L, true)

        assertTrue(updated.pinned)
        assertTrue("سنجاق نباید پاپ‌آپ را خاموش کند", updated.popup)
    }

    @Test
    fun `archiving keeps pin and popup`() {
        val saved = ThreadFlag(threadId = 7L, pinned = true, popup = true)
        val updated = saved.withArchive(7L, true)

        assertTrue(updated.archived)
        assertTrue(updated.pinned)
        assertTrue(updated.popup)
    }

    @Test
    fun `popup toggle keeps pin and archive`() {
        val saved = ThreadFlag(threadId = 7L, pinned = true, archived = true)
        val updated = saved.withPopup(7L, true)

        assertTrue(updated.popup)
        assertTrue(updated.pinned)
        assertTrue(updated.archived)
    }

    @Test
    fun `mute toggle keeps everything else`() {
        val saved = ThreadFlag(threadId = 7L, pinned = true, popup = true)
        val updated = saved.withMute(7L, true)

        assertTrue(updated.muted)
        assertTrue(updated.pinned)
        assertTrue(updated.popup)
    }

    @Test
    fun `missing flag starts from defaults`() {
        val created = null.withPin(9L, true)

        assertTrue(created.pinned)
        assertFalse(created.archived)
        assertFalse(created.muted)
        assertFalse(created.popup)
    }
}
