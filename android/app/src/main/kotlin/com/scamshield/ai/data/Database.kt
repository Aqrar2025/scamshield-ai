package com.scamshield.ai.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** content and analysis are AES-GCM sealed; only the score and labels needed for lists are readable. */
@Entity(tableName = "scans", indices = [Index("createdAt"), Index("saved")])
data class ScanEntity(
    @PrimaryKey val id: String, val type: String, val level: String, val score: Int, val category: String, val createdAt: Long, val saved: Boolean, val origin: String,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val content: ByteArray, @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val analysis: ByteArray,
) {
    override fun equals(other: Any?) = other is ScanEntity && other.id == id && other.saved == saved
    override fun hashCode() = id.hashCode()
}

/** A row from an official public alert list. */
@Entity(tableName = "alerts", indices = [Index("siteKey"), Index("name")])
data class AlertEntity(@PrimaryKey val key: String, val name: String, val website: String, val siteKey: String, val source: String, val addedOn: String, val fetchedAt: Long)

@Entity(tableName = "reports")
data class ReportEntity(
    @PrimaryKey val id: String, val kind: String, @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val value: ByteArray, val category: String,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val note: ByteArray, val region: String, val createdAt: Long, val state: String,
) {
    override fun equals(other: Any?) = other is ReportEntity && other.id == id && other.state == state
    override fun hashCode() = id.hashCode()
}

data class LevelCount(val level: String, val n: Int)
data class CategoryCount(val category: String, val n: Int)

@Dao
interface ScanDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(e: ScanEntity)
    @Query("SELECT * FROM scans WHERE id = :id") suspend fun get(id: String): ScanEntity?
    @Query("SELECT * FROM scans WHERE saved = 1 ORDER BY createdAt DESC LIMIT :limit") fun saved(limit: Int): Flow<List<ScanEntity>>
    @Query("UPDATE scans SET saved = :saved WHERE id = :id") suspend fun setSaved(id: String, saved: Boolean)
    @Query("DELETE FROM scans WHERE id = :id") suspend fun delete(id: String)
    @Query("DELETE FROM scans") suspend fun deleteAll()
    @Query("DELETE FROM scans WHERE saved = 0 AND createdAt < :before") suspend fun purge(before: Long)
    @Query("SELECT level, COUNT(*) AS n FROM scans WHERE saved = 1 GROUP BY level") fun levels(): Flow<List<LevelCount>>
    @Query("SELECT category, COUNT(*) AS n FROM scans WHERE saved = 1 AND category != 'none' GROUP BY category ORDER BY n DESC") fun categories(): Flow<List<CategoryCount>>
}

@Dao
interface AlertDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putAll(e: List<AlertEntity>)
    @Query("DELETE FROM alerts WHERE source = :source") suspend fun clear(source: String)
    @Transaction suspend fun replace(source: String, e: List<AlertEntity>) { clear(source); putAll(e) }
    @Query("SELECT * FROM alerts WHERE siteKey IN (:keys) AND siteKey != ''") suspend fun bySite(keys: List<String>): List<AlertEntity>
    @Query("SELECT * FROM alerts WHERE name LIKE '%' || :q || '%' OR website LIKE '%' || :q || '%' GROUP BY name ORDER BY name LIMIT 60") suspend fun search(q: String): List<AlertEntity>
    @Query("SELECT COUNT(DISTINCT name) FROM alerts") fun count(): Flow<Int>
    @Query("SELECT MAX(fetchedAt) FROM alerts") fun lastFetch(): Flow<Long?>
}

@Dao
interface ReportDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(e: ReportEntity)
    @Query("SELECT * FROM reports ORDER BY createdAt DESC") fun all(): Flow<List<ReportEntity>>
    @Query("SELECT * FROM reports WHERE state = 'QUEUED'") suspend fun queued(): List<ReportEntity>
    @Query("UPDATE reports SET state = :state WHERE id = :id") suspend fun setState(id: String, state: String)
    @Query("DELETE FROM reports") suspend fun deleteAll()
}

@Database(entities = [ScanEntity::class, AlertEntity::class, ReportEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scans(): ScanDao
    abstract fun alerts(): AlertDao
    abstract fun reports(): ReportDao
}
