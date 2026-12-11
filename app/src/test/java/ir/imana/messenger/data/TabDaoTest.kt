package ir.imana.messenger.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.imana.messenger.data.db.ImanaDatabase
import ir.imana.messenger.data.db.TabGroup
import ir.imana.messenger.data.db.TabMember
import ir.imana.messenger.util.PhoneNumbers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TabDaoTest {

    private lateinit var db: ImanaDatabase
    private val dao get() = db.tabDao()

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ImanaDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `two tabs get distinct ids`() = runBlocking {
        val a = dao.insertGroup(TabGroup(name = "خانواده", position = 0))
        val b = dao.insertGroup(TabGroup(name = "کار", position = 1))
        assertNotEquals(a, b)
        assertEquals(listOf("خانواده", "کار"), dao.flowGroups().first().map { it.name })
    }

    @Test
    fun `members added to the second tab stay out of the first`() = runBlocking {
        val first = dao.insertGroup(TabGroup(name = "خانواده", position = 0))
        val second = dao.insertGroup(TabGroup(name = "کار", position = 1))

        dao.addMember(TabMember(first, "09120000001"))
        dao.addMember(TabMember(second, "09120000002"))
        dao.addMember(TabMember(second, "09120000003"))

        val grouped = dao.flowMembers().first()
            .groupBy({ it.tabId }, { it.address })
            .mapValues { it.value.toSet() }

        assertEquals(setOf("09120000001"), grouped[first])
        assertEquals(setOf("09120000002", "09120000003"), grouped[second])
    }

    @Test
    fun `adding the same address twice keeps one row`() = runBlocking {
        val tab = dao.insertGroup(TabGroup(name = "کار", position = 0))
        dao.addMember(TabMember(tab, "09120000002"))
        dao.addMember(TabMember(tab, "09120000002"))
        assertEquals(1, dao.flowMembers().first().count { it.tabId == tab })
    }

    @Test
    fun `counts are per tab`() = runBlocking {
        val a = dao.insertGroup(TabGroup(name = "الف", position = 0))
        val b = dao.insertGroup(TabGroup(name = "ب", position = 1))
        dao.addMember(TabMember(a, "09120000001"))
        dao.addMember(TabMember(b, "09120000002"))
        dao.addMember(TabMember(b, "09120000003"))

        val counts = dao.flowCounts().first().associate { it.tabId to it.total }
        assertEquals(1, counts[a])
        assertEquals(2, counts[b])
    }

    @Test
    fun `deleting a tab removes only its members`() = runBlocking {
        val a = dao.insertGroup(TabGroup(name = "الف", position = 0))
        val b = dao.insertGroup(TabGroup(name = "ب", position = 1))
        dao.addMember(TabMember(a, "09120000001"))
        dao.addMember(TabMember(b, "09120000002"))

        dao.clearMembers(a)
        dao.deleteGroup(a)

        val remaining = dao.flowMembers().first()
        assertTrue(remaining.all { it.tabId == b })
        assertEquals(1, dao.flowGroups().first().size)
    }

    @Test
    fun `canonical addresses are stable for iranian formats`() {
        val variants = listOf("+989121234567", "00989121234567", "989121234567", "09121234567", "9121234567")
        val canon = variants.map { PhoneNumbers.canonical(it) }.toSet()
        assertEquals(1, canon.size)
    }
}
