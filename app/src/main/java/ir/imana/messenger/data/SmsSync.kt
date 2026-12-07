package ir.imana.messenger.data

import android.content.ContentResolver
import android.content.Context
import android.provider.Telephony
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

class SmsSync(
    private val context: Context,
    private val dao: MessageDao,
) {

    suspend fun sync(): Int = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val inserted = importNew(resolver)
        reconcileRead(resolver)
        inserted
    }

    private suspend fun importNew(resolver: ContentResolver): Int {
        val lastId = try {
            dao.maxId()
        } catch (_: Throwable) {
            0L
        }
        val projection = arrayOf(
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
        var inserted = 0
        val buffer = ArrayList<StoredMessage>(512)
        try {
            resolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                Telephony.Sms._ID + " > ?",
                arrayOf(lastId.toString()),
                Telephony.Sms._ID + " ASC",
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val type = cursor.getInt(6)
                    val status = cursor.getInt(7)
                    val body = cursor.getString(3) ?: ""
                    buffer.add(
                        StoredMessage(
                            id = cursor.getLong(0),
                            threadId = cursor.getLong(1),
                            address = cursor.getString(2) ?: "",
                            body = body,
                            bodyNorm = TextNormalizer.normalize(body),
                            date = cursor.getLong(4),
                            isIncoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX,
                            read = cursor.getInt(5) == 1,
                            failed = type == Telephony.Sms.MESSAGE_TYPE_FAILED ||
                                status == Telephony.Sms.STATUS_FAILED,
                            subscriptionId = cursor.getInt(8),
                        )
                    )
                    if (buffer.size >= 500) {
                        dao.insertAll(buffer.toList())
                        inserted += buffer.size
                        buffer.clear()
                    }
                }
            }
        } catch (_: Throwable) {
        }
        if (buffer.isNotEmpty()) {
            try {
                dao.insertAll(buffer.toList())
                inserted += buffer.size
            } catch (_: Throwable) {
            }
        }
        return inserted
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
}
