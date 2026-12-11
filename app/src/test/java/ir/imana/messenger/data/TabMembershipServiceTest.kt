package ir.imana.messenger.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.imana.messenger.data.db.BlockedNumber
import ir.imana.messenger.data.db.ImanaDatabase
import ir.imana.messenger.data.db.TabGroup
import ir.imana.messenger.data.db.ThreadFlag
import ir.imana.messenger.data.db.withArchive
import ir.imana.messenger.data.model.Conversation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TabMembershipServiceTest {

    private lateinit var db: ImanaDatabase
    private lateinit var service: TabMembershipService
    private var tabId: Long = 0

    private val dad = Conversation(
        threadId = 77,
        address = "09121110011",
        displayName = "بابا",
        snippet = "سلام",
        date = 1_000,
        unreadCount = 0,
        blocked = true,
    )

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ImanaDatabase::class.java,
        ).allowMainThreadQueries().build()
        service = TabMembershipService(db.tabDao(), db.blockedDao(), db.threadFlagDao())
        tabId = db.tabDao().insertGroup(TabGroup(name = "خانواده", position = 0))
        db.blockedDao().insert(BlockedNumber(number = "09121110011"))
        db.threadFlagDao().upsert(ThreadFlag(threadId = 77L).withArchive(77L, true))
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `adding a blocked and archived contact unblocks and unarchives it`() = runBlocking {
        service.add(tabId, dad.copy(archived = true))

        assertTrue(db.blockedDao().allOnce().isEmpty())
        assertFalse(db.threadFlagDao().forThread(77L)?.archived ?: false)
        val members = db.tabDao().flowMembers().first()
        assertEquals(1, members.size)
        assertEquals(77L, members.first().threadId)
    }

    @Test
    fun `removing a contact keeps it out of the tab`() = runBlocking {
        service.add(tabId, dad)
        service.remove(tabId, dad)
        assertTrue(db.tabDao().flowMembers().first().isEmpty())
    }

    @Test
    fun `adding a visible contact changes nothing else`() = runBlocking {
        val visible = dad.copy(blocked = false, archived = false)
        db.blockedDao().delete("09121110011")
        db.blockedDao().insert(BlockedNumber(number = "09350000000"))
        service.add(tabId, visible)

        assertEquals(1, db.blockedDao().allOnce().size)
        assertEquals(1, db.tabDao().flowMembers().first().size)
    }
}
