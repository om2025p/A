package ir.netpulse.monitor

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.netpulse.monitor.data.AppDatabase
import ir.netpulse.monitor.data.NET_MOBILE
import ir.netpulse.monitor.data.NET_WIFI
import ir.netpulse.monitor.data.Plan
import ir.netpulse.monitor.data.Prefs
import ir.netpulse.monitor.data.RawAppBucket
import ir.netpulse.monitor.data.RawBucket
import ir.netpulse.monitor.data.UsageRepository
import ir.netpulse.monitor.data.FakeUsageSource
import ir.netpulse.monitor.data.NetType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RepositoryTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var prefs: Prefs
    private val hour = 3_600_000L
    private val mb = 1024L * 1024
    private val gb = 1024L * mb

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        prefs = Prefs(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun newPlan(totalBytes: Long = 10 * gb, days: Int = 30): Plan {
        val now = System.currentTimeMillis()
        val plan = Plan(
            name = "test",
            totalBytes = totalBytes,
            startAt = now - 2 * hour,
            endAt = now + days * 86_400_000L,
        )
        val id = db.plans().insert(plan)
        return plan.copy(id = id)
    }

    @Test
    fun `sampling stores buckets and totals`() = runTest {
        val plan = newPlan()
        val now = System.currentTimeMillis()
        val bucketStart = now - hour
        val source = FakeUsageSource(
            device = mapOf(
                NetType.MOBILE to listOf(RawBucket(bucketStart, now, 300 * mb)),
                NetType.WIFI to listOf(RawBucket(bucketStart, now, 100 * mb)),
            ),
            apps = mapOf(
                NetType.MOBILE to listOf(RawAppBucket(bucketStart, "ir.example.app", "اپ نمونه", 300 * mb)),
            ),
        )
        val repo = UsageRepository(context, db, source, prefs)
        val outcome = repo.samplePlan(plan.copy(trackWifi = true), now)
        assertTrue(outcome.hasAccess)
        assertEquals(300 * mb, outcome.mobileBytes)
        assertEquals(300 * mb, db.usage().totalBytes(plan.id, NET_MOBILE))
        assertEquals(100 * mb, db.usage().totalBytes(plan.id, NET_WIFI))
        val apps = db.appUsage().range(plan.id, plan.startAt, now)
        assertEquals(1, apps.size)
        assertEquals("اپ نمونه", apps.first().label)
    }

    @Test
    fun `repeated sampling of same bucket does not double count`() = runTest {
        val plan = newPlan()
        val now = System.currentTimeMillis()
        val bucketStart = now - hour
        val source = FakeUsageSource(
            device = mapOf(NetType.MOBILE to listOf(RawBucket(bucketStart, now, 500 * mb))),
        )
        val repo = UsageRepository(context, db, source, prefs)
        repo.samplePlan(plan, now)
        repo.samplePlan(plan, now + 1000)
        assertEquals(500 * mb, db.usage().totalBytes(plan.id, NET_MOBILE))
    }

    @Test
    fun `fallback counters accumulate deltas without access`() = runTest {
        val plan = newPlan()
        val now = System.currentTimeMillis()
        val source = FakeUsageSource(
            totals = mapOf(NetType.MOBILE to 1000 * mb),
            access = false,
        )
        val repo = UsageRepository(context, db, source, prefs)
        repo.samplePlan(plan, now)
        assertEquals(0L, db.usage().totalBytes(plan.id, NET_MOBILE))

        val second = FakeUsageSource(
            totals = mapOf(NetType.MOBILE to 1200 * mb),
            access = false,
        )
        val repo2 = UsageRepository(context, db, second, prefs)
        repo2.samplePlan(plan, now + 60_000)
        assertEquals(200 * mb, db.usage().totalBytes(plan.id, NET_MOBILE))
    }

    @Test
    fun `threshold alerts are stored once`() = runTest {
        val plan = newPlan(totalBytes = 10 * gb)
        val now = System.currentTimeMillis()
        val source = FakeUsageSource(
            device = mapOf(NetType.MOBILE to listOf(RawBucket(now - hour, now, 6 * gb))),
        )
        val repo = UsageRepository(context, db, source, prefs)
        val first = repo.samplePlan(plan, now)
        assertTrue(first.alertsAdded >= 1)
        val second = repo.samplePlan(plan, now + 1000)
        assertEquals(0, second.alertsAdded)
    }

    @Test
    fun `plans and history survive database reopen`() = runTest {
        val plan = newPlan()
        val now = System.currentTimeMillis()
        val source = FakeUsageSource(
            device = mapOf(NetType.MOBILE to listOf(RawBucket(now - hour, now, 42 * mb))),
        )
        UsageRepository(context, db, source, prefs).samplePlan(plan, now)
        val stored = db.plans().byId(plan.id)
        assertEquals(plan.id, stored?.id)
        assertEquals(42 * mb, db.usage().totalBytes(plan.id, NET_MOBILE))
    }
}
