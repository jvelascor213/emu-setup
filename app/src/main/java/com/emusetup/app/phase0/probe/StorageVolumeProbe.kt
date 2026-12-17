package com.emusetup.app.phase0.probe

import android.content.Context
import android.os.StatFs
import android.os.storage.StorageManager
import com.emusetup.app.phase0.model.StorageVolumeRecord
import java.io.File

object StorageVolumeProbe {

    private val knownSharedSubdirs = listOf(
        "Emulation",
        "Azahar",
        "RetroArch",
        "bios",
        "roms",
        "Download"
    )

    fun captureVolumes(context: Context): List<StorageVolumeRecord> {
        val sm = context.getSystemService(StorageManager::class.java)
        return sm.storageVolumes.map { vol ->
            val dir: File? = vol.directory
            var totalBytes: Long? = null
            var availableBytes: Long? = null
            if (dir != null && dir.exists()) {
                runCatching {
                    val stat = StatFs(dir.absolutePath)
                    totalBytes = stat.totalBytes
                    availableBytes = stat.availableBytes
                }
            }

            val detectedKnown = if (dir != null && dir.exists()) {
                knownSharedSubdirs.filter { File(dir, it).exists() }
                    .map { "${dir.absolutePath}/$it" }
            } else {
                emptyList()
            }

            StorageVolumeRecord(
                description = vol.getDescription(context).orEmpty(),
                isPrimary = vol.isPrimary,
                isRemovable = vol.isRemovable,
                isEmulated = vol.isEmulated,
                state = vol.state.orEmpty(),
                uuid = vol.uuid,
                mediaStoreVolumeName = vol.mediaStoreVolumeName,
                directoryPath = dir?.absolutePath,
                totalBytes = totalBytes,
                availableBytes = availableBytes,
                canWriteRoot = dir?.canWrite() == true,
                detectedKnownDirs = detectedKnown
            )
        }
    }
}
