package ir.imana.messenger.data

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.provider.Telephony
import android.util.Log
import ir.imana.messenger.data.db.MessageDao
import ir.imana.messenger.data.db.StoredMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object TextNormalizer {

    /** یکسان‌سازی حروف عربی/فارسی و حذف اعراب برای جستجو. */
    fun normalize(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                'ي' -> sb.append('ی')
                'ك' -> sb.append('ک')
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ة', 'ۀ' -> sb.append('ه')
                'ؤ' -> sb.append('و')
                'ئ' -> sb.append('ی')
                '\u200C' -> Unit
                in '\u064B'..'\u0652' -> Unit
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
    }
}

data class SyncResult(
    val imported: Int,
    val error: String? = null,
    val providerTotal: Int = -1,
    val skipped: Int = 0,
    val rowError: String? = null,
)

class SmsSync(
    private val context: Context,
    private val dao: MessageDao,
) {

    suspend fun sync(forceFull: Boolean = false): SyncResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        if (forceFull) {
            try {
                dao.clearAll()
            } catch (_: Throwable) {
            }
        }
        var lastId = try {
            dao.maxId()
        } catch (_: Throwable) {
            0L
        }

        val providerTotal = providerCount(resolver)
        var imported = 0
        var skipped = 0
        var rowError: String? = null
        var error: String? = null
        var rounds = 0
        var useFullProjection = true

        // صفحه‌به‌صفحه می‌خوانیم تا حافظه و پنجره‌ی Cursor پر نشود
        while (rounds++ < 2_000) {
            val page = try {
                fetchPage(resolver, lastId, useFullProjection)
            } catch (e: Throwable) {
                if (useFullProjection) {
                    useFullProjection = false
                    try {
                        fetchPage(resolver, lastId, false)
                    } catch (e2: Throwable) {
                        error = e2.message
                        null
                    }
                } else {
                    error = e.message
                    null
                }
            } ?: break

            if (page.rows.isEmpty()) break
            val flushed = flush(ArrayList(page.rows))
            imported += flushed.inserted
            skipped += flushed.skipped
            if (flushed.error != null) rowError = flushed.error
            lastId = page.lastId
            if (page.rows.size < PAGE_SIZE) break
        }

        reconcileRead(resolver)
        SyncResult(imported, error, providerTotal, skipped, rowError)
    }

    private class Page(val rows: List<StoredMessage>, val lastId: Long)

    private fun fetchPage(
        resolver: ContentResolver,
        afterId: Long,
        fullProjection: Boolean,
    ): Page? {
        val projection = if (fullProjection) FULL_PROJECTION else MIN_PROJECTION
        val order = Telephony.Sms._ID + " ASC LIMIT " + PAGE_SIZE
        resolver.query(
            Telephony.Sms.CONTENT_URI,
            projection,
            Telephony.Sms._ID + " > ?",
            arrayOf(afterId.toString()),
            order,
        )?.use { c ->
            val rows = ArrayList<StoredMessage>(PAGE_SIZE)
            var last = afterId
            while (c.moveToNext()) {
                val iId = c.getColumnIndex(Telephony.Sms._ID)
                val iThread = c.getColumnIndex(Telephony.Sms.THREAD_ID)
                val iAddress = c.getColumnIndex(Telephony.Sms.ADDRESS)
                val iBody = c.getColumnIndex(Telephony.Sms.BODY)
                val iDate = c.getColumnIndex(Telephony.Sms.DATE)
                val iRead = c.getColumnIndex(Telephony.Sms.READ)
                val iType = c.getColumnIndex(Telephony.Sms.TYPE)
                val iStatus = c.getColumnIndex(Telephony.Sms.STATUS)
                val iSub = c.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)
                if (iId < 0 || iThread < 0) return null

                val address = if (iAddress >= 0) c.getString(iAddress) ?: "" else ""
                val body = if (iBody >= 0) c.getString(iBody) ?: "" else ""
                val type = if (iType >= 0) c.getInt(iType) else Telephony.Sms.MESSAGE_TYPE_INBOX
                val status = if (iStatus >= 0) c.getInt(iStatus) else 0
                val id = c.getLong(iId)
                last = id
                rows.add(
                    StoredMessage(
                        id = id,
                        threadId = c.getLong(iThread),
                        address = address,
                        body = body,
                        bodyNorm = TextNormalizer.normalize(body),
                        date = if (iDate >= 0) c.getLong(iDate) else 0L,
                        isIncoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX,
                        read = iRead >= 0 && c.getInt(iRead) == 1,
                        failed = type == Telephony.Sms.MESSAGE_TYPE_FAILED ||
                            status == Telephony.Sms.STATUS_FAILED,
                        subscriptionId = if (iSub >= 0) c.getInt(iSub) else -1,
                    )
                )
            }
            return Page(rows, last)
        }
        return null
    }

    private fun providerCount(resolver: ContentResolver): Int = try {
        resolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms._ID),
            null,
            null,
            null,
        )?.use { it.count } ?: -1
    } catch (_: Throwable) {
        -1
    }

    internal class FlushResult(val inserted: Int, val skipped: Int = 0, val error: String? = null)

    /**
     * یک ردیف خراب نباید بقیه صفحه را از بین ببرد: اگر درج گروهی شکست،
     * تک‌تک درج می‌شویم و ردیف‌های معیوب شمرده و گزارش می‌شوند.
     */
    internal suspend fun flush(buffer: ArrayList<StoredMessage>): FlushResult {
        if (buffer.isEmpty()) return FlushResult(0)
        val batch = buffer.toList()
        buffer.clear()
        try {
            dao.insertAll(batch)
            return FlushResult(batch.size)
        } catch (e: Throwable) {
            Log.e("SmsSync", "batch insert failed, retrying row by row", e)
        }
        var inserted = 0
        var skipped = 0
        var error: String? = null
        for (row in batch) {
            try {
                dao.insertAll(listOf(row))
                inserted++
            } catch (inner: Throwable) {
                skipped++
                if (error == null) {
                    error = "id=${row.id} @${row.address}: ${inner.message}"
                }
                try {
                    dao.insertAll(
                        listOf(
                            row.copy(
                                address = row.address.ifBlank { "ناشناس" },
                                body = row.body.take(20_000),
                                bodyNorm = row.bodyNorm.take(20_000),
                            )
                        )
                    )
                    inserted++
                    skipped--
                } catch (_: Throwable) {
                }
            }
        }
        return FlushResult(inserted, skipped, error)
    }

    private suspend fun reconcileRead(resolver: ContentResolver) {
        val unread = try {
            dao.unreadIds()
        } catch (_: Throwable) {
            return
        }
        if (unread.isEmpty()) return

        val nowRead = ArrayList<Long>()
        unread.chunked(400).forEach { chunk ->
            try {
                val placeholders = chunk.joinToString(",") { "?" }
                resolver.query(
                    Telephony.Sms.CONTENT_URI,
                    arrayOf(Telephony.Sms._ID),
                    Telephony.Sms._ID + " IN (" + placeholders + ") AND " + Telephony.Sms.READ + " = 1",
                    chunk.map { it.toString() }.toTypedArray(),
                    null,
                )?.use { cursor ->
                    while (cursor.moveToNext()) nowRead.add(cursor.getLong(0))
                }
            } catch (_: Throwable) {
            }
        }
        if (nowRead.isNotEmpty()) {
            try {
                dao.markRead(nowRead)
            } catch (_: Throwable) {
            }
        }
    }

    private companion object {
        const val PAGE_SIZE = 1_000
        const val ORDER = Telephony.Sms._ID + " ASC"
        val FULL_PROJECTION = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.READ,
            Telephony.Sms.TYPE,
            Telephony.Sms.STATUS,
            Telephony.Sms.SUBSCRIPTION_ID,
        )
        val MIN_PROJECTION = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.READ,
            Telephony.Sms.TYPE,
        )
    }
}
