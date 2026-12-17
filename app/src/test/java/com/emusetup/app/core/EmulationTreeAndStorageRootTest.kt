package com.emusetup.app.core

import com.emusetup.app.core.storage.EmulationPaths
import com.emusetup.app.core.storage.EmulationTreeBuilder
import com.emusetup.app.core.storage.SavedStorageChoice
import com.emusetup.app.core.storage.StorageRootEvaluator
import com.emusetup.app.core.storage.StorageRootStatus
import com.emusetup.app.phase0.model.StorageVolumeRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class EmulationTreeAndStorageRootTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun ensureStructure_createsFullNormalizedTreeIdempotentlyWithoutOverwritingUserFiles() {
        val volumeRoot = tempFolder.newFolder("mock_sd")
        val existingRom = File(volumeRoot, "Emulation/roms/ps2/my_game.iso").apply {
            parentFile?.mkdirs()
            writeText("USER_ROM_DATA")
        }

        val run1 = EmulationTreeBuilder.ensureStructure(volumeRoot)
        assertTrue(run1.isSuccess)
        assertTrue(run1.createdDirs.isNotEmpty())
        assertTrue(File(volumeRoot, "Emulation/switch/updates").isDirectory)
        assertTrue(File(volumeRoot, "Emulation/switch/dlc").isDirectory)
        assertTrue(File(volumeRoot, "Emulation/wiiu/updates").isDirectory)
        assertTrue(File(volumeRoot, "Emulation/wiiu/dlc").isDirectory)
        assertTrue(File(volumeRoot, "Emulation/drivers").isDirectory)
        assertTrue(File(volumeRoot, "Emulation/backups").isDirectory)
        assertTrue(File(volumeRoot, "Emulation/logs").isDirectory)
        assertEquals("USER_ROM_DATA", existingRom.readText())

        // Segunda ejecución: estrictamente idempotente (0 creadas, todas existentes, archivo intacto)
        val run2 = EmulationTreeBuilder.ensureStructure(volumeRoot)
        assertTrue(run2.isSuccess)
        assertEquals(0, run2.createdDirs.size)
        assertEquals(run1.totalVerifiedDirs, run2.alreadyExistedDirs.size)
        assertEquals("USER_ROM_DATA", existingRom.readText())
    }

    @Test
    fun normalizePath_collapsesDuplicateSlashesAndBackslashes() {
        assertEquals("/storage/emulated/0/Emulation/roms", EmulationPaths.normalizePath("/storage//emulated\\0/Emulation/roms/"))
    }

    @Test
    fun storageRootEvaluator_detectsPermissionDeniedSdRemovedAndUuidChanged() {
        val internal = StorageVolumeRecord("Interno", true, false, true, "mounted", null, "external_primary", "/storage/emulated/0", 1000L, 500L, true, emptyList())
        val sdOld = StorageVolumeRecord("Thor", false, true, false, "mounted", "AAAA-1111", "aaaa-1111", "/storage/AAAA-1111", 2000L, 1000L, true, emptyList())
        val sdNew = StorageVolumeRecord("NewSD", false, true, false, "mounted", "BBBB-2222", "bbbb-2222", "/storage/BBBB-2222", 2000L, 1000L, true, emptyList())
        val savedSd = SavedStorageChoice(false, "AAAA-1111", "Thor", "/storage/AAAA-1111")

        // Sin permiso -> modo limitado
        val noPerm = StorageRootEvaluator.evaluate(savedSd, listOf(internal, sdOld), hasManageExternalStorage = false)
        assertEquals(StorageRootStatus.NO_PERMISSION_LIMITED_MODE, noPerm.status)

        // microSD presente con mismo UUID -> READY
        val ready = StorageRootEvaluator.evaluate(savedSd, listOf(internal, sdOld), hasManageExternalStorage = true)
        assertEquals(StorageRootStatus.READY, ready.status)
        assertEquals("/storage/AAAA-1111", ready.activeVolume?.directoryPath)

        // microSD extraída a mitad de operación -> VOLUME_REMOVED
        val removed = StorageRootEvaluator.evaluate(savedSd, listOf(internal), hasManageExternalStorage = true)
        assertEquals(StorageRootStatus.VOLUME_REMOVED, removed.status)

        // microSD sustituida por otra con distinto UUID -> VOLUME_UUID_CHANGED
        val changed = StorageRootEvaluator.evaluate(savedSd, listOf(internal, sdNew), hasManageExternalStorage = true)
        assertEquals(StorageRootStatus.VOLUME_UUID_CHANGED, changed.status)
        assertEquals("BBBB-2222", changed.replacementRemovableVolume?.uuid)
    }
}
