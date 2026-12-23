package ir.imana.messenger.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.imana.messenger.data.db.ImanaDatabase
import ir.imana.messenger.data.db.TabGroup
import ir.imana.messenger.data.model.Conversation
import ir.imana.messenger.ui.screens.TabFiltering
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TabMembershipKeyTest {

    private lateinit var db: ImanaDatabase
    private lateinit var service: TabMembershipService
    private var tabId: Long = 0

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ImanaDatabase::class.java,
        ).allowMainThreadQueries().build()
        service = TabMembershipService(db.tabDao(), db.blockedDao(), db.threadFlagDao())
        tabId = db.tabDao().insertGroup(TabGroup(name = "خانواده", position = 0))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun memberOf(conversation: Conversation): Boolean {
        val rows = db.tabDao().flowMembers().first()
        return TabFiltering.group(rows)[tabId]?.contains(conversation) ?: false
    }

    @Test
    fun `a normal mobile number becomes a member`() = runBlocking {
        val contact = Conversation(
            threadId = 77,
            address = "+989121110011",
            displayName = "بابا",
            snippet = "سلام",
            date = 1_000,
            unreadCount = 0,
        )

        service.add(tabId, contact)

        assertTrue(memberOf(contact))
    }

    @Test
    fun `a sender without digits still becomes a member`() = runBlocking {
        val sender = Conversation(
            threadId = 91,
            address = "TAPSI",
            displayName = "تپسی",
            snippet = "کد سفر",
            date = 2_000,
            unreadCount = 0,
        )

        service.add(tabId, sender)

        assertTrue(memberOf(sender))
    }

    @Test
    fun `removing one sender keeps the other`() = runBlocking {
        val first = Conversation(threadId = 91, address = "TAPSI", displayName = null, snippet = "a", date = 1, unreadCount = 0)
        val second = Conversation(threadId = 92, address = "SNAPP", displayName = null, snippet = "b", date = 2, unreadCount = 0)
        service.add(tabId, first)
        service.add(tabId, second)

        service.remove(tabId, second)

        assertTrue(memberOf(first))
        assertTrue(!memberOf(second))
    }

    @Test
    fun `two senders without digits both stay members`() = runBlocking {
        val first = Conversation(threadId = 91, address = "TAPSI", displayName = null, snippet = "a", date = 1, unreadCount = 0)
        val second = Conversation(threadId = 92, address = "SNAPP", displayName = null, snippet = "b", date = 2, unreadCount = 0)

        service.add(tabId, first)
        service.add(tabId, second)

        assertTrue(memberOf(first))
        assertTrue(memberOf(second))
    }
}
