package com.mikhaylacom.stbrepair.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "logs")
data class LogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val device: String,
    val action: String,
    val result: String,
    val status: String,
    val durationMs: Long,
    val message: String,
)

@Entity(tableName = "backups")
data class BackupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val partitionName: String,
    val fileName: String,
    val metaUri: String,
    val imageUri: String,
    val sizeBytes: Long,
    val sha256: String,
    val deviceModel: String,
    val deviceFingerprint: String,
    val status: String,
)

@Entity(tableName = "devices", primaryKeys = ["address"])
data class SavedDeviceEntity(
    val address: String,
    val port: Int,
    val label: String,
    val model: String,
    val fingerprint: String,
    val serial: String,
    val lastConnectedAt: Long,
)

@Dao
interface LogDao {
    @Insert
    suspend fun insert(entry: LogEntity): Long

    @Query("SELECT * FROM logs ORDER BY timestamp DESC LIMIT 500")
    fun observeLogs(): Flow<List<LogEntity>>

    @Query("DELETE FROM logs")
    suspend fun clear()

    @Query("SELECT * FROM logs ORDER BY timestamp ASC")
    suspend fun allLogs(): List<LogEntity>
}

@Dao
interface BackupDao {
    @Insert
    suspend fun insert(backup: BackupEntity): Long

    @Query("SELECT * FROM backups ORDER BY createdAt DESC LIMIT 100")
    fun observeBackups(): Flow<List<BackupEntity>>
}

@Dao
interface DeviceDao {
    @Query("SELECT * FROM devices ORDER BY lastConnectedAt DESC")
    fun observeDevices(): Flow<List<SavedDeviceEntity>>

    @Query("SELECT * FROM devices WHERE address = :address AND port = :port LIMIT 1")
    suspend fun find(address: String, port: Int): SavedDeviceEntity?

    @Insert
    suspend fun upsert(device: SavedDeviceEntity)

    @Query("DELETE FROM devices WHERE address = :address AND port = :port")
    suspend fun delete(address: String, port: Int)

    @Query("DELETE FROM devices")
    suspend fun clear()
}

@Database(
    entities = [LogEntity::class, BackupEntity::class, SavedDeviceEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun logDao(): LogDao
    abstract fun backupDao(): BackupDao
    abstract fun deviceDao(): DeviceDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "stb_repair.db",
                ).build().also { instance = it }
            }
        }
    }
}
