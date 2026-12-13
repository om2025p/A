package ir.netpulse.monitor.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

const val NET_MOBILE = 0
const val NET_WIFI = 1

fun networkLabel(network: Int): String = if (network == NET_MOBILE) "دیتای سیم‌کارت" else "وای‌فای"

@Entity(tableName = "plans")
data class Plan(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val totalBytes: Long,
    val startAt: Long,
    val endAt: Long,
    val trackMobile: Boolean = true,
    val trackWifi: Boolean = false,
    val active: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "usage_buckets",
    indices = [Index(value = ["planId", "hourStart", "network"], unique = true)],
)
data class UsageBucket(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val hourStart: Long,
    val network: Int,
    val bytes: Long,
    val source: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "app_usage",
    indices = [Index(value = ["planId", "hourStart", "network", "packageName"], unique = true)],
)
data class AppUsage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val hourStart: Long,
    val network: Int,
    val packageName: String,
    val label: String,
    val bytes: Long,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "alerts",
    indices = [Index(value = ["planId", "dedupeKey"], unique = true)],
)
data class AlertRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val kind: String,
    val dedupeKey: String,
    val ts: Long,
    val message: String,
    val level: String,
    val seen: Boolean = false,
)
