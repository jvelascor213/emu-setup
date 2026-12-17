package com.emusetup.app.core.saves

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.emusetup.app.core.download.ResumableDownloader
import com.emusetup.app.core.storage.ConfigBackupManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Motor puro (JVM testeable) de escaneo, organización de carpetas, exportación ZIP con SHA-256
 * e importación segura con respaldo previo para saves de emuladores.
 */
object SaveBackupEngine {

    const val BACKUP_ROOT_FOLDER_NAME = "EmuSetup_Saves"
    const val MANIFEST_ENTRY_NAME = "save_manifest.json"

    private val timestampFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(ZoneOffset.UTC)
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    private val ndsSaveExts = setOf("sav", "dsv", "ml0", "ml1", "ml2", "ml3", "ml4", "ml5", "ml6", "ml7", "ml8", "ml9")
    private val retroSaveExts = setOf("srm", "sav", "mcr", "mcd", "state", "state0", "state1", "state2", "rtc", "eep", "fla", "sra")

    val orderedBackupSubdirs: List<String> = listOf(
        "azahar",
        "melonds",
        "retroarch",
        "eden",
        "peanuts",
        "banana",
        "cemu",
        "nethersx2",
        "full_snapshots"
    )

    val orderedStagingSubdirsInEmulationSaves: List<String> = listOf(
        "3ds",
        "nds",
        "psx",
        "gba",
        "retroarch",
        "eden",
        "peanuts",
        "banana",
        "cemu",
        "nethersx2"
    )

    fun ensureOrderedLocalBackupTree(backupBaseDir: File): File {
        val root = if (backupBaseDir.name.equals(BACKUP_ROOT_FOLDER_NAME, ignoreCase = true)) {
            backupBaseDir
        } else {
            File(backupBaseDir, BACKUP_ROOT_FOLDER_NAME)
        }
        root.mkdirs()
        orderedBackupSubdirs.forEach { File(root, it).mkdirs() }
        return root
    }

    fun ensureOrderedStagingTree(emulationRoot: File): File {
        val savesRoot = File(emulationRoot, "saves").apply { mkdirs() }
        orderedStagingSubdirsInEmulationSaves.forEach { File(savesRoot, it).mkdirs() }
        return savesRoot
    }

    fun scanSaves(
        emulationRoot: File,
        primarySharedRoot: File?
    ): SaveScanReport {
        val groups = listOf(
            scanAzahar(emulationRoot, primarySharedRoot),
            scanMelonDs(emulationRoot),
            scanRetroArch(emulationRoot, primarySharedRoot),
            scanAssistedEmulator(
                emulatorId = "eden",
                emulatorName = "Eden (Switch)",
                packageId = "dev.eden.eden_emulator",
                emulationRoot = emulationRoot,
                relDirs = listOf("saves/eden", "saves/switch"),
                hint = "Android 13+ protege Android/data. Exporta tus saves desde Eden hacia Emulation/saves/eden/ para respaldarlos y subirlos a Google Drive."
            ),
            scanAssistedEmulator(
                emulatorId = "peanuts",
                emulatorName = "Peanuts Native",
                packageId = "dev.nxnative.android.peanuts",
                emulationRoot = emulationRoot,
                relDirs = listOf("saves/peanuts"),
                hint = "Carpeta privada en Android/data. Exporta tus saves hacia Emulation/saves/peanuts/ para respaldarlos aquí."
            ),
            scanAssistedEmulator(
                emulatorId = "banana",
                emulatorName = "Banana Native",
                packageId = "dev.bananative.android",
                emulationRoot = emulationRoot,
                relDirs = listOf("saves/banana"),
                hint = "Carpeta privada en Android/data. Exporta tus saves hacia Emulation/saves/banana/ para respaldarlos aquí."
            ),
            scanAssistedEmulator(
                emulatorId = "cemu",
                emulatorName = "Cemu Dual Screen (Wii U)",
                packageId = "info.cemu.cemu",
                emulationRoot = emulationRoot,
                relDirs = listOf("saves/cemu", "saves/wiiu"),
                hint = "Carpeta privada en Android/data. Usa la carpeta compartida Emulation/saves/cemu/ para exportar/importar respaldos de Wii U."
            ),
            scanAssistedEmulator(
                emulatorId = "nethersx2",
                emulatorName = "NetherSX2 (PS2)",
                packageId = "xyz.aethersx2.android",
                emulationRoot = emulationRoot,
                relDirs = listOf("saves/nethersx2", "saves/ps2"),
                hint = "NetherSX2 guarda memcards en almacenamiento privado. Usa 'Transferir datos / Exportar Memory Cards' hacia Emulation/saves/nethersx2/."
            )
        )
        return SaveScanReport(
            emulationRootPath = emulationRoot.absolutePath,
            groups = groups
        )
    }

