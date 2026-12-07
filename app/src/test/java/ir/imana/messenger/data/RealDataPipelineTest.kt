package ir.imana.messenger.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.imana.messenger.data.db.ImanaDatabase
import ir.imana.messenger.data.db.StoredMessage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.util.zip.GZIPInputStream

/**
 * Runs the real Room schema and the real summary query against a real 70k-row
 * SMS dataset, on the JVM via Robolectric (real SQLite, no emulator).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RealDataPipelineTest {

    private lateinit var db: ImanaDatabase
    private val expectedRows = 70_052
    private val expectedThreads = 2_420
    private val expectedBogusDates = 1

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ImanaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun loadRealRows(): List<StoredMessage> {
        val stream = javaClass.classLoader!!.getResourceAsStream("real_backup.tsv.gz")
            ?: error("real_backup.tsv.gz missing from test resources")
        val rows = ArrayList<StoredMessage>(expectedRows)
        GZIPInputStream(stream).bufferedReader().use { reader: BufferedReader ->
            reader.forEachLine { line ->
                if (line.isBlank()) return@forEachLine
                val parts = line.split('\t')
                if (parts.size < 6) return@forEachLine
                val body = parts[5]
                rows.add(
                    StoredMessage(
                        id = parts[0].toLong(),
                        threadId = parts[1].toLong(),
                        address = parts[2],
                        body = body,
                        bodyNorm = TextNormalizer.normalize(body),
                        date = parts[3].toLong(),
                        isIncoming = parts[4].toInt() == 1,
                        read = true,
                        failed = false,
                        subscriptionId = 1,
                    )
                )
            }
        }
        return rows
    }

    @Test
    fun `all 70k real rows survive insert in pages of 1000`() = runBlocking {
        val rows = loadRealRows()
        assertEquals(expectedRows, rows.size)

        var inserted = 0
        rows.chunked(1_000).forEach { page ->
            db.messageDao().insertAll(page)
            inserted += page.size
        }

        assertEquals(expectedRows, inserted)
        assertEquals(expectedRows, db.messageDao().count())
        assertEquals(expectedThreads, db.messageDao().threadCount())
    }

    @Test
    fun `summary query returns one row per conversation and is fast`() = runBlocking {
        db.messageDao().insertAll(loadRealRows())

        val started = System.currentTimeMillis()
        val summaries = db.messageDao().summariesOnce()
        val elapsed = System.currentTimeMillis() - started

        assertEquals(expectedThreads, summaries.size)
        assertEquals(expectedRows, summaries.sumOf { it.messageCount })
        assertTrue("summary query took ${elapsed}ms", elapsed < 3_000)
        println("summary query on $expectedRows rows: ${elapsed}ms")
    }

    @Test
    fun `bogus 1970 dates are counted and isolated`() = runBlocking {
        db.messageDao().insertAll(loadRealRows())
        assertEquals("bogus dates", expectedBogusDates, db.messageDao().bogusDateCount())
    }

    @Test
    fun `largest conversation loads completely`() = runBlocking {
        db.messageDao().insertAll(loadRealRows())
        val summaries = db.messageDao().summariesOnce()
        val biggest = summaries.maxByOrNull { it.messageCount }!!
        val messages = db.messageDao().byThreadOnce(biggest.threadId)
        assertEquals(biggest.messageCount, messages.size)
        assertTrue("biggest conversation should exceed 7000 messages", messages.size > 7_000)
    }
}
