package ir.imana.messenger.popup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PopupPolicyTest {

    @Test
    fun `without global switch nothing is shown`() {
        assertFalse(PopupPolicy.isWanted(globalEnabled = false, contactEnabled = true))
        assertFalse(PopupPolicy.canOverlay(false, true, permission = true))
    }

    @Test
    fun `contact must be enabled even when global is on`() {
        assertFalse(PopupPolicy.isWanted(globalEnabled = true, contactEnabled = false))
        assertTrue(PopupPolicy.isWanted(globalEnabled = true, contactEnabled = true))
    }

    @Test
    fun `an open chat needs no popup`() {
        assertFalse(PopupPolicy.shouldNotify(globalEnabled = true, contactEnabled = true, chatOpen = true))
        assertTrue(PopupPolicy.shouldNotify(globalEnabled = true, contactEnabled = true, chatOpen = false))
        assertFalse(PopupPolicy.shouldNotify(globalEnabled = false, contactEnabled = true, chatOpen = false))
    }

    @Test
    fun `overlay needs the draw over apps permission`() {
        assertFalse(PopupPolicy.canOverlay(true, true, permission = false))
        assertTrue(PopupPolicy.canOverlay(true, true, permission = true))
    }
}

class PopupTimerTest {

    @Test
    fun `counts down to zero then finishes`() {
        val timer = PopupTimer(3)
        assertEquals(3, timer.remaining)
        assertEquals(2, timer.tick())
        assertEquals(1, timer.tick())
        assertEquals(0, timer.tick())
        assertTrue(timer.finished)
        assertEquals(0, timer.tick())
    }

    @Test
    fun `paused timer does not lose seconds`() {
        val timer = PopupTimer(30)
        timer.pause(true)
        repeat(5) { timer.tick() }
        assertEquals(30, timer.remaining)
        assertFalse(timer.finished)
        timer.pause(false)
        assertEquals(29, timer.tick())
    }

    @Test
    fun `manual mode never closes itself`() {
        val timer = PopupTimer(0)
        assertTrue(timer.manual)
        repeat(100) { timer.tick() }
        assertEquals(0, timer.remaining)
        assertFalse(timer.finished)
        assertEquals(0f, timer.fraction())
    }

    @Test
    fun `fraction follows remaining time`() {
        val timer = PopupTimer(4)
        assertEquals(1f, timer.fraction())
        timer.tick()
        assertEquals(0.75f, timer.fraction())
        timer.tick()
        assertEquals(0.5f, timer.fraction())
    }

    @Test
    fun `negative value is treated as manual`() {
        assertTrue(PopupTimer(-5).manual)
    }
}
