package com.emusetup.app.core.saves

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File

enum class SaveAccessMode {
    /** Acceso directo en almacenamiento compartido (Azahar, RetroArch, melonDS, Emulation/saves/). */
    DIRECT_SHARED,

    /** Almacenamiento privado Android/data inaccesible en Android 13+: usa carpeta de intercambio Emulation/saves/<emu>/. */
    ASSISTED_STAGING
}

enum class SaveBackupScope {
    BY_GAME,
    BY_EMULATOR,
    ALL
}

enum class SaveTargetOrigin {
    EMULATION_ROOT,
    PRIMARY_SHARED_ROOT
}

data class DetectedSaveFile(
    val file: File,
    val origin: SaveTargetOrigin,
    val relativePathFromOrigin: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

data class DetectedGameSave(
    val id: String,
    val emulatorId: String,
    val emulatorName: String,
    val gameTitle: String,
    val files: List<DetectedSaveFile>,
    val accessMode: SaveAccessMode
) {
    val totalBytes: Long get() = files.sumOf { it.sizeBytes }
    val lastModifiedMs: Long get() = files.maxOfOrNull { it.lastModifiedMs } ?: 0L
}

data class EmulatorSaveGroup(
    val emulatorId: String,
    val emulatorName: String,
    val packageId: String?,
    val accessMode: SaveAccessMode,
    val sourceFolders: List<String>,
    val stagingHint: String?,
    val games: List<DetectedGameSave>
) {
    val totalFiles: Int get() = games.sumOf { it.files.size }
    val totalBytes: Long get() = games.sumOf { it.totalBytes }
}

data class SaveScanReport(
    val emulationRootPath: String,
    val groups: List<EmulatorSaveGroup>
) {
    val totalGames: Int get() = groups.sumOf { it.games.size }
    val totalFiles: Int get() = groups.sumOf { it.totalFiles }
    val totalBytes: Long get() = groups.sumOf { it.totalBytes }
}

@Serializable
data class SaveArchiveEntry(
    @SerialName("archive_path") val archivePath: String,
    @SerialName("emulator_id") val emulatorId: String,
    @SerialName("game_title") val gameTitle: String,
    @SerialName("target_origin") val targetOrigin: String, // EMULATION_ROOT | PRIMARY_SHARED_ROOT
    @SerialName("relative_path") val relativePath: String,
    @SerialName("size_bytes") val sizeBytes: Long,
    val sha256: String
)

@Serializable
data class SaveBackupManifest(
    @SerialName("schema_version") val schemaVersion: String = "1.0",
    @SerialName("created_at_iso") val createdAtIso: String,
    val scope: String, // BY_GAME | BY_EMULATOR | ALL
    @SerialName("emulator_id") val emulatorId: String? = null,
    @SerialName("game_title") val gameTitle: String? = null,
    val entries: List<SaveArchiveEntry>
)

data class LocalSaveBackupItem(
    val file: File,
    val displayName: String,
    val relativePath: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

sealed interface SaveExportResult {
    data class Success(
        val zipFile: File,
        val sha256Hex: String,
        val fileCount: Int,
        val totalBytes: Long,
        val message: String
    ) : SaveExportResult

    data class Failure(val reason: String) : SaveExportResult
}

sealed interface SaveImportResult {
    data class Success(
        val restoredFiles: Int,
        val preOverwriteBackups: Int,
        val safetyBackupDir: String?,
        val message: String
    ) : SaveImportResult

    data class Failure(val reason: String) : SaveImportResult
}

data class PendingSaveExportRequest(
    val scope: SaveBackupScope,
    val emulatorId: String? = null,
    val gameId: String? = null,
    val suggestedFileName: String
)
