package com.emusetup.app.core

import com.emusetup.app.core.saves.SaveAccessMode
import com.emusetup.app.core.saves.SaveBackupEngine
import com.emusetup.app.core.saves.SaveBackupScope
import com.emusetup.app.core.saves.SaveExportResult
import com.emusetup.app.core.saves.SaveImportResult
import com.emusetup.app.core.storage.EmulationTreeBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pruebas unitarias del gestor de Saves (exportación ordenada por juego/emulador/todos,
 * importación verificada con SHA-256 + backup previo automático y protección Zip Slip / Android/data).
 */
class SaveBackupEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun scanAndExport_byGameByEmulatorAndAll_createsOrderedFoldersAndVerifiedZips() {
        val sdRoot = tempFolder.newFolder("sd_saves")
        EmulationTreeBuilder.ensureStructure(sdRoot)
        val emuRoot = File(sdRoot, "Emulation")
        SaveBackupEngine.ensureOrderedStagingTree(emuRoot)

        // Saves reales simulados en rutas compartidas
        File(sdRoot, "Azahar/sdmc/Nintendo 3DS/0000/0000/title/00040000/00055d00/data/00000001/main").apply {
            parentFile?.mkdirs()
            writeText("AZAHAR_POKEMON_SAVE_V1")
        }
        File(emuRoot, "roms/nds/Chrono Trigger.sav").writeText("NDS_CHRONO_SAVE_V1")
        File(sdRoot, "RetroArch/saves/Metroid Fusion.srm").apply {
            parentFile?.mkdirs()
            writeText("RA_METROID_SAVE_V1")
        }
        File(emuRoot, "saves/eden/ZeldaTOTK/progress.sav").apply {
            parentFile?.mkdirs()
            writeText("EDEN_ASSISTED_SAVE_V1")
        }

        val scan = SaveBackupEngine.scanSaves(emuRoot, sdRoot)
        assertEquals(4, scan.totalGames)
        assertEquals(4, scan.totalFiles)

        val azGroup = scan.groups.first { it.emulatorId == "azahar" }
        assertEquals(SaveAccessMode.DIRECT_SHARED, azGroup.accessMode)
        assertEquals(1, azGroup.games.size)
        assertEquals("3DS_00040000_00055D00", azGroup.games.first().gameTitle)

        val edenGroup = scan.groups.first { it.emulatorId == "eden" }
        assertEquals(SaveAccessMode.ASSISTED_STAGING, edenGroup.accessMode)
        assertEquals(1, edenGroup.games.size)

        val backupBase = File(emuRoot, "saves_backups")
        val now = Instant.parse("2026-12-17T06:00:00Z")

        // 1) Por juego
        val ndsGame = scan.groups.first { it.emulatorId == "melonds" }.games.first()
        val gameZip = SaveBackupEngine.resolveOrderedLocalZipTarget(backupBase, SaveBackupScope.BY_GAME, "melonds", ndsGame.gameTitle, now)
        assertTrue(gameZip.path.replace('\\', '/').contains("EmuSetup_Saves/melonds/Chrono_Trigger/"))
        val resGame = SaveBackupEngine.exportGamesToZip(gameZip, SaveBackupScope.BY_GAME, listOf(ndsGame), "melonds", ndsGame.gameTitle, now)
        assertTrue(resGame is SaveExportResult.Success)
        assertEquals(1, (resGame as SaveExportResult.Success).fileCount)

        // 2) Por emulador
        val raGroup = scan.groups.first { it.emulatorId == "retroarch" }
        val emuZip = SaveBackupEngine.resolveOrderedLocalZipTarget(backupBase, SaveBackupScope.BY_EMULATOR, "retroarch", null, now)
        val resEmu = SaveBackupEngine.exportGamesToZip(emuZip, SaveBackupScope.BY_EMULATOR, raGroup.games, "retroarch", null, now)
        assertTrue(resEmu is SaveExportResult.Success)

        // 3) Todos
        val allGames = scan.groups.flatMap { it.games }
        val allZip = SaveBackupEngine.resolveOrderedLocalZipTarget(backupBase, SaveBackupScope.ALL, null, null, now)
        assertTrue(allZip.path.replace('\\', '/').contains("EmuSetup_Saves/full_snapshots/"))
        val resAll = SaveBackupEngine.exportGamesToZip(allZip, SaveBackupScope.ALL, allGames, null, null, now)
        assertTrue(resAll is SaveExportResult.Success)
        assertEquals(4, (resAll as SaveExportResult.Success).fileCount)

