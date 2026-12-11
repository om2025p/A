package ir.imana.messenger.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.imana.messenger.data.db.ImanaDatabase
import ir.imana.messenger.data.db.StoredMessage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TrashTest {

    private lateinit var db: ImanaDatabase

    private fun msg(id: Long) = StoredMessage(
        id = id,
        threadId = 5L,
        address = "09167407500",
        body = "سلام $id",
        bodyNorm = "سلام $id",
        date = 1_000L * id,
        isIncoming = true,
        read = true,
        failed = false,
        subscriptionId = 1,
    )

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
    fun `a deleted message can be kept in trash and restored`() = runBlocking {
        val row = msg(1)
        db.messageDao().insertAll(listOf(row))

        db.trashDao().insert(row.toTrash())
        db.messageDao().delete(1)

        assertNull(db.messageDao().byId(1))
        val trashed = db.trashDao().allOnce()
        assertEquals(1, trashed.size)
        assertEquals("سلام 1", trashed.first().body)

        db.messageDao().insertAll(listOf(trashed.first().toStored()))
        db.trashDao().delete(trashed.first().id)

        assertNotNull(db.messageDao().byId(1))
        assertEquals(0, db.trashDao().allOnce().size)
    }

    @Test
    fun `emptying the trash removes everything`() = runBlocking {
        db.trashDao().insertAll(listOf(msg(1).toTrash(), msg(2).toTrash()))
        assertEquals(2, db.trashDao().flowAll().first().size)
        db.trashDao().clear()
        assertEquals(0, db.trashDao().flowAll().first().size)
    }
}
