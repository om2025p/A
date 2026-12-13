package ir.netpulse.monitor.data

import android.app.AppOpsManager
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.TrafficStats
import android.os.Process
import android.os.RemoteException
import androidx.core.content.ContextCompat

enum class NetType(val roomId: Int, val androidType: Int) {
    MOBILE(NET_MOBILE, ConnectivityManager.TYPE_MOBILE),
    WIFI(NET_WIFI, ConnectivityManager.TYPE_WIFI),
}

data class RawBucket(val startMs: Long, val endMs: Long, val bytes: Long)

data class RawAppBucket(val startMs: Long, val packageName: String, val label: String, val bytes: Long)

interface UsageSource {
    fun hasUsageAccess(): Boolean
    suspend fun deviceBuckets(net: NetType, fromMs: Long, toMs: Long): List<RawBucket>
    suspend fun appBuckets(net: NetType, fromMs: Long, toMs: Long): List<RawAppBucket>
    fun cumulativeTotals(): Map<NetType, Long>
}

class AndroidUsageSource(private val context: Context) : UsageSource {

    private val statsManager: NetworkStatsManager? =
        ContextCompat.getSystemService(context, NetworkStatsManager::class.java)

    override fun hasUsageAccess(): Boolean {
        val appOps = ContextCompat.getSystemService(context, AppOpsManager::class.java) ?: return false
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    override suspend fun deviceBuckets(net: NetType, fromMs: Long, toMs: Long): List<RawBucket> {
        if (!hasUsageAccess()) return emptyList()
        val manager = statsManager ?: return emptyList()
        return try {
            val stats = manager.queryDetails(net.androidType, null, fromMs, toMs)
            val out = mutableListOf<RawBucket>()
            val bucket = android.app.usage.NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val bytes = bucket.rxBytes + bucket.txBytes
                if (bytes > 0) out += RawBucket(bucket.startTimeStamp, bucket.endTimeStamp, bytes)
            }
            stats.close()
            out
        } catch (e: RemoteException) {
            emptyList()
        } catch (e: SecurityException) {
            emptyList()
        }
    }

    override suspend fun appBuckets(net: NetType, fromMs: Long, toMs: Long): List<RawAppBucket> {
        if (!hasUsageAccess()) return emptyList()
        val manager = statsManager ?: return emptyList()
        return try {
            val stats = manager.querySummary(net.androidType, null, fromMs, toMs)
            val out = mutableListOf<RawAppBucket>()
            val bucket = android.app.usage.NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val bytes = bucket.rxBytes + bucket.txBytes
                if (bytes > 0) {
                    val uid = bucket.uid
                    val pkg = packagesForUid(uid).firstOrNull() ?: "uid:$uid"
                    out += RawAppBucket(bucket.startTimeStamp, pkg, labelOf(pkg), bytes)
                }
            }
            stats.close()
            out
        } catch (e: RemoteException) {
            emptyList()
        } catch (e: SecurityException) {
            emptyList()
        }
    }

    override fun cumulativeTotals(): Map<NetType, Long> {
        val mobile = (TrafficStats.getMobileRxBytes() + TrafficStats.getMobileTxBytes()).coerceAtLeast(0)
        val total = (TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes()).coerceAtLeast(0)
        val wifi = (total - mobile).coerceAtLeast(0)
        return mapOf(NetType.MOBILE to mobile, NetType.WIFI to wifi)
    }

    private fun packagesForUid(uid: Int): List<String> {
        val pm = context.packageManager
        return try {
            pm.getPackagesForUid(uid)?.toList() ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun labelOf(pkg: String): String = try {
        val info = context.packageManager.getApplicationInfo(pkg, 0)
        context.packageManager.getApplicationLabel(info).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        pkg
    }
}

class FakeUsageSource(
    private val device: Map<NetType, List<RawBucket>> = emptyMap(),
    private val apps: Map<NetType, List<RawAppBucket>> = emptyMap(),
    private val totals: Map<NetType, Long> = emptyMap(),
    private val access: Boolean = true,
) : UsageSource {
    override fun hasUsageAccess(): Boolean = access
    override suspend fun deviceBuckets(net: NetType, fromMs: Long, toMs: Long): List<RawBucket> =
        device[net].orEmpty().filter { it.startMs in fromMs until toMs }

    override suspend fun appBuckets(net: NetType, fromMs: Long, toMs: Long): List<RawAppBucket> =
        apps[net].orEmpty().filter { it.startMs in fromMs until toMs }

    override fun cumulativeTotals(): Map<NetType, Long> = totals
}
