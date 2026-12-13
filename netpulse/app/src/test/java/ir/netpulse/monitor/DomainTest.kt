package ir.netpulse.monitor

import ir.netpulse.monitor.domain.AlertEngine
import ir.netpulse.monitor.domain.AlertKind
import ir.netpulse.monitor.domain.Analytics
import ir.netpulse.monitor.domain.AnomalyDetector
import ir.netpulse.monitor.domain.BudgetCalculator
import ir.netpulse.monitor.domain.BudgetStatus
import ir.netpulse.monitor.domain.Forecaster
import ir.netpulse.monitor.domain.Format
import ir.netpulse.monitor.domain.Jalali
import ir.netpulse.monitor.domain.UsagePoint
import ir.netpulse.monitor.domain.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class DomainTest {

    private val hour = 3_600_000L
    private val gb = 1024L * 1024 * 1024
    private val mb = 1024L * 1024

    @Test
    fun `hourly buckets sum into aligned hours`() {
        val start = 1_700_000_000_000L / hour * hour
        val points = listOf(
            UsagePoint(start, 0, 10 * mb),
            UsagePoint(start, 1, 5 * mb),
            UsagePoint(start + hour, 0, 7 * mb),
        )
        val slots = Analytics.hourly(points, start, start + 3 * hour)
        assertEquals(3, slots.size)
        assertEquals(15 * mb, slots[0].bytes)
        assertEquals(7 * mb, slots[1].bytes)
        assertEquals(0L, slots[2].bytes)
    }

    @Test
    fun `daily series aggregates by local day`() {
        val zone = ZoneId.of("Asia/Tehran")
        val now = 1_700_000_000_000L
        val day = Analytics.startOfDay(now, zone)
        val points = listOf(
            UsagePoint(day, 0, 2 * mb),
            UsagePoint(day + 2 * hour, 0, 3 * mb),
            UsagePoint(day + 30 * hour, 1, 4 * mb),
        )
        val slots = Analytics.daily(points, day, day + 3 * 86_400_000L, zone)
        assertEquals(3, slots.size)
        assertEquals(5 * mb, slots[0].bytes)
        assertEquals(4 * mb, slots[1].bytes)
    }

    @Test
    fun `forecast flags exhaustion before plan end`() {
        val now = 1_700_000_000_000L
        val points = (0 until 24).map { UsagePoint(now - (it + 1) * hour, 0, 100 * mb) }
        val forecast = Forecaster.forecast(
            remainingBytes = 500 * mb,
            now = now,
            planEndAt = now + 10 * 86_400_000L,
            points = points,
        )
        assertEquals(Verdict.WILL_EXHAUST, forecast.verdict)
        assertNotNull(forecast.hoursToExhaust)
        assertTrue(forecast.hoursToExhaust!! < 10)
    }

    @Test
    fun `forecast is safe when remaining covers plan window`() {
        val now = 1_700_000_000_000L
        val points = (0 until 24).map { UsagePoint(now - (it + 1) * hour, 0, 10 * mb) }
        val forecast = Forecaster.forecast(
            remainingBytes = 10 * gb,
            now = now,
            planEndAt = now + 5 * 86_400_000L,
            points = points,
        )
        assertEquals(Verdict.SAFE, forecast.verdict)
    }

    @Test
    fun `forecast without samples reports no data`() {
        val forecast = Forecaster.forecast(1000, 1_700_000_000_000L, 1_700_100_000_000L, emptyList())
        assertEquals(Verdict.NO_DATA, forecast.verdict)
        assertNull(forecast.hoursToExhaust)
    }

    @Test
    fun `budget splits remaining bytes across remaining days`() {
        val now = 1_700_000_000_000L
        val plan = BudgetCalculator.budget(
            remainingBytes = 10 * gb,
            now = now,
            planEndAt = now + 10 * 86_400_000L,
            todayUsed = 0,
        )
        assertEquals(1 * gb, plan.dailyAllowance)
        assertEquals(BudgetStatus.OK, plan.status)
    }

    @Test
    fun `budget flags overspending today`() {
        val now = 1_700_000_000_000L
        val plan = BudgetCalculator.budget(
            remainingBytes = 1 * gb,
            now = now,
            planEndAt = now + 10 * 86_400_000L,
            todayUsed = 500 * mb,
        )
        assertEquals(BudgetStatus.OVER, plan.status)
        assertEquals(0L, plan.todayRemaining)
    }

    @Test
    fun `anomaly detector finds a spike above baseline`() {
        val now = 1_700_000_000_000L
        val baseline = (0 until 10).map { UsagePoint(now - (it + 2) * hour, 0, 1 * mb) }
        val spike = UsagePoint(now - hour, 0, 200 * mb)
        val found = AnomalyDetector.detect(baseline + spike)
        assertTrue(found.isNotEmpty())
        assertEquals(200 * mb, found.last().bytes)
    }

    @Test
    fun `alert engine triggers thresholds once per level`() {
        val now = 1_700_000_000_000L
        val alerts = AlertEngine.evaluate(
            planId = 1,
            totalBytes = 100 * gb,
            usedBytes = 95 * gb,
            now = now,
            planEndAt = now + 30 * 86_400_000L,
            todayUsed = 0,
            dailyAllowance = 3 * gb,
            anomalies = emptyList(),
            dayKey = "2026-01-01",
        )
        val kinds = alerts.map { it.kind }
        assertTrue(AlertKind.P50 in kinds)
        assertTrue(AlertKind.P75 in kinds)
        assertTrue(AlertKind.P90 in kinds)
        assertTrue(AlertKind.P100 !in kinds)
    }

    @Test
    fun `alert engine reports daily quota overflow`() {
        val now = 1_700_000_000_000L
        val alerts = AlertEngine.evaluate(
            planId = 2,
            totalBytes = 100 * gb,
            usedBytes = 1 * gb,
            now = now,
            planEndAt = now + 10 * 86_400_000L,
            todayUsed = 2 * gb,
            dailyAllowance = 1 * gb,
            anomalies = emptyList(),
            dayKey = "2026-01-02",
        )
        assertTrue(alerts.any { it.kind == AlertKind.DAILY_QUOTA })
    }

    @Test
    fun `persian formatting keeps thousands separators`() {
        assertEquals("۱٬۲۳۴", Format.fa(1234))
        assertEquals("۱٫۵ گیگابایت", Format.bytes((1.5 * gb).toLong()))
    }

    @Test
    fun `jalali conversion matches known date`() {
        val date = Jalali.of(2026, 3, 21)
        assertEquals(1405, date.year)
        assertEquals(1, date.month)
        assertEquals(1, date.day)
    }
}
