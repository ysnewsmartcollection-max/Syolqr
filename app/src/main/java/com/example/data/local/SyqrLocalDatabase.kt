package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "local_saved_codes")
data class LocalSavedCodeEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val qrType: String,
    val codeFormat: String,
    val payload: String,
    val fgColorHex: String,
    val bgColorHex: String,
    val eccLevel: String,
    val favorite: Boolean,
    val encrypted: Boolean,
    val signed: Boolean,
    val syncedToCloud: Boolean,
    val updatedAtMs: Long
)

@Entity(tableName = "local_scan_history")
data class LocalScanHistoryEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val codeFormat: String,
    val qrType: String,
    val rawPayload: String,
    val securitySummary: String,
    val threatLevel: String,
    val favorite: Boolean,
    val syncedToCloud: Boolean,
    val scannedAtMs: Long
)

@Dao
interface LocalSavedCodeDao {
    @Query("SELECT * FROM local_saved_codes WHERE userId = :userId ORDER BY updatedAtMs DESC")
    fun observeSavedCodes(userId: String): Flow<List<LocalSavedCodeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(code: LocalSavedCodeEntity)

    @Query("UPDATE local_saved_codes SET favorite = :favorite, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateFavorite(id: String, favorite: Boolean, updatedAtMs: Long)

    @Query("DELETE FROM local_saved_codes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM local_saved_codes WHERE userId = :userId AND syncedToCloud = 0")
    suspend fun getUnsynced(userId: String): List<LocalSavedCodeEntity>
}

@Dao
interface LocalScanHistoryDao {
    @Query("SELECT * FROM local_scan_history WHERE userId = :userId ORDER BY scannedAtMs DESC")
    fun observeScanHistory(userId: String): Flow<List<LocalScanHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(scan: LocalScanHistoryEntity)

    @Query("UPDATE local_scan_history SET favorite = :favorite WHERE id = :id")
    suspend fun updateFavorite(id: String, favorite: Boolean)

    @Query("DELETE FROM local_scan_history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM local_scan_history WHERE userId = :userId AND syncedToCloud = 0")
    suspend fun getUnsynced(userId: String): List<LocalScanHistoryEntity>
}

@Database(
    entities = [LocalSavedCodeEntity::class, LocalScanHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SyqrLocalDatabase : RoomDatabase() {
    abstract fun savedCodeDao(): LocalSavedCodeDao
    abstract fun scanHistoryDao(): LocalScanHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: SyqrLocalDatabase? = null

        fun getInstance(context: Context): SyqrLocalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SyqrLocalDatabase::class.java,
                    "syqr_offline_cache.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
