package ir.netpulse.monitor.domain

private const val HOUR = 3_600_000L

object AlertEngine {

    fun evaluate(
        planId: Long,
        totalBytes: Long,
        usedBytes: Long,
        now: Long,
        planEndAt: Long,
        todayUsed: Long,
        dailyAllowance: Long,
        anomalies: List<Anomaly>,
        dayKey: String,
    ): List<AlertMessage> {
        if (totalBytes <= 0) return emptyList()
        val ratio = usedBytes.toDouble() / totalBytes
        val out = mutableListOf<AlertMessage>()
        val thresholds = listOf(
            Triple(0.50, AlertKind.P50, "نیمی از بسته مصرف شد"),
            Triple(0.75, AlertKind.P75, "۷۵٪ بسته مصرف شد"),
            Triple(0.90, AlertKind.P90, "۹۰٪ بسته مصرف شد؛ مراقب باشید"),
            Triple(1.00, AlertKind.P100, "بسته تمام شد"),
        )
        for ((t, kind, text) in thresholds) {
            if (ratio >= t) {
                out += AlertMessage(
                    kind = kind,
                    level = if (t >= 0.9) "critical" else "warning",
                    message = "$text (${(t * 100).toInt()}٪)",
                    dedupeKey = "$planId:${kind.name}",
                )
            }
        }
        val hoursToEnd = (planEndAt - now) / HOUR.toDouble()
        if (hoursToEnd in 0.0..48.0) {
            out += AlertMessage(
                AlertKind.EXPIRY_SOON,
                "info",
                "کمتر از ۴۸ ساعت به پایان اعتبار بسته مانده",
                "$planId:EXPIRY_SOON:$dayKey",
            )
        }
        if (dailyAllowance > 0 && todayUsed > dailyAllowance) {
            out += AlertMessage(
                AlertKind.DAILY_QUOTA,
                "warning",
                "سهمیه امروز رد شد",
                "$planId:DAILY_QUOTA:$dayKey",
            )
        }
        val latest = anomalies.lastOrNull()
        if (latest != null) {
            out += AlertMessage(
                AlertKind.ANOMALY,
                "warning",
                "مصرف غیرعادی در ساعت ${(latest.hourStart / HOUR) % 24}:00",
                "$planId:ANOMALY:${latest.hourStart}",
            )
        }
        return out
    }
}
