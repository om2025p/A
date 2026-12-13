package ir.netpulse.monitor.domain

data class UsagePoint(val hourStart: Long, val network: Int, val bytes: Long)

data class Slot(val start: Long, val label: String, val bytes: Long)

enum class Verdict { NO_DATA, SAFE, TIGHT, WILL_EXHAUST }

data class Forecast(
    val burnBytesPerHour: Double,
    val hoursToExhaust: Double?,
    val exhaustAt: Long?,
    val daysLeftInPlan: Double,
    val verdict: Verdict,
    val sampleHours: Int,
)

enum class BudgetStatus { OK, OVER, NO_PLAN }

data class BudgetPlan(
    val daysLeft: Double,
    val dailyAllowance: Long,
    val hourlyAllowance: Long,
    val todayUsed: Long,
    val todayRemaining: Long,
    val status: BudgetStatus,
)

data class Anomaly(val hourStart: Long, val bytes: Long, val mean: Double, val zScore: Double)

enum class AlertKind { P50, P75, P90, P100, ANOMALY, EXPIRY_SOON, DAILY_QUOTA }

data class AlertMessage(
    val kind: AlertKind,
    val level: String,
    val message: String,
    val dedupeKey: String,
)

data class AppSlice(val packageName: String, val label: String, val bytes: Long)