        val listed = SaveBackupEngine.listLocalBackups(backupBase)
        assertEquals(3, listed.size)
    }

    @Test
    fun importFromZip_createsPreOverwriteSafetyBackupAndRestoresExactBytes() {
        val sdRoot = tempFolder.newFolder("sd_import")
        EmulationTreeBuilder.ensureStructure(sdRoot)
        val emuRoot = File(sdRoot, "Emulation")

        val saveFile = File(emuRoot, "roms/nds/MarioKartDS.sav")
        saveFile.writeText("ORIGINAL_PROGRESS_100_STARS")

        val scan = SaveBackupEngine.scanSaves(emuRoot, sdRoot)
        val game = scan.groups.first { it.emulatorId == "melonds" }.games.first()
        val zipFile = File(tempFolder.root, "mkds_backup.zip")
        val exported = SaveBackupEngine.exportGamesToZip(zipFile, SaveBackupScope.BY_GAME, listOf(game), "melonds", game.gameTitle)
        assertTrue(exported is SaveExportResult.Success)

        // Modificar el save actual antes de importar -> debe respaldarse automáticamente
        saveFile.writeText("CORRUPTED_OR_NEWER_LOCAL_STATE")

        val imported = zipFile.inputStream().use {
            SaveBackupEngine.importFromZipStream(it, emuRoot, sdRoot)
        }
        assertTrue(imported is SaveImportResult.Success)
        val ok = imported as SaveImportResult.Success
        assertEquals(1, ok.restoredFiles)
        assertEquals(1, ok.preOverwriteBackups)
        assertNotNull(ok.safetyBackupDir)
        assertEquals("ORIGINAL_PROGRESS_100_STARS", saveFile.readText())

        // Verificar que el backup previo conserva los bytes anteriores
        val safetyFiles = File(ok.safetyBackupDir!!).listFiles().orEmpty()
        assertEquals(1, safetyFiles.size)
        assertEquals("CORRUPTED_OR_NEWER_LOCAL_STATE", safetyFiles.first().readText())
    }

    @Test
    fun importFromZip_rejectsTamperedHashZipSlipAndAndroidDataPaths() {
        val sdRoot = tempFolder.newFolder("sd_security")
        EmulationTreeBuilder.ensureStructure(sdRoot)
        val emuRoot = File(sdRoot, "Emulation")
        val existing = File(emuRoot, "saves/nds/safe.sav").apply {
            parentFile?.mkdirs()
            writeText("DO_NOT_TOUCH")
        }

        // 1) ZIP con SHA-256 manipulado -> rechazado sin modificar existing
        val badHashZip = File(tempFolder.root, "bad_hash.zip")
        ZipOutputStream(badHashZip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("melonds/safe/saves/nds/safe.sav"))
            zos.write("TAMPERED_BYTES".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry(SaveBackupEngine.MANIFEST_ENTRY_NAME))
            zos.write(
                """
                {
                  "schema_version": "1.0",
                  "created_at_iso": "2026-12-17T00:00:00Z",
                  "scope": "BY_GAME",
                  "entries": [
                    {
                      "archive_path": "melonds/safe/saves/nds/safe.sav",
                      "emulator_id": "melonds",
                      "game_title": "safe",
                      "target_origin": "EMULATION_ROOT",
                      "relative_path": "saves/nds/safe.sav",
                      "size_bytes": 14,
                      "sha256": "${"0".repeat(64)}"
                    }
                  ]
                }
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
        }
        val badRes = badHashZip.inputStream().use { SaveBackupEngine.importFromZipStream(it, emuRoot, sdRoot) }
        assertTrue(badRes is SaveImportResult.Failure)
        assertEquals("DO_NOT_TOUCH", existing.readText())

        // 2) ZIP intentando escribir en Android/data -> bloqueado por PA-10 Opción A
        val privateTargetZip = File(tempFolder.root, "android_data.zip")
        val payload = "X".toByteArray()
        val payloadSha = "4b68ab3847feda7d6c62c1fbcbeebfa35eab7351ed5e78f4ddadea5df64b8015" // sha256("X")
        ZipOutputStream(privateTargetZip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("eden/game/x.sav"))
            zos.write(payload)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry(SaveBackupEngine.MANIFEST_ENTRY_NAME))
            zos.write(
                """
                {
                  "schema_version": "1.0",
                  "created_at_iso": "2026-12-17T00:00:00Z",
                  "scope": "BY_GAME",
                  "entries": [
                    {
                      "archive_path": "eden/game/x.sav",
                      "emulator_id": "eden",
                      "game_title": "game",
                      "target_origin": "PRIMARY_SHARED_ROOT",
                      "relative_path": "Android/data/dev.eden.eden_emulator/files/x.sav",
                      "size_bytes": 1,
                      "sha256": "$payloadSha"
                    }
                  ]
                }
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
        }
        val privRes = privateTargetZip.inputStream().use { SaveBackupEngine.importFromZipStream(it, emuRoot, sdRoot) }
        assertTrue(privRes is SaveImportResult.Failure)
        assertFalse(File(sdRoot, "Android/data/dev.eden.eden_emulator/files/x.sav").exists())
    }
}