    private fun scanAzahar(emulationRoot: File, primarySharedRoot: File?): EmulatorSaveGroup {
        val gamesByTitle = linkedMapOf<String, MutableList<DetectedSaveFile>>()
        val dirs = mutableListOf<String>()

        // 1) Carpeta nativa compartida de Azahar (/sdcard/Azahar/sdmc/Nintendo 3DS/.../title/<high>/<low>/data/)
        if (primarySharedRoot != null) {
            val azSdmc = File(primarySharedRoot, "Azahar/sdmc")
            dirs += azSdmc.absolutePath
            if (azSdmc.isDirectory) {
                azSdmc.walkTopDown().filter { it.isFile && !it.name.startsWith(".") }.forEach { f ->
                    val rel = f.relativeTo(primarySharedRoot).path.replace('\\', '/')
                    val titleIdMatch = Regex("""title/([0-9a-fA-F]{8})/([0-9a-fA-F]{8})""").find(rel)
                    val gameKey = if (titleIdMatch != null) {
                        "3DS_${titleIdMatch.groupValues[1].uppercase()}_${titleIdMatch.groupValues[2].uppercase()}"
                    } else {
                        f.parentFile?.name?.ifBlank { "Azahar_SDMC" } ?: "Azahar_SDMC"
                    }
                    gamesByTitle.getOrPut(gameKey) { mutableListOf() }.add(
                        DetectedSaveFile(f, SaveTargetOrigin.PRIMARY_SHARED_ROOT, rel, f.length(), f.lastModified())
                    )
                }
            }
        }

        // 2) Emulation/saves/3ds/
        val shared3ds = File(emulationRoot, "saves/3ds")
        dirs += shared3ds.absolutePath
        collectFilesGroupedByGame(shared3ds, emulationRoot, SaveTargetOrigin.EMULATION_ROOT, null, gamesByTitle)

        return EmulatorSaveGroup(
            emulatorId = "azahar",
            emulatorName = "Azahar (3DS)",
            packageId = "org.azahar_emu.azahar",
            accessMode = SaveAccessMode.DIRECT_SHARED,
            sourceFolders = dirs,
            stagingHint = null,
            games = gamesByTitle.entries.map { (title, list) ->
                DetectedGameSave(
                    id = "azahar::$title",
                    emulatorId = "azahar",
                    emulatorName = "Azahar (3DS)",
                    gameTitle = title,
                    files = list.sortedBy { it.relativePathFromOrigin },
                    accessMode = SaveAccessMode.DIRECT_SHARED
                )
            }.sortedBy { it.gameTitle.lowercase() }
        )
    }

    private fun scanMelonDs(emulationRoot: File): EmulatorSaveGroup {
        val gamesByTitle = linkedMapOf<String, MutableList<DetectedSaveFile>>()
        val ndsSaves = File(emulationRoot, "saves/nds")
        val ndsRoms = File(emulationRoot, "roms/nds")

        collectFilesGroupedByGame(ndsSaves, emulationRoot, SaveTargetOrigin.EMULATION_ROOT, null, gamesByTitle)
        collectFilesGroupedByGame(ndsRoms, emulationRoot, SaveTargetOrigin.EMULATION_ROOT, ndsSaveExts, gamesByTitle)

        return EmulatorSaveGroup(
            emulatorId = "melonds",
            emulatorName = "melonDS / WatermelonDS (NDS)",
            packageId = "me.magnum.melonds.nightly",
            accessMode = SaveAccessMode.DIRECT_SHARED,
            sourceFolders = listOf(ndsSaves.absolutePath, ndsRoms.absolutePath),
            stagingHint = null,
            games = gamesByTitle.entries.map { (title, list) ->
                DetectedGameSave(
                    id = "melonds::$title",
                    emulatorId = "melonds",
                    emulatorName = "melonDS / WatermelonDS (NDS)",
                    gameTitle = title,
                    files = list.sortedBy { it.relativePathFromOrigin },
                    accessMode = SaveAccessMode.DIRECT_SHARED
                )
            }.sortedBy { it.gameTitle.lowercase() }
        )
    }

