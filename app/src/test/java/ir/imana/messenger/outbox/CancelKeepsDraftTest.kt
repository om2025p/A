package ir.imana.messenger.outbox

import androidx.test.core.app.ApplicationProvider
import ir.imana.messenger.data.db.OutboxMessage
import ir.imana.messenger.di.ServiceLocator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Cancelling a send is an undo, so the text has to come back.
 *
 * Two gaps were reported: a scheduled message lost its text entirely, and a group
 * send only kept the draft for the first recipient because a batch has one row
 * per recipient and only the first one was saved.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CancelKeepsDraftTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var locator: ServiceLocator

    @Before
    fun setUp() {
        locator = ServiceLocator.get(ctx)
    }

    @Test
    fun `cancelling a group send keeps the text for every recipient`() = runBlocking {
        val dao = locator.db.outboxDao()
        val batch = "group-" + System.nanoTime()
        listOf("09120000001", "09120000002").forEach { address ->
            dao.insertMessage(
                OutboxMessage(recipients = address, batchId = batch, body = "سلام دنیا")
            )
        }

        val body = locator.outbox.cancelBatch(batch)

        assertEquals("سلام دنیا", body)
        assertEquals("سلام دنیا", locator.settings.draft("09120000001").first())
        assertEquals("سلام دنیا", locator.settings.draft("09120000002").first())
    }

    @Test
    fun `cancelling a scheduled send keeps the text`() = runBlocking {
        val dao = locator.db.outboxDao()
        val batch = "sched-" + System.nanoTime()
        val id = dao.insertMessage(
            OutboxMessage(
                recipients = "09120000003",
                batchId = batch,
                body = "فردا صبح",
                scheduled = true,
                sendAt = System.currentTimeMillis() + 600_000,
            )
        )

        val body = locator.outbox.cancelScheduled(id)

        assertEquals("فردا صبح", body)
        assertEquals("فردا صبح", locator.settings.draft("09120000003").first())
    }

    @Test
    fun `cancelling an unknown batch returns nothing to restore`() = runBlocking {
        assertNull(locator.outbox.cancelBatch("missing-" + System.nanoTime()))
    }
}
