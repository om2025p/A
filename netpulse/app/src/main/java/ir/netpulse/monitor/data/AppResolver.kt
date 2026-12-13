package ir.netpulse.monitor.data

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

data class ResolvedApp(val packageName: String, val label: String)

/**
 * نگاشت UID به نام بسته و نام نمایشی.
 *
 * اندروید ۱۱ به بالا بدون QUERY_ALL_PACKAGES یا بلوک queries، فهرست بسته‌های
 * UIDهای دیگر را به برنامه نمی‌دهد؛ نتیجه‌اش نمایش «uid:10418» بود.
 * این کلاس هم آن مجوز را لازم دارد و هم برای UIDهای سیستمی و بسته‌های حذف‌شده
 * برچسب خوانا می‌سازد.
 */
class AppResolver(private val context: Context) {

    private val pm: PackageManager? = ContextCompat.getSystemService(context, PackageManager::class.java)
    private val uidCache = mutableMapOf<Int, ResolvedApp>()
    private val labelCache = mutableMapOf<String, String>()

    fun resolveUid(uid: Int): ResolvedApp = uidCache.getOrPut(uid) {
        val packages = try {
            pm?.getPackagesForUid(uid)?.toList().orEmpty()
        } catch (e: Exception) {
            emptyList()
        }
        when {
            packages.isEmpty() -> ResolvedApp(UNKNOWN_PREFIX + uid, labelForUid(uid))
            packages.size == 1 -> ResolvedApp(packages.first(), labelForPackage(packages.first(), packages.first()))
            else -> {
                val first = packages.first()
                val extra = packages.size - 1
                ResolvedApp(first, "${labelForPackage(first, first)} + $extra برنامه")
            }
        }
    }

    fun labelForPackage(pkg: String, fallback: String = pkg): String = labelCache.getOrPut(pkg) {
        if (pkg.startsWith(UNKNOWN_PREFIX)) {
            pkg.removePrefix(UNKNOWN_PREFIX).toIntOrNull()?.let { labelForUid(it) } ?: "برنامه ناشناس"
        } else {
            try {
                val info = pm?.getApplicationInfo(pkg, 0)
                info?.let { pm.getApplicationLabel(it).toString() } ?: fallback
            } catch (e: PackageManager.NameNotFoundException) {
                fallback
            } catch (e: Exception) {
                fallback
            }
        }
    }

    /** برای ردیف‌های قدیمی که با «uid:…» ذخیره شده‌اند. */
    fun displayLabel(packageName: String, storedLabel: String): String = when {
        packageName.startsWith(UNKNOWN_PREFIX) -> labelForPackage(packageName, storedLabel)
        storedLabel.isBlank() || storedLabel == packageName -> labelForPackage(packageName, packageName)
        else -> storedLabel
    }

    companion object {
        const val UNKNOWN_PREFIX = "uid:"

        private val systemUids = mapOf(
            0 to "هسته سیستم",
            1000 to "سیستم اندروید",
            1001 to "سرویس تلفن",
            1002 to "بلوتوث",
            1013 to "سرور رسانه",
            1014 to "سرویس VPN",
            1016 to "سرویس اتصال",
            1019 to "سرویس NFC",
            1027 to "سرویس شبکه",
            1067 to "سرویس پشتیبان‌گیری",
            1069 to "سرویس دانلود",
            1073 to "سرویس پشتیبان‌گیری ابری",
        )

        fun labelForUid(uid: Int): String = systemUids[uid] ?: "برنامه ناشناس (uid:$uid)"
    }
}
