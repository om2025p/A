package ir.netpulse.monitor.domain

private const val HOUR = 3_600_000L

object BudgetCalculator {

    fun budget(
        remainingBytes: Long,
        now: Long,
        planEndAt: Long,
        todayUsed: Long,
    ): BudgetPlan {
        val millisLeft = (planEndAt - now).coerceAtLeast(0L)
        val daysLeft = millisLeft.toDouble() / 86_400_000.0
        val hoursLeft = (millisLeft.toDouble() / HOUR).coerceAtLeast(1.0)
        val daily = (remainingBytes / daysLeft.coerceAtLeast(1.0 / 24.0)).toLong()
        val hourly = (remainingBytes / hoursLeft).toLong()
        val todayRemaining = (daily - todayUsed).coerceAtLeast(0L)
        val status = when {
            millisLeft <= 0 -> BudgetStatus.NO_PLAN
            todayUsed > daily -> BudgetStatus.OVER
            else -> BudgetStatus.OK
        }
        return BudgetPlan(daysLeft, daily, hourly, todayUsed, todayRemaining, status)
    }
}
