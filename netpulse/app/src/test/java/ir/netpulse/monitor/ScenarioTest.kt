package ir.netpulse.monitor

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.netpulse.monitor.data.AppDatabase
import ir.netpulse.monitor.data.FakeUsageSource
import ir.netpulse.monitor.data.NET_MOBILE
import ir.netpulse.monitor.data.NET_WIFI
import ir.netpulse.monitor.data.NetType
import ir.netpulse.monitor.data.Plan
import ir.netpulse.monitor.data.Prefs
import ir.netpulse.monitor.data.RawBucket
import ir.netpulse.monitor.data.UsageRepository
import ir.netpulse.monitor.domain.Analytics
import ir.netpulse.monitor.domain.BudgetCalculator
import ir.netpulse.monitor.domain.Forecaster
import ir.netpulse.monitor.domain.Verdict
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId

/**
 * سناریوهای قرارداد: از شروع بسته تا اتمام، با داده آزمایشی و پایگاه داده واقعی.
 * هر سناریو مستقل است و از همان مسیر کد برنامه استفاده می‌کند.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ScenarioTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var prefs: Prefs
    private val mb = 1024L * 1024
    private val gb = 1024L * mb
    private val hour = 3_600_000L
    private val zone: ZoneId = ZoneId.of("Asia/Tehran")
    private val now = 1_770_000_000_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        prefs = Prefs(context)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun plan(totalGb: Long = 100, days: Int = 30): Plan {
        val p = Plan(
            name = "بسته ۱۰۰ گیگ",
            totalBytes = totalGb * gb,
            startAt = now,
            endAt = now + days * 86_400_000L,
            trackMobile = true,
            trackWifi = true,
        )
        return p.copy(id = db.plans().insert(p))
    }

    private fun source(bytes: Long, at: Long = now + hour): FakeUsageSource = FakeUsageSource(
        device = mapOf(NetType.MOBILE to listOf(RawBucket(at, at + hour, bytes))),
    )

    @Test
    fun `scenario 1 - new 100GB plan starts at zero`() = runTest {
        val p = plan()
        assertEquals(0L, db.usage().totalBytes(p.id, NET_MOBILE))
        val forecast = Forecaster.forecast(p.totalBytes, now, p.endAt, emptyList())
        assertEquals(Verdict.NO_DATA, forecast.verdict)
    }

    @Test
    fun `scenario 2 - one gigabyte of usage is recorded exactly`() = runTest {
        val p = plan()
        val repo = UsageRepository(context, db, source(1 * gb), prefs, zone)
        repo.samplePlan(p, now + 2 * hour)
        assertEquals(1 * gb, db.usage().totalBytes(p.id, NET_MOBILE))
    }

    @Test
    fun `scenario 3 - 50 percent raises first threshold only`() = runTest {
        val p = plan()
        val repo = UsageRepository(context, db, source(50 * gb), prefs, zone)
        val outcome = repo.samplePlan(p, now + 2 * hour)
        val kinds = db.alerts().byPlan(p.id).first().map { it.kind }
        assertTrue("P50" in kinds)
        assertTrue("P75" !in kinds)
        assertTrue(outcome.alertsAdded >= 1)
    }

    @Test
    fun `scenario 4 - 90 percent marks the plan as near exhaustion`() = runTest {
        val p = plan()
        val repo = UsageRepository(context, db, source(90 * gb), prefs, zone)
        repo.samplePlan(p, now + 2 * hour)
        val kinds = db.alerts().byPlan(p.id).first().map { it.kind }
        assertTrue("P90" in kinds)
        val remaining = p.totalBytes - 90 * gb
        assertEquals(10 * gb, remaining)
    }

    @Test
    fun `scenario 5 - full consumption triggers critical alert`() = runTest {
        val p = plan()
        val repo = UsageRepository(context, db, source(100 * gb), prefs, zone)
        repo.samplePlan(p, now + 2 * hour)
        val alerts = db.alerts().byPlan(p.id).first()
        assertTrue(alerts.any { it.kind == "P100" && it.level == "critical" })
        assertEquals(0L, (p.totalBytes - 100 * gb).coerceAtLeast(0))
    }

    @Test
    fun `scenario 6 - day and week aggregation splits correctly`() = runTest {
        val p = plan()
        val day1 = Analytics.startOfDay(now, zone)
        val day2 = Analytics.nextDay(day1, zone)
        val points = listOf(
            ir.netpulse.monitor.domain.UsagePoint(day1 + hour, 0, 2 * gb),
            ir.netpulse.monitor.domain.UsagePoint(day2 + hour, 0, 3 * gb),
        )
        val daily = Analytics.daily(points, day1, day2 + 86_400_000L, zone)
        assertEquals(2, daily.size)
        assertEquals(2 * gb, daily[0].bytes)
        assertEquals(3 * gb, daily[1].bytes)
        val weekly = Analytics.weekly(points, day1, day2 + 86_400_000L, zone)
        assertEquals(5 * gb, weekly.first().bytes)
    }

    @Test
    fun `scenario 7 - process death keeps stored history`() = runTest {
        val p = plan()
        UsageRepository(context, db, source(4 * gb), prefs, zone).samplePlan(p, now + 2 * hour)
        val stored = db.usage().buckets(p.id, p.startAt, now + 10 * hour)
        assertEquals(1, stored.size)
        assertEquals(4 * gb, stored.first().bytes)
    }

    @Test
    fun `scenario 8 - restart resumes without duplicating data`() = runTest {
        val p = plan()
        val first = source(2 * gb, now + hour)
        UsageRepository(context, db, first, prefs, zone).samplePlan(p, now + 2 * hour)
        val restarted = UsageRepository(context, db, source(2 * gb, now + hour), prefs, zone)
        restarted.samplePlan(p, now + 2 * hour + 5_000)
        assertEquals(2 * gb, db.usage().totalBytes(p.id, NET_MOBILE))
    }

    @Test
    fun `scenario 9 - network switch records wifi separately`() = runTest {
        val p = plan()
        val mobile = FakeUsageSource(
            device = mapOf(NetType.MOBILE to listOf(RawBucket(now + hour, now + 2 * hour, 1 * gb))),
        )
        UsageRepository(context, db, mobile, prefs, zone).samplePlan(p, now + 2 * hour)
        val wifi = FakeUsageSource(
            device = mapOf(NetType.WIFI to listOf(RawBucket(now + 2 * hour, now + 3 * hour, 3 * gb))),
        )
        UsageRepository(context, db, wifi, prefs, zone).samplePlan(p, now + 3 * hour)
        assertEquals(1 * gb, db.usage().totalBytes(p.id, NET_MOBILE))
        assertEquals(3 * gb, db.usage().totalBytes(p.id, NET_WIFI))
    }

    @Test
    fun `scenario 10 - hourly chart matches raw buckets`() = runTest {
        val p = plan()
        val repo = UsageRepository(context, db, source(700 * mb), prefs, zone)
        repo.samplePlan(p, now + 2 * hour)
        val from = Analytics.alignHour(now)
        val points = repo.points(p.id, from, from + 3 * hour)
        val slots = Analytics.hourly(points, from, from + 3 * hour)
        assertEquals(3, slots.size)
        assertEquals(700 * mb, slots.sumOf { it.bytes })
    }

    @Test
    fun `scenario 11 - budget reacts to low remaining volume`() = runTest {
        val p = plan(totalGb = 2, days = 10)
        val repo = UsageRepository(context, db, source(1900 * mb), prefs, zone)
        repo.samplePlan(p, now + 2 * hour)
        val used = db.usage().totalBytes(p.id, NET_MOBILE)
        val budget = BudgetCalculator.budget((p.totalBytes - used).coerceAtLeast(0), now + 2 * hour, p.endAt, used)
        assertTrue(budget.dailyAllowance < 100 * mb)
    }

    @Test
    fun `scenario 12 - forecast predicts exhaustion when burn is high`() = runTest {
        val p = plan(totalGb = 10, days = 30)
        val repo = UsageRepository(context, db, source(5 * gb), prefs, zone)
        repo.samplePlan(p, now + 2 * hour)
        val points = repo.points(p.id, p.startAt, now + 2 * hour)
        val forecast = Forecaster.forecast(p.totalBytes - 5 * gb, now + 2 * hour, p.endAt, points)
        assertEquals(Verdict.WILL_EXHAUST, forecast.verdict)
    }
}
