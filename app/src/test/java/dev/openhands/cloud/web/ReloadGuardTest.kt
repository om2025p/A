package dev.openhands.cloud.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReloadGuardTest {
    private var now = 100_000L

    private fun guard() = ReloadGuard(clock = { now })

    @Test
    fun automaticRetriesAreBoundedAndSpaced() {
        val guard = guard()
        assertTrue(guard.canAutoRetry())
        guard.recordAutoAttempt()
        assertFalse(guard.canAutoRetry())
        now += 4_000L
        assertTrue(guard.canAutoRetry())
        guard.recordAutoAttempt()
        now += 4_000L
        guard.recordAutoAttempt()
        assertFalse(guard.canAutoRetry())
        now += 10 * 60_000L
        assertTrue(guard.canAutoRetry())
    }

    @Test
    fun backoffGrowsAndIsCapped() {
        val guard = guard()
        assertEquals(2_000L, guard.nextAutoDelayMs())
        guard.recordAutoAttempt()
        assertEquals(4_000L, guard.nextAutoDelayMs())
        guard.recordAutoAttempt()
        assertEquals(8_000L, guard.nextAutoDelayMs())
        guard.recordAutoAttempt()
        guard.recordAutoAttempt()
        guard.recordAutoAttempt()
        assertEquals(60_000L, guard.nextAutoDelayMs())
    }

    @Test
    fun manualLoopNeedsFiveAttemptsInOneMinute() {
        val guard = guard()
        repeat(4) { guard.recordManualAttempt() }
        assertFalse(guard.isManualLooping())
        guard.recordManualAttempt()
        assertTrue(guard.isManualLooping())
        now += 61_000L
        assertFalse(guard.isManualLooping())
    }

    @Test
    fun resetClearsAutomaticBudget() {
        val guard = guard()
        guard.recordAutoAttempt()
        guard.recordAutoAttempt()
        guard.recordAutoAttempt()
        assertFalse(guard.canAutoRetry())
        guard.reset()
        assertTrue(guard.canAutoRetry())
    }
}
