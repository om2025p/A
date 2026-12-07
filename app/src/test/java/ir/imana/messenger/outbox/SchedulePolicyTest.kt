package ir.imana.messenger.outbox

import org.junit.Assert.assertTrue
import org.junit.Test

class SchedulePolicyTest {

    private val now = 1_700_000_000_000L

    @Test
    fun futureTimeIsAccepted() {
        val result = SchedulePolicy.validate(now + 60_000L, now)
        assertTrue(result is SchedulePolicy.Result.Ok)
    }

    @Test
    fun pastTimeIsRejected() {
        val result = SchedulePolicy.validate(now - 60_000L, now)
        assertTrue(result is SchedulePolicy.Result.Rejected)
    }

    @Test
    fun tooCloseTimeIsRejected() {
        val result = SchedulePolicy.validate(now + 1_000L, now)
        assertTrue(result is SchedulePolicy.Result.Rejected)
    }

    @Test
    fun timeBeyondOneYearIsRejected() {
        val result = SchedulePolicy.validate(now + 400L * 24 * 60 * 60 * 1000, now)
        assertTrue(result is SchedulePolicy.Result.Rejected)
    }

    @Test
    fun oneHourLaterIsAccepted() {
        val result = SchedulePolicy.validate(now + 60L * 60 * 1000, now)
        assertTrue(result is SchedulePolicy.Result.Ok)
    }
}
