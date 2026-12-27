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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

/** A row from an official public alert list. siteKey is a site, or "tel:" and an international number. */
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

/** Something live protection warned about. ref is a scan id for messages and a package name for apps. */
@Entity(tableName = "events", indices = [Index("createdAt")])
data class EventEntity(@PrimaryKey val id: String, val kind: String, val label: String, val ref: String, val category: String, val level: String, val createdAt: Long)

data class SourceInfo(val source: String, val names: Int, val fetchedAt: Long)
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
    @Query("DELETE FROM scans WHERE saved = 0 AND createdAt < CASE WHEN origin = 'GUARD' THEN :alertsBefore ELSE :before END") suspend fun purge(before: Long, alertsBefore: Long)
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
    @Query("SELECT source, COUNT(DISTINCT name) AS names, MAX(fetchedAt) AS fetchedAt FROM alerts GROUP BY source") fun sources(): Flow<List<SourceInfo>>
    @Query("SELECT * FROM alerts WHERE addedOn != '' GROUP BY name ORDER BY addedOn DESC, name LIMIT :limit") fun newest(limit: Int): Flow<List<AlertEntity>>
}

@Dao
interface ReportDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(e: ReportEntity)
    @Query("SELECT * FROM reports ORDER BY createdAt DESC") fun all(): Flow<List<ReportEntity>>
    @Query("SELECT * FROM reports WHERE state = 'QUEUED'") suspend fun queued(): List<ReportEntity>
    @Query("UPDATE reports SET state = :state WHERE id = :id") suspend fun setState(id: String, state: String)
    @Query("DELETE FROM reports") suspend fun deleteAll()
}

@Dao
interface EventDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(e: EventEntity)
    @Query("SELECT * FROM events ORDER BY createdAt DESC LIMIT 50") fun recent(): Flow<List<EventEntity>>
    @Query("DELETE FROM events WHERE createdAt < :before") suspend fun purge(before: Long)
    @Query("DELETE FROM events") suspend fun deleteAll()
}

/** Version 2 added live protection alerts. Scans and reports from version 1 are kept. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `events` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `label` TEXT NOT NULL, `ref` TEXT NOT NULL, `category` TEXT NOT NULL, `level` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_events_createdAt` ON `events` (`createdAt`)")
    }
}

@Database(entities = [ScanEntity::class, AlertEntity::class, ReportEntity::class, EventEntity::class], version = 2, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scans(): ScanDao
    abstract fun alerts(): AlertDao
    abstract fun reports(): ReportDao
    abstract fun events(): EventDao
}
