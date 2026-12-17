package com.emusetup.app.core

import com.emusetup.app.core.storage.BackupResult
import com.emusetup.app.core.storage.ConfigBackupManager
import com.emusetup.app.core.storage.RestoreResult
import com.emusetup.app.core.storage.WriteWithBackupResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

class ConfigBackupManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun writeWithBackup_preservesExistingUserConfigAndRestoresExactBytes() {
        val emuRoot = tempFolder.newFolder("Emulation")
        val target = File(emuRoot, "configs/azahar/config.ini").apply {
            parentFile?.mkdirs()
            writeText("[Renderer]\ngraphics_api = 1\n# USER CUSTOM CONFIG\n")
        }

        val t1 = Instant.parse("2026-12-17T03:00:00Z")
        val writeRes = ConfigBackupManager.writeWithBackup(
            emulationRoot = emuRoot,
            emulatorId = "azahar",
            targetFile = target,
            content = "[Renderer]\ngraphics_api = 2\n",
            now = t1
        )
        assertTrue(writeRes is WriteWithBackupResult.Written)
        val written = writeRes as WriteWithBackupResult.Written
        assertNotNull(written.backupCreated)
        assertEquals("[Renderer]\ngraphics_api = 2\n", target.readText())

        val listed = ConfigBackupManager.listBackups(emuRoot)
        assertEquals(1, listed.size)
        assertEquals("azahar", listed.first().emulatorId)

        val t2 = Instant.parse("2026-12-17T03:05:00Z")
        val restoreRes = ConfigBackupManager.restoreBackup(emuRoot, listed.first(), now = t2)
        assertTrue(restoreRes is RestoreResult.Restored)
        assertEquals("[Renderer]\ngraphics_api = 1\n# USER CUSTOM CONFIG\n", target.readText())
    }

    @Test
    fun backupAndWrite_blockAndroidDataAndDataDataPathsExplicitly() {
        val emuRoot = tempFolder.newFolder("Emulation")
        val androidDataTarget = File("/storage/emulated/0/Android/data/dev.eden.eden_emulator/files/config/config.ini")
        val dataDataTarget = File("/data/data/me.magnum.melonds.nightly/shared_prefs/prefs.xml")

        assertTrue(ConfigBackupManager.backupIfExists(emuRoot, "eden", androidDataTarget) is BackupResult.BlockedPrivatePath)
        assertTrue(ConfigBackupManager.writeWithBackup(emuRoot, "melonds", dataDataTarget, "x") is WriteWithBackupResult.BlockedPrivatePath)
    }

    @Test
    fun restoreBackup_failsIfBackupFileWasTampered() {
        val emuRoot = tempFolder.newFolder("Emulation")
        val target = File(emuRoot, "configs/retroarch/retroarch.cfg").apply {
            parentFile?.mkdirs()
            writeText("menu_driver = \"glui\"\n")
        }

        val firstWrite = ConfigBackupManager.writeWithBackup(
            emuRoot, "retroarch", target, "menu_driver = \"xmb\"\n", Instant.parse("2026-12-17T03:10:00Z")
        ) as WriteWithBackupResult.Written
        val meta = firstWrite.backupCreated!!

        // Corromper archivo de backup en disco
        File(meta.backupFilePath).writeText("CORRUPTED_DATA")
        val restore = ConfigBackupManager.restoreBackup(emuRoot, meta)
        assertTrue(restore is RestoreResult.Failed)
    }

    @Test
    fun writeWithBackup_whenTargetDoesNotExist_writesCleanlyWithoutEmptyBackup() {
        val emuRoot = tempFolder.newFolder("Emulation")
        val target = File(emuRoot, "configs/cemu/settings.xml")
        val res = ConfigBackupManager.writeWithBackup(emuRoot, "cemu", target, "<content/>")
        assertTrue(res is WriteWithBackupResult.Written)
        assertNull((res as WriteWithBackupResult.Written).backupCreated)
        assertEquals("<content/>", target.readText())
    }
}