    private fun scanRetroArch(emulationRoot: File, primarySharedRoot: File?): EmulatorSaveGroup {
        val gamesByTitle = linkedMapOf<String, MutableList<DetectedSaveFile>>()
        val dirs = mutableListOf<String>()

        if (primarySharedRoot != null) {
            val raSaves = File(primarySharedRoot, "RetroArch/saves")
            val raStates = File(primarySharedRoot, "RetroArch/states")
            dirs += raSaves.absolutePath
            dirs += raStates.absolutePath
            collectFilesGroupedByGame(raSaves, primarySharedRoot, SaveTargetOrigin.PRIMARY_SHARED_ROOT, null, gamesByTitle)
            collectFilesGroupedByGame(raStates, primarySharedRoot, SaveTargetOrigin.PRIMARY_SHARED_ROOT, null, gamesByTitle)
        }

        val emuRaDirs = listOf("saves/retroarch", "saves/psx", "saves/gba", "states")
        for (rel in emuRaDirs) {
            val dir = File(emulationRoot, rel)
            dirs += dir.absolutePath
            collectFilesGroupedByGame(dir, emulationRoot, SaveTargetOrigin.EMULATION_ROOT, null, gamesByTitle)
        }
        // Archivos sueltos directamente en Emulation/saves/ (sin subcarpeta)
        val rootSaves = File(emulationRoot, "saves")
        rootSaves.listFiles()?.filter { it.isFile && !it.name.startsWith(".") }?.forEach { f ->
            if (f.extension.lowercase() in retroSaveExts) {
                val rel = f.relativeTo(emulationRoot).path.replace('\\', '/')
                val title = f.nameWithoutExtension.ifBlank { f.name }
                gamesByTitle.getOrPut(title) { mutableListOf() }.add(
                    DetectedSaveFile(f, SaveTargetOrigin.EMULATION_ROOT, rel, f.length(), f.lastModified())
                )
            }
        }

        return EmulatorSaveGroup(
            emulatorId = "retroarch",
            emulatorName = "RetroArch",
            packageId = "com.retroarch.aarch64",
            accessMode = SaveAccessMode.DIRECT_SHARED,
            sourceFolders = dirs,
            stagingHint = null,
            games = gamesByTitle.entries.map { (title, list) ->
                DetectedGameSave(
                    id = "retroarch::$title",
                    emulatorId = "retroarch",
                    emulatorName = "RetroArch",
                    gameTitle = title,
                    files = list.sortedBy { it.relativePathFromOrigin },
                    accessMode = SaveAccessMode.DIRECT_SHARED
                )
            }.sortedBy { it.gameTitle.lowercase() }
        )
    }

    private fun scanAssistedEmulator(
        emulatorId: String,
        emulatorName: String,
        packageId: String,
        emulationRoot: File,
        relDirs: List<String>,
        hint: String
    ): EmulatorSaveGroup {
        val gamesByTitle = linkedMapOf<String, MutableList<DetectedSaveFile>>()
        val dirs = relDirs.map { File(emulationRoot, it) }
        dirs.forEach { dir ->
            collectFilesGroupedByGame(dir, emulationRoot, SaveTargetOrigin.EMULATION_ROOT, null, gamesByTitle)
        }
        return EmulatorSaveGroup(
            emulatorId = emulatorId,
            emulatorName = emulatorName,
            packageId = packageId,
            accessMode = SaveAccessMode.ASSISTED_STAGING,
            sourceFolders = dirs.map { it.absolutePath },
            stagingHint = hint,
            games = gamesByTitle.entries.map { (title, list) ->
                DetectedGameSave(
                    id = "$emulatorId::$title",
                    emulatorId = emulatorId,
                    emulatorName = emulatorName,
                    gameTitle = title,
                    files = list.sortedBy { it.relativePathFromOrigin },
                    accessMode = SaveAccessMode.ASSISTED_STAGING
                )
            }.sortedBy { it.gameTitle.lowercase() }
        )
    }

