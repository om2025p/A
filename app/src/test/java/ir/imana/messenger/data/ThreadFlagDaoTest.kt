package ir.imana.messenger.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.imana.messenger.data.db.ImanaDatabase
import ir.imana.messenger.data.db.ThreadFlag
import ir.imana.messenger.data.db.withPin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ThreadFlagDaoTest {

    private lateinit var db: ImanaDatabase
    private val dao get() = db.threadFlagDao()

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
    fun `pin survives a round trip to the database`() = runBlocking {
        dao.upsert(ThreadFlag(threadId = 42L, popup = true))
        val before = dao.forThread(42L)
        dao.upsert(before.withPin(42L, true))

        val after = dao.forThread(42L)
        assertNotNull(after)
        assertTrue(after!!.pinned)
        assertTrue("پاپ‌آپ باید سالم بماند", after.popup)
    }

    @Test
    fun `unpinning keeps the popup setting`() = runBlocking {
        dao.upsert(ThreadFlag(threadId = 5L, pinned = true, popup = true))
        dao.upsert(dao.forThread(5L).withPin(5L, false))

        val after = dao.forThread(5L)!!
        assertFalse(after.pinned)
        assertTrue(after.popup)
    }

    @Test
    fun `flag flow emits the new pin state`() = runBlocking {
        dao.upsert(ThreadFlag(threadId = 11L))
        assertFalse(dao.all().first().single().pinned)

        dao.upsert(dao.forThread(11L).withPin(11L, true))
        assertTrue(dao.all().first().single().pinned)
    }
}
