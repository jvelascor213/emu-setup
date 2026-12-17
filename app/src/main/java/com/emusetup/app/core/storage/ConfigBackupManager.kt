package com.emusetup.app.core.storage

import com.emusetup.app.core.download.ResumableDownloader
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Serializable
data class BackupMetadata(
    val backupId: String,
    val createdAtIso: String,
    val emulatorId: String,
    val originalPath: String,
    val backupFilePath: String,
    val sha256: String,
    val sizeBytes: Long
)

sealed interface BackupResult {
    data class Created(val metadata: BackupMetadata) : BackupResult
    data object NotNeededTargetMissing : BackupResult
    data class BlockedPrivatePath(val reason: String) : BackupResult
    data class Failed(val reason: String) : BackupResult
}

sealed interface WriteWithBackupResult {
    data class Written(
        val targetPath: String,
        val backupCreated: BackupMetadata?
    ) : WriteWithBackupResult

    data class BlockedPrivatePath(val reason: String) : WriteWithBackupResult
    data class Failed(val reason: String) : WriteWithBackupResult
}

sealed interface RestoreResult {
    data class Restored(
        val originalPath: String,
        val verifiedSha256: String,
        val preRestoreBackup: BackupMetadata?
    ) : RestoreResult

    data class BlockedPrivatePath(val reason: String) : RestoreResult
    data class Failed(val reason: String) : RestoreResult
}

/**
 * Gestor de backups con marca de tiempo en `Emulation/backups/` y restauración verificada (RF-12).
 * Cumple PA-10 Opción A: bloquea explícitamente cualquier intento de respaldo/restauración en
 * `Android/data` o `/data/data`, declarando el límite de Android 13+.
 */
object ConfigBackupManager {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val timestampFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS")
        .withZone(ZoneOffset.UTC)

    fun isPrivateInaccessiblePath(path: String): Boolean {
        val norm = EmulationPaths.normalizePath(path).lowercase()
        return norm.contains("/android/data/") ||
            norm.endsWith("/android/data") ||
            norm.contains("/data/data/") ||
            norm.contains("/data/user/")
    }

    fun backupIfExists(
        emulationRoot: File,
        emulatorId: String,
        targetFile: File,
        now: Instant = Instant.now()
    ): BackupResult {
        val normTarget = EmulationPaths.normalizePath(targetFile.absolutePath)
        if (isPrivateInaccessiblePath(normTarget)) {
            return BackupResult.BlockedPrivatePath(
                "No se pueden respaldar configuraciones en Android/data ni /data/data por límites de Android 13+ ($normTarget)."
            )
        }
        if (!targetFile.exists() || !targetFile.isFile) {
            return BackupResult.NotNeededTargetMissing
        }

        return runCatching {
            val stamp = timestampFormatter.format(now)
            val backupId = "${stamp}_${emulatorId}_${targetFile.name}"
            val slotDir = File(EmulationPaths.backupsDir(emulationRoot), "$stamp/$emulatorId").apply { mkdirs() }
            val destBackup = File(slotDir, targetFile.name)
            targetFile.copyTo(destBackup, overwrite = true)

            val sha = ResumableDownloader.computeSha256(destBackup)
            val meta = BackupMetadata(
                backupId = backupId,
                createdAtIso = now.toString(),
                emulatorId = emulatorId,
                originalPath = normTarget,
                backupFilePath = EmulationPaths.normalizePath(destBackup.absolutePath),
                sha256 = sha,
                sizeBytes = destBackup.length()
            )
            File(slotDir, "${targetFile.name}.backup_meta.json").writeText(json.encodeToString(meta))
            BackupResult.Created(meta)
        }.getOrElse { err ->
            BackupResult.Failed("Error creando backup de ${targetFile.name}: ${err.message}")
        }
    }

    fun writeWithBackup(
        emulationRoot: File,
        emulatorId: String,
        targetFile: File,
        content: String,
        now: Instant = Instant.now()
    ): WriteWithBackupResult {
        val normTarget = EmulationPaths.normalizePath(targetFile.absolutePath)
        if (isPrivateInaccessiblePath(normTarget)) {
            return WriteWithBackupResult.BlockedPrivatePath(
                "No se puede escribir ni respaldar en Android/data ni /data/data ($normTarget)."
            )
        }

        val backupMeta: BackupMetadata? = when (val b = backupIfExists(emulationRoot, emulatorId, targetFile, now)) {
            is BackupResult.Created -> b.metadata
            BackupResult.NotNeededTargetMissing -> null
            is BackupResult.BlockedPrivatePath -> return WriteWithBackupResult.BlockedPrivatePath(b.reason)
            is BackupResult.Failed -> return WriteWithBackupResult.Failed(b.reason)
        }

        return runCatching {
            targetFile.parentFile?.mkdirs()
            val tmp = File(targetFile.parentFile, ".${targetFile.name}.tmp")
            tmp.writeText(content, Charsets.UTF_8)
            if (targetFile.exists()) targetFile.delete()
            if (!tmp.renameTo(targetFile)) {
                tmp.copyTo(targetFile, overwrite = true)
                tmp.delete()
            }
            WriteWithBackupResult.Written(normTarget, backupMeta)
        }.getOrElse { err ->
            WriteWithBackupResult.Failed("Error escribiendo ${targetFile.name}: ${err.message}")
        }
    }

    fun listBackups(emulationRoot: File): List<BackupMetadata> {
        val root = EmulationPaths.backupsDir(emulationRoot)
        if (!root.exists() || !root.isDirectory) return emptyList()
        return root.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".backup_meta.json") }
            .mapNotNull { metaFile ->
                runCatching { json.decodeFromString<BackupMetadata>(metaFile.readText()) }.getOrNull()
            }
            .sortedByDescending { it.createdAtIso }
            .toList()
    }

    fun restoreBackup(
        emulationRoot: File,
        metadata: BackupMetadata,
        now: Instant = Instant.now()
    ): RestoreResult {
        if (isPrivateInaccessiblePath(metadata.originalPath)) {
            return RestoreResult.BlockedPrivatePath(
                "No se puede restaurar en Android/data ni /data/data por límites de Android 13+."
            )
        }
        val backupFile = File(metadata.backupFilePath)
        if (!backupFile.exists() || !backupFile.isFile) {
            return RestoreResult.Failed("Archivo de backup no encontrado: ${metadata.backupFilePath}")
        }

        val actualSha = ResumableDownloader.computeSha256(backupFile)
        if (!actualSha.equals(metadata.sha256, ignoreCase = true)) {
            return RestoreResult.Failed("Integridad del backup comprometida (SHA-256 no coincide).")
        }

        val targetFile = File(metadata.originalPath)
        val preRestore: BackupMetadata? = if (targetFile.exists() && targetFile.isFile) {
            val currentSha = ResumableDownloader.computeSha256(targetFile)
            if (!currentSha.equals(actualSha, ignoreCase = true)) {
                when (val b = backupIfExists(emulationRoot, metadata.emulatorId, targetFile, now)) {
                    is BackupResult.Created -> b.metadata
                    else -> null
                }
            } else {
                null
            }
        } else {
            null
        }

        return runCatching {
            targetFile.parentFile?.mkdirs()
            backupFile.copyTo(targetFile, overwrite = true)
            RestoreResult.Restored(metadata.originalPath, actualSha, preRestore)
        }.getOrElse { err ->
            RestoreResult.Failed("Error restaurando backup: ${err.message}")
        }
    }
}
