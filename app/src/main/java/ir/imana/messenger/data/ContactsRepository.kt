package ir.imana.messenger.data

import android.content.Context
import android.provider.ContactsContract
import ir.imana.messenger.data.db.ContactNameDao
import ir.imana.messenger.data.db.ContactNameEntity
import ir.imana.messenger.data.model.Contact
import ir.imana.messenger.util.PhoneNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ContactsRepository(
    private val context: Context,
    private val nameDao: ContactNameDao,
) {

    private val resolver = context.contentResolver

    @Volatile
    private var cache: Map<String, String> = emptyMap()

    @Volatile
    private var loadedAt = 0L

    /** نام‌ها از حافظه؛ اگر خالی بود از دیتابیس (نوشته‌شده در اجرای قبلی). */
    suspend fun snapshot(): Map<String, String> {
        if (cache.isNotEmpty()) return cache
        val stored = try {
            nameDao.allOnce()
        } catch (_: Throwable) {
            emptyList()
        }
        if (stored.isNotEmpty()) {
            cache = stored.associate { it.key to it.name }
            loadedAt = System.currentTimeMillis()
        }
        return cache
    }

    suspend fun ensureCache(force: Boolean = false): Map<String, String> = withContext(Dispatchers.IO) {
        val fresh = System.currentTimeMillis() - loadedAt < 60_000
        if (!force && fresh && cache.isNotEmpty()) return@withContext cache

        val map = HashMap<String, String>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        try {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC",
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(projection[0])
                val numberIdx = cursor.getColumnIndexOrThrow(projection[1])
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx) ?: continue
                    val number = cursor.getString(numberIdx) ?: continue
                    val key = PhoneNumbers.canonical(number)
                    if (key.isNotEmpty() && !map.containsKey(key)) map[key] = name
                }
            }
        } catch (_: Throwable) {
        }
        cache = map
        loadedAt = System.currentTimeMillis()
        try {
            val now = System.currentTimeMillis()
            nameDao.clear()
            nameDao.insertAll(map.map { (k, v) -> ContactNameEntity(k, v, now) })
        } catch (_: Throwable) {
        }
        map
    }

    suspend fun nameFor(number: String): String? {
        val key = PhoneNumbers.canonical(number)
        if (key.isEmpty()) return null
        ensureCache()
        cache[key]?.let { return it }
        val last10 = key.takeLast(10)
        return cache.entries.firstOrNull { it.key.takeLast(10) == last10 && last10.length >= 7 }?.value
    }

    suspend fun contacts(): List<Contact> = withContext(Dispatchers.IO) {
        val result = LinkedHashMap<String, Contact>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        try {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC",
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(projection[0])
                val numberIdx = cursor.getColumnIndexOrThrow(projection[1])
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx) ?: continue
                    val number = cursor.getString(numberIdx) ?: continue
                    val normalized = PhoneNumbers.canonical(number)
                    if (normalized.isEmpty()) continue
                    result.putIfAbsent(normalized, Contact(name, number, normalized))
                }
            }
        } catch (_: Throwable) {
        }
        result.values.sortedBy { it.name }
    }
}
