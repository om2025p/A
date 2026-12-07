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

data class SyncResult(val imported: Int, val error: String? = null)

class SmsSync(
    private val context: Context,
    private val dao: MessageDao,
) {

    suspend fun sync(forceFull: Boolean = false): SyncResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val firstId = if (forceFull) {
            try {
                dao.clearAll()
            } catch (_: Throwable) {
            }
            0L
        } else {
            try {
                dao.maxId()
            } catch (_: Throwable) {
                0L
            }
        }
        val import = importNew(resolver, firstId)
        reconcileRead(resolver)
        import
    }

    private suspend fun importNew(resolver: ContentResolver, firstId: Long): SyncResult {
        val selection = Telephony.Sms._ID + " > ?"
        val args = arrayOf(firstId.toString())

        // بعضی گوشی‌ها همه ستون‌ها را ندارند؛ اگر پرس‌وجوی کامل رد شد، با ستون‌های اصلی تلاش می‌کنیم.
        var failure: Throwable? = null
        var cursor: Cursor? = try {
            resolver.query(Telephony.Sms.CONTENT_URI, FULL_PROJECTION, selection, args, ORDER)
        } catch (e: Throwable) {
            failure = e
            null
        }
        if (cursor == null) {
            cursor = try {
                resolver.query(Telephony.Sms.CONTENT_URI, MIN_PROJECTION, selection, args, ORDER)
            } catch (e: Throwable) {
                failure = e
                null
            }
        }
        if (cursor == null) {
            Log.e("SmsSync", "query failed", failure)
            return SyncResult(0, failure?.message)
        }

        var inserted = 0
        val buffer = ArrayList<StoredMessage>(512)
        try {
            cursor.use { c ->
                val iId = c.getColumnIndex(Telephony.Sms._ID)
                val iThread = c.getColumnIndex(Telephony.Sms.THREAD_ID)
                val iAddress = c.getColumnIndex(Telephony.Sms.ADDRESS)
                val iBody = c.getColumnIndex(Telephony.Sms.BODY)
                val iDate = c.getColumnIndex(Telephony.Sms.DATE)
                val iRead = c.getColumnIndex(Telephony.Sms.READ)
                val iType = c.getColumnIndex(Telephony.Sms.TYPE)
                val iStatus = c.getColumnIndex(Telephony.Sms.STATUS)
                val iSub = c.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)

                if (iId < 0 || iThread < 0) {
                    return SyncResult(0, "ستون‌های اصلی پیامک در دسترس نیست")
                }

                while (c.moveToNext()) {
                    val address = if (iAddress >= 0) c.getString(iAddress) ?: "" else ""
                    val body = if (iBody >= 0) c.getString(iBody) ?: "" else ""
                    val type = if (iType >= 0) c.getInt(iType) else Telephony.Sms.MESSAGE_TYPE_INBOX
                    val status = if (iStatus >= 0) c.getInt(iStatus) else 0
                    buffer.add(
                        StoredMessage(
                            id = c.getLong(iId),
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
                    if (buffer.size >= 500) {
                        inserted += flush(buffer)
                    }
                }
            }
        } catch (e: Throwable) {
            Log.e("SmsSync", "read failed", e)
            return SyncResult(inserted, e.message)
        }
        inserted += flush(buffer)
        return SyncResult(inserted, null)
    }

    private suspend fun flush(buffer: ArrayList<StoredMessage>): Int {
        if (buffer.isEmpty()) return 0
        val batch = buffer.toList()
        buffer.clear()
        return try {
            dao.insertAll(batch)
            batch.size
        } catch (e: Throwable) {
            Log.e("SmsSync", "insert failed", e)
            0
        }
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