    private fun collectFilesGroupedByGame(
        dir: File,
        originRoot: File,
        origin: SaveTargetOrigin,
        allowedExtensions: Set<String>?,
        sink: MutableMap<String, MutableList<DetectedSaveFile>>
    ) {
        if (!dir.isDirectory) return
        dir.walkTopDown().filter { it.isFile && !it.name.startsWith(".") }.forEach { f ->
            if (allowedExtensions != null && f.extension.lowercase() !in allowedExtensions) return@forEach
            val relFromDir = f.relativeTo(dir).path.replace('\\', '/')
            val gameTitle = if (relFromDir.contains('/')) {
                relFromDir.substringBefore('/')
            } else {
                f.nameWithoutExtension.ifBlank { f.name }
            }
            val relFromOrigin = f.relativeTo(originRoot).path.replace('\\', '/')
            sink.getOrPut(gameTitle) { mutableListOf() }.add(
                DetectedSaveFile(f, origin, relFromOrigin, f.length(), f.lastModified())
            )
        }
    }

    /**
     * Construye la ruta ordenada destino dentro de `<backupRoot>/EmuSetup_Saves/...`.
     */
    fun resolveOrderedLocalZipTarget(
        backupBaseDir: File,
        scope: SaveBackupScope,
        emulatorId: String?,
        gameTitle: String?,
        now: Instant = Instant.now()
    ): File {
        val root = ensureOrderedLocalBackupTree(backupBaseDir)
        val ts = timestampFormatter.format(now)
        return when (scope) {
            SaveBackupScope.BY_GAME -> {
                val safeEmu = sanitizeSegment(emulatorId ?: "unknown")
                val safeGame = sanitizeSegment(gameTitle ?: "game")
                val dir = File(root, "$safeEmu/$safeGame").apply { mkdirs() }
                File(dir, "${ts}_${safeGame}.zip")
            }
            SaveBackupScope.BY_EMULATOR -> {
                val safeEmu = sanitizeSegment(emulatorId ?: "unknown")
                val dir = File(root, safeEmu).apply { mkdirs() }
                File(dir, "${ts}_${safeEmu}_all_saves.zip")
            }
            SaveBackupScope.ALL -> {
                val dir = File(root, "full_snapshots").apply { mkdirs() }
                File(dir, "${ts}_all_saves.zip")
            }
        }
    }

    fun suggestedZipFileName(
        scope: SaveBackupScope,
        emulatorId: String?,
        gameTitle: String?,
        now: Instant = Instant.now()
    ): String {
        val ts = timestampFormatter.format(now)
        return when (scope) {
            SaveBackupScope.BY_GAME -> "${ts}_${sanitizeSegment(emulatorId ?: "emu")}_${sanitizeSegment(gameTitle ?: "game")}.zip"
            SaveBackupScope.BY_EMULATOR -> "${ts}_${sanitizeSegment(emulatorId ?: "emu")}_saves.zip"
            SaveBackupScope.ALL -> "${ts}_EmuSetup_all_saves.zip"
        }
    }

