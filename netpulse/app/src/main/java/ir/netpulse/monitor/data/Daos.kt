package ir.netpulse.monitor.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanDao {
    @Insert
    suspend fun insert(plan: Plan): Long

    @Update
    suspend fun update(plan: Plan)

    @Query("SELECT * FROM plans WHERE active = 1 ORDER BY createdAt DESC")
    fun activePlans(): Flow<List<Plan>>

    @Query("SELECT * FROM plans WHERE id = :id")
    suspend fun byId(id: Long): Plan?

    @Query("SELECT * FROM plans ORDER BY createdAt DESC")
    fun all(): Flow<List<Plan>>

    @Query("UPDATE plans SET active = 0 WHERE id = :id")
    suspend fun deactivate(id: Long)
}

@Dao
interface UsageDao {
    @Query(
        """INSERT INTO usage_buckets (planId, hourStart, network, bytes, source, updatedAt)
           VALUES (:planId, :hourStart, :network, :bytes, :source, :now)
           ON CONFLICT(planId, hourStart, network) DO UPDATE SET
             bytes = MAX(bytes, excluded.bytes),
             source = excluded.source,
             updatedAt = excluded.updatedAt""",
    )
    suspend fun upsertBucket(planId: Long, hourStart: Long, network: Int, bytes: Long, source: String, now: Long)

    @Query(
        """INSERT INTO usage_buckets (planId, hourStart, network, bytes, source, updatedAt)
           VALUES (:planId, :hourStart, :network, :bytes, :source, :now)
           ON CONFLICT(planId, hourStart, network) DO UPDATE SET
             bytes = bytes + excluded.bytes,
             source = excluded.source,
             updatedAt = excluded.updatedAt""",
    )
    suspend fun addBucketDelta(planId: Long, hourStart: Long, network: Int, bytes: Long, source: String, now: Long)

    @Query("SELECT * FROM usage_buckets WHERE planId = :planId AND hourStart >= :from AND hourStart < :to ORDER BY hourStart")
    suspend fun buckets(planId: Long, from: Long, to: Long): List<UsageBucket>

    @Query("SELECT * FROM usage_buckets WHERE planId = :planId AND hourStart >= :from AND hourStart < :to ORDER BY hourStart")
    fun bucketsFlow(planId: Long, from: Long, to: Long): Flow<List<UsageBucket>>

    @Query("SELECT COALESCE(SUM(bytes), 0) FROM usage_buckets WHERE planId = :planId AND network = :network")
    suspend fun totalBytes(planId: Long, network: Int): Long

    @Query("SELECT COALESCE(SUM(bytes), 0) FROM usage_buckets WHERE planId = :planId AND network = :network AND hourStart >= :from AND hourStart < :to")
    suspend fun bytesBetween(planId: Long, network: Int, from: Long, to: Long): Long

    @Query("DELETE FROM usage_buckets WHERE planId = :planId AND hourStart >= :from AND hourStart < :to")
    suspend fun deleteRange(planId: Long, from: Long, to: Long)

    @Query("DELETE FROM usage_buckets WHERE planId = :planId")
    suspend fun deletePlan(planId: Long)
}

@Dao
interface AppUsageDao {
    @Query(
        """INSERT INTO app_usage (planId, hourStart, network, packageName, label, bytes, updatedAt)
           VALUES (:planId, :hourStart, :network, :pkg, :label, :bytes, :now)
           ON CONFLICT(planId, hourStart, network, packageName) DO UPDATE SET
             bytes = MAX(bytes, excluded.bytes),
             label = excluded.label,
             updatedAt = excluded.updatedAt""",
    )
    suspend fun upsert(planId: Long, hourStart: Long, network: Int, pkg: String, label: String, bytes: Long, now: Long)

    @Query("SELECT * FROM app_usage WHERE planId = :planId AND hourStart >= :from AND hourStart < :to")
    suspend fun range(planId: Long, from: Long, to: Long): List<AppUsage>

    @Query("SELECT * FROM app_usage WHERE planId = :planId AND hourStart >= :from AND hourStart < :to")
    fun rangeFlow(planId: Long, from: Long, to: Long): Flow<List<AppUsage>>
}

@Dao
interface AlertDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(record: AlertRecord): Long

    @Query("SELECT * FROM alerts WHERE planId = :planId ORDER BY ts DESC")
    fun byPlan(planId: Long): Flow<List<AlertRecord>>

    @Query("SELECT * FROM alerts ORDER BY ts DESC LIMIT 200")
    fun recent(): Flow<List<AlertRecord>>

    @Query("UPDATE alerts SET seen = 1 WHERE planId = :planId")
    suspend fun markSeen(planId: Long)
}
