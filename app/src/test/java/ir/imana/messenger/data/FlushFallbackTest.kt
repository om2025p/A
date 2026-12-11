package ir.imana.messenger.data

import androidx.test.core.app.ApplicationProvider
import ir.imana.messenger.data.db.AddressCount
import ir.imana.messenger.data.db.MessageDao
import ir.imana.messenger.data.db.StoredMessage
import ir.imana.messenger.data.db.ThreadSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Proves the 2.1.5 guarantee: one rejected row must not take the whole page
 * with it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class FlushFallbackTest {

    private class FakeDao(private val reject: (StoredMessage) -> Boolean) : MessageDao {
        val stored = ArrayList<StoredMessage>()
        var batchCalls = 0
        var singleCalls = 0

        override suspend fun insertAll(rows: List<StoredMessage>) {
            if (rows.size > 1) {
                batchCalls++
                if (rows.any(reject)) throw IllegalStateException("NOT NULL constraint failed")
            } else {
                singleCalls++
            }
            rows.firstOrNull { reject(it) }?.let {
                if (rows.size == 1) throw IllegalStateException("NOT NULL constraint failed")
            }
            stored.addAll(rows.filterNot(reject))
        }

        override fun flowByThread(threadId: Long): Flow<List<StoredMessage>> = emptyFlow()
        override fun flowByAddress(address: String): Flow<List<StoredMessage>> = emptyFlow()
        override suspend fun distinctAddresses(): List<String> = stored.map { it.address }.distinct()
        override suspend fun byId(id: Long): StoredMessage? = stored.firstOrNull { it.id == id }
        override suspend fun threadIdForAddress(address: String): Long? =
            stored.firstOrNull { it.address == address }?.threadId
        override suspend fun countForAddress(address: String): Int =
            stored.count { it.address == address }
        override fun flowByAddresses(addresses: List<String>): Flow<List<StoredMessage>> = emptyFlow()
        override fun countsByAddress(): Flow<List<AddressCount>> = emptyFlow()
        override suspend fun byThreadOnce(threadId: Long) = stored.filter { it.threadId == threadId }
        override suspend fun byAddressOnce(address: String) = stored.filter { it.address == address }
        override suspend fun threadCount() = stored.map { it.threadId }.distinct().size
        override suspend fun bogusDateCount() = stored.count { it.date < 946_684_800_000L }
        override suspend fun oldestDate() = stored.minOfOrNull { it.date } ?: 0L
        override suspend fun maxId() = stored.maxOfOrNull { it.id } ?: 0L
        override suspend fun count() = stored.size
        override suspend fun incomingCount() = stored.count { it.isIncoming }
        override suspend fun outgoingCount() = stored.count { !it.isIncoming }
        override suspend fun unreadCount() = stored.count { it.isIncoming && !it.read }
        override suspend fun allDates() = stored.map { it.date }
        override suspend fun markThreadRead(threadId: Long) = Unit
        override suspend fun unreadIds() = stored.filter { !it.read }.map { it.id }
        override suspend fun markRead(ids: List<Long>) = Unit
        override suspend fun delete(id: Long) = Unit
        override suspend fun deleteThread(threadId: Long) = Unit
        override suspend fun clearAll() = stored.clear()
        override fun summariesFlow(): Flow<List<ThreadSummary>> = emptyFlow()
        override suspend fun summariesOnce(): List<ThreadSummary> = emptyList()
        override suspend fun search(q: String, limit: Int): List<StoredMessage> = emptyList()
    }

    private fun row(id: Long, body: String = "متن پیام") = StoredMessage(
        id = id,
        threadId = 1L,
        address = "09120000000",
        body = body,
        bodyNorm = TextNormalizer.normalize(body),
        date = 1_700_000_000_000L + id,
        isIncoming = true,
        read = true,
        failed = false,
        subscriptionId = 1,
    )

    @Test
    fun `one rejected row keeps the other 999`() = runBlocking {
        val dao = FakeDao { it.id == 500L }
        val sync = SmsSync(ApplicationProvider.getApplicationContext(), dao)

        val page = ArrayList((1L..1_000L).map { row(it) })
        val result = sync.flush(page)

        assertEquals(999, result.inserted)
        assertEquals(1, result.skipped)
        assertNotNull(result.error)
        assertTrue("first batch must have been attempted", dao.batchCalls >= 1)
        assertEquals(999, dao.stored.size)
        assertTrue("the rejected row must be absent", dao.stored.none { it.id == 500L })
    }

    @Test
    fun `healthy batch uses the fast path`() = runBlocking {
        val dao = FakeDao { false }
        val sync = SmsSync(ApplicationProvider.getApplicationContext(), dao)

        val result = sync.flush(ArrayList((1L..1_000L).map { row(it) }))

        assertEquals(1_000, result.inserted)
        assertEquals(0, result.skipped)
        assertEquals(1, dao.batchCalls)
        assertEquals(0, dao.singleCalls)
    }

    @Test
    fun `empty buffer is a no-op`() = runBlocking {
        val dao = FakeDao { false }
        val sync = SmsSync(ApplicationProvider.getApplicationContext(), dao)
        val result = sync.flush(ArrayList())
        assertEquals(0, result.inserted)
        assertEquals(0, dao.batchCalls)
    }
}
