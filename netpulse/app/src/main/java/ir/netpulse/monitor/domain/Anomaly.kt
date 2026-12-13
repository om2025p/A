package ir.netpulse.monitor.domain

import kotlin.math.abs
import kotlin.math.sqrt

object AnomalyDetector {

    fun detect(
        points: List<UsagePoint>,
        minBytes: Long = 20L * 1024 * 1024,
        zThreshold: Double = 3.0,
        baselineHours: Int = 24,
    ): List<Anomaly> {
        val hourly = points.groupBy { it.hourStart }
            .map { (hour, list) -> hour to list.sumOf { it.bytes } }
            .sortedBy { it.first }
        if (hourly.size < 5) return emptyList()

        val result = mutableListOf<Anomaly>()
        for (i in hourly.indices) {
            val window = hourly.subList(maxOf(0, i - baselineHours), i)
            if (window.size < 4) continue
            val values = window.map { it.second.toDouble() }
            val mean = values.average()
            val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
            val sd = sqrt(variance)
            val current = hourly[i].second
            if (current < minBytes) continue
            val z = if (sd > 1.0) (current - mean) / sd else if (current > mean * 2) 99.0 else 0.0
            if (z >= zThreshold && current > mean) {
                result += Anomaly(hourly[i].first, current, mean, z)
            }
        }
        return result
    }
}
