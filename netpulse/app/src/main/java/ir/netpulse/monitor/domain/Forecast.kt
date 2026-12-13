package ir.netpulse.monitor.domain

private const val HOUR = 3_600_000L

object Forecaster {

    fun forecast(
        remainingBytes: Long,
        now: Long,
        planEndAt: Long,
        points: List<UsagePoint>,
        windowHours: Int = 24,
    ): Forecast {
        val from = now - windowHours * HOUR
        val recent = points.filter { it.hourStart in from until now }
        val daysLeft = ((planEndAt - now).toDouble() / 86_400_000.0).coerceAtLeast(0.0)

        if (recent.isEmpty()) {
            return Forecast(0.0, null, null, daysLeft, Verdict.NO_DATA, 0)
        }

        val burnPerHour = recent.sumOf { it.bytes }.toDouble() / windowHours
        if (burnPerHour <= 0.0) {
            return Forecast(0.0, null, null, daysLeft, Verdict.SAFE, windowHours)
        }

        val hoursToExhaust = remainingBytes / burnPerHour
        val exhaustAt = now + (hoursToExhaust * HOUR).toLong()
        val hoursLeftInPlan = daysLeft * 24
        val verdict = when {
            hoursToExhaust >= hoursLeftInPlan -> Verdict.SAFE
            hoursToExhaust >= hoursLeftInPlan * 0.8 -> Verdict.TIGHT
            else -> Verdict.WILL_EXHAUST
        }
        return Forecast(burnPerHour, hoursToExhaust, exhaustAt, daysLeft, verdict, windowHours)
    }
}