    /**
     * Exporta los juegos seleccionados a un ZIP ordenado con `save_manifest.json` y SHA-256 por archivo.
     */
    fun exportGamesToZip(
        targetZipFile: File,
        scope: SaveBackupScope,
        selectedGames: List<DetectedGameSave>,
        emulatorId: String? = null,
        gameTitle: String? = null,
        now: Instant = Instant.now()
    ): SaveExportResult {
        val allEntries = selectedGames.flatMap { game ->
            game.files.map { file -> game to file }
        }
        if (allEntries.isEmpty()) {
            return SaveExportResult.Failure("No hay archivos de guardado detectados para exportar en esta selección.")
        }

        targetZipFile.parentFile?.mkdirs()
        val tempFile = File(targetZipFile.parentFile, "${targetZipFile.name}.tmp")

        return try {
            val manifestEntries = mutableListOf<SaveArchiveEntry>()
            val usedArchivePaths = mutableSetOf<String>()

            ZipOutputStream(BufferedOutputStream(tempFile.outputStream())).use { zos ->
                for ((game, sf) in allEntries) {
                    if (!sf.file.isFile) continue
                    val safeEmu = sanitizeSegment(game.emulatorId)
                    val safeGame = sanitizeSegment(game.gameTitle)
                    val cleanRel = sf.relativePathFromOrigin.trimStart('/').replace('\\', '/')
                    var archivePath = "$safeEmu/$safeGame/$cleanRel"
                    var suffix = 1
                    while (!usedArchivePaths.add(archivePath)) {
                        archivePath = "$safeEmu/$safeGame/${suffix++}_$cleanRel"
                    }

                    val sha = ResumableDownloader.computeSha256(sf.file)
                    zos.putNextEntry(ZipEntry(archivePath))
                    sf.file.inputStream().use { it.copyTo(zos, 64 * 1024) }
                    zos.closeEntry()

                    manifestEntries += SaveArchiveEntry(
                        archivePath = archivePath,
                        emulatorId = game.emulatorId,
                        gameTitle = game.gameTitle,
                        targetOrigin = sf.origin.name,
                        relativePath = cleanRel,
                        sizeBytes = sf.file.length(),
                        sha256 = sha
                    )
                }

                val manifest = SaveBackupManifest(
                    createdAtIso = now.toString(),
                    scope = scope.name,
                    emulatorId = emulatorId,
                    gameTitle = gameTitle,
                    entries = manifestEntries
                )
                val manifestBytes = json.encodeToString(manifest).toByteArray(Charsets.UTF_8)
                zos.putNextEntry(ZipEntry(MANIFEST_ENTRY_NAME))
                zos.write(manifestBytes)
                zos.closeEntry()
            }

            if (targetZipFile.exists()) targetZipFile.delete()
            if (!tempFile.renameTo(targetZipFile)) {
                tempFile.copyTo(targetZipFile, overwrite = true)
                tempFile.delete()
            }

            val zipSha = ResumableDownloader.computeSha256(targetZipFile)
            SaveExportResult.Success(
                zipFile = targetZipFile,
                sha256Hex = zipSha,
                fileCount = manifestEntries.size,
                totalBytes = targetZipFile.length(),
                message = "Respaldo creado: ${targetZipFile.name} (${manifestEntries.size} archivo(s), SHA-256 ${zipSha.take(12)}...)."
            )
        } catch (t: Throwable) {
            tempFile.delete()
            SaveExportResult.Failure("Error exportando saves: ${t.message}")
        }
    }

    /**
     * Importa un paquete ZIP generado por Emu Setup:
     * 1) Valida `save_manifest.json` y rechaza Zip Slip o rutas privadas (`Android/data`, `/data/data`).
     * 2) Verifica SHA-256 de CADA archivo en memoria/staging antes de tocar el destino real.
     * 3) Crea un respaldo de seguridad automático en `Emulation/backups/saves/<timestamp>/` antes de sobrescribir.
     */
    fun importFromZipStream(
        zipStream: InputStream,
        emulationRoot: File,
        primarySharedRoot: File?,
        now: Instant = Instant.now()
    ): SaveImportResult {
        val tempExtractDir = File(emulationRoot, "backups/.save_import_tmp_${now.toEpochMilli()}")
        return try {
            tempExtractDir.mkdirs()
            var manifest: SaveBackupManifest? = null
            val extractedByArchivePath = mutableMapOf<String, File>()

            ZipInputStream(BufferedInputStream(zipStream)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.isDirectory) {
                        zis.closeEntry()
                        continue
                    }
                    val entryName = entry.name.replace('\\', '/').trimStart('/')
                    if (entryName.contains("..") || entryName.startsWith("/")) {
                        return SaveImportResult.Failure("Archivo ZIP rechazado por seguridad (ruta inválida: $entryName).")
                    }
                    if (entryName == MANIFEST_ENTRY_NAME) {
                        val baos = ByteArrayOutputStream()
                        zis.copyTo(baos)
                        manifest = json.decodeFromString<SaveBackupManifest>(baos.toString("UTF-8"))
                    } else {
                        val staged = File(tempExtractDir, "entry_${extractedByArchivePath.size}.bin")
                        staged.outputStream().use { out -> zis.copyTo(out, 64 * 1024) }
                        extractedByArchivePath[entryName] = staged
                    }
                    zis.closeEntry()
                }
            }

            val parsedManifest = manifest
                ?: return SaveImportResult.Failure("El ZIP no contiene '$MANIFEST_ENTRY_NAME' válido de Emu Setup.")

