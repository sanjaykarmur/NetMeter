package com.matrix.netmeter.data.archive

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert

/** A saved day/network. Its presence means "these rows are the complete copy of that day". */
@Entity(tableName = "archived_day", primaryKeys = ["epoch_day", "network"])
data class ArchivedDayEntity(
    @ColumnInfo(name = "epoch_day") val epochDay: Int,
    @ColumnInfo(name = "network") val network: Int,
    @ColumnInfo(name = "partial") val partial: Boolean,
    @ColumnInfo(name = "captured_at") val capturedAt: Long,
    @ColumnInfo(name = "zone_id") val zoneId: String,
)

@Entity(
    tableName = "archived_usage",
    primaryKeys = ["epoch_day", "network", "app_key", "state"],
    indices = [Index("app_key")],
)
data class ArchivedUsageEntity(
    @ColumnInfo(name = "epoch_day") val epochDay: Int,
    @ColumnInfo(name = "network") val network: Int,
    @ColumnInfo(name = "app_key") val appKey: String,
    @ColumnInfo(name = "state") val state: Int,
    @ColumnInfo(name = "rx_bytes") val rxBytes: Long,
    @ColumnInfo(name = "tx_bytes") val txBytes: Long,
)

@Entity(tableName = "app_identity")
data class AppIdentityEntity(
    @PrimaryKey @ColumnInfo(name = "app_key") val appKey: String,
    @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "label") val label: String,
    /** Newline-separated package names. */
    @ColumnInfo(name = "packages") val packages: String,
    @ColumnInfo(name = "is_system") val isSystem: Boolean,
    @ColumnInfo(name = "last_uid") val lastUid: Int,
    @ColumnInfo(name = "first_seen") val firstSeen: Long,
    @ColumnInfo(name = "last_seen") val lastSeen: Long,
)

data class ArchiveStats(
    @ColumnInfo(name = "days") val days: Int,
    @ColumnInfo(name = "first_day") val firstDay: Int?,
    @ColumnInfo(name = "last_day") val lastDay: Int?,
)

@Dao
abstract class ArchiveDao {

    @Query("SELECT * FROM archived_day")
    abstract suspend fun days(): List<ArchivedDayEntity>

    @Query("SELECT * FROM archived_usage")
    abstract suspend fun usage(): List<ArchivedUsageEntity>

    @Query("SELECT * FROM app_identity")
    abstract suspend fun identities(): List<AppIdentityEntity>

    @Query("SELECT * FROM app_identity WHERE app_key IN (:keys)")
    abstract suspend fun identities(keys: List<String>): List<AppIdentityEntity>

    @Query("SELECT COUNT(DISTINCT epoch_day) AS days, MIN(epoch_day) AS first_day, MAX(epoch_day) AS last_day FROM archived_day")
    abstract suspend fun stats(): ArchiveStats

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertDay(day: ArchivedDayEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertUsage(rows: List<ArchivedUsageEntity>)

    @Upsert
    abstract suspend fun upsertIdentities(identities: List<AppIdentityEntity>)

    /**
     * Saves one day/network and its rows atomically. Returns false (and writes nothing) if the
     * day was already saved, so concurrent writers can never save a day twice.
     */
    @Transaction
    open suspend fun saveDay(day: ArchivedDayEntity, rows: List<ArchivedUsageEntity>): Boolean {
        if (insertDay(day) == -1L) return false
        if (rows.isNotEmpty()) insertUsage(rows)
        return true
    }

    @Query("DELETE FROM archived_usage")
    protected abstract suspend fun clearUsage()

    @Query("DELETE FROM archived_day")
    protected abstract suspend fun clearDays()

    @Query("DELETE FROM app_identity")
    protected abstract suspend fun clearIdentities()

    @Transaction
    open suspend fun clearAll() {
        clearUsage()
        clearDays()
        clearIdentities()
    }
}

@Database(
    entities = [ArchivedDayEntity::class, ArchivedUsageEntity::class, AppIdentityEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class ArchiveDatabase : RoomDatabase() {
    abstract fun dao(): ArchiveDao

    companion object {
        fun create(context: Context): ArchiveDatabase =
            Room.databaseBuilder(context.applicationContext, ArchiveDatabase::class.java, "netmeter_history.db")
                .build()
    }
}
