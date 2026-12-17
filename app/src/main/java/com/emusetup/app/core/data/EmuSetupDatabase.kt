package com.emusetup.app.core.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.emusetup.app.phase0.export.ReportSanitizer
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
@Entity(tableName = "operation_logs")
data class OperationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampIso: String,
    val category: String,      // MANIFEST | DEVICE | PROVIDER | DOWNLOAD | VERIFY | INSTALLER
    val emulatorId: String?,
    val level: String,         // INFO | WARN | ERROR | SUCCESS
    val message: String
)

@Entity(tableName = "emulator_install_state")
data class EmulatorInstallStateEntity(
    @PrimaryKey val emulatorId: String,
    val packageId: String,
    val variantId: String,
    val status: String,        // PENDING | DOWNLOADING | VERIFIED | INSTALLED | CANCELLED | CONFLICT | FAILED
    val downloadedApkPath: String?,
    val downloadedSha256: String?,
    val installedVersionName: String?,
    val appliedSchemaVersion: String?,
    val lastMessage: String?,
    val updatedAtIso: String,
    val downloadedReleaseTag: String? = null,
    val downloadedVersionCode: Long? = null
)

@Dao
interface OperationLogDao {
    @Insert
    suspend fun insert(entry: OperationLogEntity): Long

    @Query("SELECT * FROM operation_logs ORDER BY id DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<OperationLogEntity>>

    @Query("SELECT * FROM operation_logs ORDER BY id ASC")
    suspend fun getAllOrdered(): List<OperationLogEntity>

    @Query("DELETE FROM operation_logs")
    suspend fun clearAll()
}

@Dao
interface EmulatorInstallStateDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: EmulatorInstallStateEntity)

    @Query("SELECT * FROM emulator_install_state ORDER BY emulatorId ASC")
    fun observeAll(): Flow<List<EmulatorInstallStateEntity>>

    @Query("SELECT * FROM emulator_install_state WHERE emulatorId = :emulatorId LIMIT 1")
    suspend fun getById(emulatorId: String): EmulatorInstallStateEntity?
}

@Database(
    entities = [OperationLogEntity::class, EmulatorInstallStateEntity::class],
    version = 2,
    exportSchema = false
)
abstract class EmuSetupDatabase : RoomDatabase() {
    abstract fun operationLogDao(): OperationLogDao
    abstract fun installStateDao(): EmulatorInstallStateDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE emulator_install_state ADD COLUMN downloadedReleaseTag TEXT")
                db.execSQL("ALTER TABLE emulator_install_state ADD COLUMN downloadedVersionCode INTEGER")
            }
        }
    }
}

class OperationLogger(private val dao: OperationLogDao) {
    suspend fun log(
        category: String,
        level: String,
        message: String,
        emulatorId: String? = null
    ) {
        val clean = ReportSanitizer.sanitizeText(message, redactSdUuid = true)
        dao.insert(
            OperationLogEntity(
                timestampIso = Instant.now().toString(),
                category = category,
                emulatorId = emulatorId,
                level = level,
                message = clean
            )
        )
    }

    fun observeRecent(limit: Int = 200): Flow<List<OperationLogEntity>> = dao.observeRecent(limit)

    suspend fun exportSanitizedText(): String {
        val all = dao.getAllOrdered()
        return buildString {
            appendLine("# Emu Setup — Registro de Operaciones (sanitizado)")
            appendLine("# Total eventos: ${all.size}")
            all.forEach { e ->
                val target = e.emulatorId?.let { " [$it]" } ?: ""
                appendLine("${e.timestampIso} [${e.level}] (${e.category})$target ${ReportSanitizer.sanitizeText(e.message, redactSdUuid = true)}")
            }
        }
    }
}