            if (parsedManifest.entries.isEmpty()) {
                return SaveImportResult.Failure("El backup no contiene archivos de guardado para importar.")
            }

            // Fase 1: Validar todas las rutas y hashes SHA-256 ANTES de escribir ningún archivo final
            val plannedTargets = mutableListOf<Pair<File, File>>() // staged -> destination
            for (item in parsedManifest.entries) {
                val rel = item.relativePath.replace('\\', '/').trimStart('/')
                if (rel.isBlank() || rel.contains("..") || rel.startsWith("/")) {
                    return SaveImportResult.Failure("Ruta relativa peligrosa rechazada: ${item.relativePath}")
                }
                val baseRoot = when (item.targetOrigin) {
                    SaveTargetOrigin.PRIMARY_SHARED_ROOT.name -> primarySharedRoot
                        ?: return SaveImportResult.Failure("Se requiere acceso al almacenamiento principal para restaurar ${item.relativePath}.")
                    else -> emulationRoot
                }
                val dest = File(baseRoot, rel)
                val canonicalBase = baseRoot.canonicalPath
                val canonicalDest = dest.canonicalPath
                if (!canonicalDest.startsWith(canonicalBase)) {
                    return SaveImportResult.Failure("Ruta fuera de la raíz permitida rechazada: ${item.relativePath}")
                }
                if (ConfigBackupManager.isPrivateInaccessiblePath(dest.absolutePath)) {
                    return SaveImportResult.Failure("Escritura bloqueada en ruta privada de Android: ${dest.absolutePath}")
                }
                val staged = extractedByArchivePath[item.archivePath]
                    ?: return SaveImportResult.Failure("Falta el archivo '${item.archivePath}' declarado en el manifiesto del ZIP.")
                val actualSha = ResumableDownloader.computeSha256(staged)
                if (!actualSha.equals(item.sha256, ignoreCase = true)) {
                    return SaveImportResult.Failure("Integridad fallida (SHA-256 incorrecto) en '${item.archivePath}'. Importación cancelada sin modificar tus saves.")
                }
                plannedTargets += staged to dest
            }

            // Fase 2: Backup previo automático de cualquier save existente + escritura verificada
            val ts = timestampFormatter.format(now)
            val safetyDir = File(emulationRoot, "backups/saves/$ts")
            var backedUpCount = 0
            var restoredCount = 0

            for ((staged, dest) in plannedTargets) {
                if (dest.isFile) {
                    val backupTarget = File(safetyDir, "${backedUpCount}_${dest.name}")
                    backupTarget.parentFile?.mkdirs()
                    dest.copyTo(backupTarget, overwrite = true)
                    backedUpCount++
                }
                dest.parentFile?.mkdirs()
                staged.copyTo(dest, overwrite = true)
                restoredCount++
            }

            SaveImportResult.Success(
                restoredFiles = restoredCount,
                preOverwriteBackups = backedUpCount,
                safetyBackupDir = if (backedUpCount > 0) safetyDir.absolutePath else null,
                message = "Importados $restoredCount archivo(s) verificados por SHA-256" +
                    if (backedUpCount > 0) " ($backedUpCount respaldo(s) previo(s) guardados en Emulation/backups/saves/$ts)." else "."
            )
        } catch (t: Throwable) {
            SaveImportResult.Failure("Error importando backup ZIP: ${t.message}")
        } finally {
            tempExtractDir.deleteRecursively()
        }
    }

    fun listLocalBackups(backupBaseDir: File): List<LocalSaveBackupItem> {
        val root = if (backupBaseDir.name.equals(BACKUP_ROOT_FOLDER_NAME, ignoreCase = true)) {
            backupBaseDir
        } else {
            File(backupBaseDir, BACKUP_ROOT_FOLDER_NAME)
        }
        if (!root.isDirectory) return emptyList()
        return root.walkTopDown()
            .filter { it.isFile && it.extension.equals("zip", ignoreCase = true) }
            .map { f ->
                LocalSaveBackupItem(
                    file = f,
                    displayName = f.name,
                    relativePath = f.relativeTo(root).path.replace('\\', '/'),
                    sizeBytes = f.length(),
                    lastModifiedMs = f.lastModified()
                )
            }
            .sortedByDescending { it.lastModifiedMs }
            .toList()
    }

    internal fun sanitizeSegment(raw: String): String =
        raw.trim()
            .replace(Regex("""[^A-Za-z0-9._ -]"""), "_")
            .replace(Regex("""\s+"""), "_")
            .trim('_')
            .take(64)
            .ifBlank { "save" }
}

