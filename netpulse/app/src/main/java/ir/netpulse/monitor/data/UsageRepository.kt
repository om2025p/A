package ir.netpulse.monitor.data

import android.content.Context
import ir.netpulse.monitor.domain.AlertEngine
import ir.netpulse.monitor.domain.Analytics
import ir.netpulse.monitor.domain.AnomalyDetector
import ir.netpulse.monitor.domain.BudgetCalculator
import ir.netpulse.monitor.domain.UsagePoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.ZoneId

data class SampleOutcome(
    val planId: Long,
    val mobileBytes: Long,
    val wifiBytes: Long,
    val alertsAdded: Int,
    val hasAccess: Boolean,
    val source: String,
)

class UsageRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val source: UsageSource,
    private val prefs: Prefs,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {

    fun activePlanFlow(): Flow<List<Plan>> = db.plans().activePlans()

    suspend fun activePlan(): Plan? = db.plans().activePlans().first().firstOrNull()

    fun planFlow(id: Long): Flow<List<Plan>> = db.plans().all()

    fun alerts(planId: Long): Flow<List<AlertRecord>> = db.alerts().byPlan(planId)

    fun recentAlerts(): Flow<List<AlertRecord>> = db.alerts().recent()

    suspend fun points(planId: Long, from: Long, to: Long): List<UsagePoint> =
        db.usage().buckets(planId, from, to).map { UsagePoint(it.hourStart, it.network, it.bytes) }

    fun pointsFlow(planId: Long, from: Long, to: Long): Flow<List<UsagePoint>> =
        db.usage().bucketsFlow(planId, from, to).map { list ->
            list.map { UsagePoint(it.hourStart, it.network, it.bytes) }
        }

    private val appResolver by lazy { AppResolver(context) }

    suspend fun appSlices(planId: Long, from: Long, to: Long) =
        Analytics.apps(
            db.appUsage().range(planId, from, to).map {
                ir.netpulse.monitor.domain.AppSlice(
                    it.packageName,
                    appResolver.displayLabel(it.packageName, it.label),
                    it.bytes,
                )
            },
        )

    suspend fun sampleAll(now: Long = System.currentTimeMillis()): List<SampleOutcome> {
        val plans = db.plans().activePlans().first().filter { it.active }
        return plans.map { samplePlan(it, now) }
    }

    suspend fun samplePlan(plan: Plan, now: Long = System.currentTimeMillis()): SampleOutcome {
        var mobile = 0L
        var wifi = 0L
        val access = source.hasUsageAccess()
        val networks = buildList {
            if (plan.trackMobile) add(NetType.MOBILE)
            if (plan.trackWifi) add(NetType.WIFI)
        }
        for (net in networks) {
            val last = prefs.lastSample(plan.id, net.roomId)
            val from = maxOf(plan.startAt, if (last > 0) last - 3_600_000L else plan.startAt)
            if (from >= now) continue
            val bytes = if (access) {
                val buckets = source.deviceBuckets(net, from, now)
                for (b in buckets) {
                    val hour = Analytics.alignHour(b.startMs)
                    db.usage().upsertBucket(plan.id, hour, net.roomId, b.bytes, "networkstats", now)
                }
                val apps = source.appBuckets(net, from, now)
                for (a in apps) {
                    val hour = Analytics.alignHour(a.startMs)
                    db.appUsage().upsert(plan.id, hour, net.roomId, a.packageName, a.label, a.bytes, now)
                }
                buckets.sumOf { it.bytes }
            } else {
                val cumulative = source.cumulativeTotals()[net] ?: 0L
                val previous = prefs.lastCumulative(plan.id, net.roomId)
                prefs.setCumulative(plan.id, net.roomId, cumulative)
                val delta = if (previous >= 0 && cumulative >= previous) cumulative - previous else 0L
                if (delta > 0) {
                    db.usage().addBucketDelta(plan.id, Analytics.alignHour(now), net.roomId, delta, "trafficstats", now)
                }
                delta
            }
            if (net == NetType.MOBILE) mobile += bytes else wifi += bytes
            prefs.setLastSample(plan.id, net.roomId, now)
        }
        prefs.lastSampleAt = now

        val used = db.usage().totalBytes(plan.id, NET_MOBILE) + db.usage().totalBytes(plan.id, NET_WIFI)
        val startOfToday = Analytics.startOfDay(now, zone)
        val todayUsed = db.usage().buckets(plan.id, startOfToday, now).sumOf { it.bytes }
        val allPoints = points(plan.id, plan.startAt, now)
        val budget = BudgetCalculator.budget(
            remainingBytes = (plan.totalBytes - used).coerceAtLeast(0),
            now = now,
            planEndAt = plan.endAt,
            todayUsed = todayUsed,
        )
        val anomalies = AnomalyDetector.detect(allPoints)
        val dayKey = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toString()
        val messages = AlertEngine.evaluate(
            planId = plan.id,
            totalBytes = plan.totalBytes,
            usedBytes = used,
            now = now,
            planEndAt = plan.endAt,
            todayUsed = todayUsed,
            dailyAllowance = budget.dailyAllowance,
            anomalies = anomalies,
            dayKey = dayKey,
        )
        var added = 0
        for (m in messages) {
            val id = db.alerts().insert(
                AlertRecord(
                    planId = plan.id,
                    kind = m.kind.name,
                    dedupeKey = m.dedupeKey,
                    ts = now,
                    message = m.message,
                    level = m.level,
                ),
            )
            if (id > 0) {
                added++
                ir.netpulse.monitor.work.Notifier.notify(context, m.message, m.level, id.toInt())
            }
        }
        return SampleOutcome(plan.id, mobile, wifi, added, access, if (access) "networkstats" else "trafficstats")
    }
}