@Singleton
class AndroidSaveBackupManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getCustomLocalTreeUri(): String? = prefs.getString(KEY_CUSTOM_TREE_URI, null)

    fun setCustomLocalTreeUri(uriString: String?) {
        prefs.edit().putString(KEY_CUSTOM_TREE_URI, uriString).apply()
    }

    suspend fun scan(emulationRoot: File, primarySharedRoot: File?): SaveScanReport =
        withContext(Dispatchers.IO) {
            SaveBackupEngine.ensureOrderedStagingTree(emulationRoot)
            SaveBackupEngine.scanSaves(emulationRoot, primarySharedRoot)
        }

    suspend fun ensureOrderedFolders(emulationRoot: File): File = withContext(Dispatchers.IO) {
        SaveBackupEngine.ensureOrderedStagingTree(emulationRoot)
        SaveBackupEngine.ensureOrderedLocalBackupTree(File(emulationRoot, "saves_backups"))
    }

    suspend fun listLocalBackups(emulationRoot: File): List<LocalSaveBackupItem> =
        withContext(Dispatchers.IO) {
            SaveBackupEngine.listLocalBackups(File(emulationRoot, "saves_backups"))
        }

    suspend fun exportToLocalOrCustomDir(
        emulationRoot: File,
        scope: SaveBackupScope,
        selectedGames: List<DetectedGameSave>,
        emulatorId: String? = null,
        gameTitle: String? = null
    ): SaveExportResult = withContext(Dispatchers.IO) {
        val localTarget = SaveBackupEngine.resolveOrderedLocalZipTarget(
            backupBaseDir = File(emulationRoot, "saves_backups"),
            scope = scope,
            emulatorId = emulatorId,
            gameTitle = gameTitle
        )
        val res = SaveBackupEngine.exportGamesToZip(
            targetZipFile = localTarget,
            scope = scope,
            selectedGames = selectedGames,
            emulatorId = emulatorId,
            gameTitle = gameTitle
        )
        if (res is SaveExportResult.Success) {
            // Si el usuario eligió un directorio aparte vía SAF (local/microSD), también replica la jerarquía ordenada allí
            val customUriStr = getCustomLocalTreeUri()
            if (!customUriStr.isNullOrBlank()) {
                val mirrorOk = runCatching {
                    copyOrderedZipToSafTree(
                        treeUri = Uri.parse(customUriStr),
                        zipFile = res.zipFile,
                        scope = scope,
                        emulatorId = emulatorId,
                        gameTitle = gameTitle
                    )
                }.getOrDefault(false)
                if (mirrorOk) {
                    return@withContext res.copy(
                        message = "${res.message} Copiado también al directorio aparte elegido."
                    )
                }
            }
        }
        res
    }

    /**
     * Genera el ZIP y lo escribe directamente en un Uri de SAF (`ACTION_CREATE_DOCUMENT`),
     * permitiendo guardar directo en Google Drive con la sesión ya abierta del usuario.
     */
    suspend fun exportToDocumentUri(
        destinationUri: Uri,
        scope: SaveBackupScope,
        selectedGames: List<DetectedGameSave>,
        emulatorId: String? = null,
        gameTitle: String? = null
    ): SaveExportResult = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "save_cloud_staging").apply { mkdirs() }
        val fileName = SaveBackupEngine.suggestedZipFileName(scope, emulatorId, gameTitle)
        val tempZip = File(tempDir, fileName)
        try {
            val res = SaveBackupEngine.exportGamesToZip(
                targetZipFile = tempZip,
                scope = scope,
                selectedGames = selectedGames,
                emulatorId = emulatorId,
                gameTitle = gameTitle
            )
            if (res !is SaveExportResult.Success) return@withContext res

            val out: OutputStream = context.contentResolver.openOutputStream(destinationUri)
                ?: return@withContext SaveExportResult.Failure("No se pudo abrir el destino seleccionado para escritura.")
            out.use { output ->
                tempZip.inputStream().use { it.copyTo(output, 64 * 1024) }
                output.flush()
            }
            res.copy(message = "Guardado en Google Drive / destino elegido (${res.fileCount} archivo(s), SHA-256 ${res.sha256Hex.take(12)}...).")
        } catch (t: Throwable) {
            SaveExportResult.Failure("Error escribiendo en destino seleccionado: ${t.message}")
        } finally {
            tempZip.delete()
        }
    }

    /**
     * Genera un ZIP listo para compartir mediante Android Share Sheet (`FileProvider` + `ACTION_SEND`).
     */
    suspend fun prepareShareableZip(
        scope: SaveBackupScope,
        selectedGames: List<DetectedGameSave>,
        emulatorId: String? = null,
        gameTitle: String? = null
    ): Pair<SaveExportResult, Uri?> = withContext(Dispatchers.IO) {
        val shareDir = File(context.cacheDir, "save_shares").apply { mkdirs() }
        val fileName = SaveBackupEngine.suggestedZipFileName(scope, emulatorId, gameTitle)
        val target = File(shareDir, fileName)
        val res = SaveBackupEngine.exportGamesToZip(
            targetZipFile = target,
            scope = scope,
            selectedGames = selectedGames,
            emulatorId = emulatorId,
            gameTitle = gameTitle
        )
        if (res is SaveExportResult.Success) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", res.zipFile)
            res to uri
        } else {
            res to null
        }
    }

    fun getShareUriForExistingFile(file: File): Uri {
        val shareDir = File(context.cacheDir, "save_shares").apply { mkdirs() }
        val copy = File(shareDir, file.name)
        file.copyTo(copy, overwrite = true)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", copy)
    }

    suspend fun importFromDocumentUri(
        sourceUri: Uri,
        emulationRoot: File,
        primarySharedRoot: File?
    ): SaveImportResult = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(sourceUri)
            ?: return@withContext SaveImportResult.Failure("No se pudo abrir el archivo ZIP seleccionado.")
        input.use { stream ->
            SaveBackupEngine.importFromZipStream(stream, emulationRoot, primarySharedRoot)
        }
    }

    suspend fun importFromLocalFile(
        zipFile: File,
        emulationRoot: File,
        primarySharedRoot: File?
    ): SaveImportResult = withContext(Dispatchers.IO) {
        if (!zipFile.isFile) return@withContext SaveImportResult.Failure("No existe el archivo ${zipFile.name}.")
        zipFile.inputStream().use { stream ->
            SaveBackupEngine.importFromZipStream(stream, emulationRoot, primarySharedRoot)
        }
    }

    private fun copyOrderedZipToSafTree(
        treeUri: Uri,
        zipFile: File,
        scope: SaveBackupScope,
        emulatorId: String?,
        gameTitle: String?
    ): Boolean {
        val treeRoot = DocumentFile.fromTreeUri(context, treeUri) ?: return false
        val savesRoot = findOrCreateDir(treeRoot, SaveBackupEngine.BACKUP_ROOT_FOLDER_NAME) ?: return false
        val targetDir = when (scope) {
            SaveBackupScope.BY_GAME -> {
                val emuDir = findOrCreateDir(savesRoot, SaveBackupEngine.sanitizeSegment(emulatorId ?: "unknown")) ?: return false
                findOrCreateDir(emuDir, SaveBackupEngine.sanitizeSegment(gameTitle ?: "game")) ?: return false
            }
            SaveBackupScope.BY_EMULATOR -> findOrCreateDir(savesRoot, SaveBackupEngine.sanitizeSegment(emulatorId ?: "unknown")) ?: return false
            SaveBackupScope.ALL -> findOrCreateDir(savesRoot, "full_snapshots") ?: return false
        }
        val docFile = targetDir.createFile("application/zip", zipFile.name) ?: return false
        val out = context.contentResolver.openOutputStream(docFile.uri) ?: return false
        out.use { output ->
            zipFile.inputStream().use { it.copyTo(output, 64 * 1024) }
            output.flush()
        }
        return true
    }

    private fun findOrCreateDir(parent: DocumentFile, name: String): DocumentFile? =
        parent.findFile(name)?.takeIf { it.isDirectory } ?: parent.createDirectory(name)

    companion object {
        private const val PREFS_NAME = "emu_setup_saves_prefs"
        private const val KEY_CUSTOM_TREE_URI = "custom_saves_tree_uri"
    }
}
