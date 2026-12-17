package com.emusetup.app.core.storage

import android.content.Context
import android.os.Environment
import com.emusetup.app.phase0.model.StorageVolumeRecord
import com.emusetup.app.phase0.probe.StorageVolumeProbe
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class SavedStorageChoice(
    val isPrimary: Boolean,
    val volumeUuid: String?,
    val volumeDescription: String,
    val volumeRootPath: String
)

enum class StorageRootStatus {
    NOT_CONFIGURED,
    READY,
    NO_PERMISSION_LIMITED_MODE,
    VOLUME_REMOVED,
    VOLUME_UUID_CHANGED
}

data class StorageRootEvaluation(
    val status: StorageRootStatus,
    val savedChoice: SavedStorageChoice?,
    val activeVolume: StorageVolumeRecord?,
    val replacementRemovableVolume: StorageVolumeRecord? = null,
    val message: String
) {
    val emulationRootDir: File?
        get() = activeVolume?.directoryPath?.let { EmulationPaths.emulationRootDir(File(it)) }
}

/**
 * Evaluador puro (testeable en JVM) del estado del volumen elegido (RF-07):
 * maneja almacenamiento interno, microSD extraída y cambio de UUID de microSD sin corromper estado.
 */
object StorageRootEvaluator {

    fun evaluate(
        saved: SavedStorageChoice?,
        mountedVolumes: List<StorageVolumeRecord>,
        hasManageExternalStorage: Boolean
    ): StorageRootEvaluation {
        if (!hasManageExternalStorage) {
            return StorageRootEvaluation(
                status = StorageRootStatus.NO_PERMISSION_LIMITED_MODE,
                savedChoice = saved,
                activeVolume = null,
                message = "Permiso MANAGE_EXTERNAL_STORAGE no concedido (modo limitado). No se puede crear ni escribir en Emulation/."
            )
        }

        if (saved == null) {
            return StorageRootEvaluation(
                status = StorageRootStatus.NOT_CONFIGURED,
                savedChoice = null,
                activeVolume = null,
                message = "Aún no has seleccionado la raíz de almacenamiento (interno o microSD)."
            )
        }

        val mounted = mountedVolumes.filter { it.state == Environment.MEDIA_MOUNTED || it.state == "mounted" }

        if (saved.isPrimary) {
            val primary = mounted.firstOrNull { it.isPrimary }
            return if (primary != null && primary.directoryPath != null) {
                StorageRootEvaluation(
                    status = StorageRootStatus.READY,
                    savedChoice = saved,
                    activeVolume = primary,
                    message = "Almacenamiento interno listo: ${EmulationPaths.normalizePath(primary.directoryPath)}/Emulation"
                )
            } else {
                StorageRootEvaluation(
                    status = StorageRootStatus.VOLUME_REMOVED,
                    savedChoice = saved,
                    activeVolume = null,
                    message = "El almacenamiento interno principal no está disponible actualmente."
                )
            }
        }

        // Caso microSD / volumen extraíble
        val exactMatch = mounted.firstOrNull { !it.isPrimary && it.uuid != null && it.uuid == saved.volumeUuid }
        if (exactMatch != null && exactMatch.directoryPath != null) {
            return StorageRootEvaluation(
                status = StorageRootStatus.READY,
                savedChoice = saved,
                activeVolume = exactMatch,
                message = "microSD '${exactMatch.description}' montada y lista (${EmulationPaths.normalizePath(exactMatch.directoryPath)}/Emulation)."
            )
        }

        val otherRemovable = mounted.firstOrNull { !it.isPrimary && it.isRemovable && it.directoryPath != null }
        if (otherRemovable != null) {
            return StorageRootEvaluation(
                status = StorageRootStatus.VOLUME_UUID_CHANGED,
                savedChoice = saved,
                activeVolume = null,
                replacementRemovableVolume = otherRemovable,
                message = "La microSD insertada ('${otherRemovable.description}') tiene un UUID distinto al guardado anteriormente. " +
                    "Confirma si deseas migrar la elección a esta nueva tarjeta o volver al almacenamiento interno."
            )
        }

        return StorageRootEvaluation(
            status = StorageRootStatus.VOLUME_REMOVED,
            savedChoice = saved,
            activeVolume = null,
            message = "La microSD configurada ('${saved.volumeDescription}') fue extraída o no está montada. " +
                "Vuelve a insertarla o elige otro volumen."
        )
    }
}

@Singleton
class StorageRootManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs = context.getSharedPreferences("emu_setup_storage_prefs", Context.MODE_PRIVATE)

    fun listVolumes(): List<StorageVolumeRecord> = StorageVolumeProbe.captureVolumes(context)

    fun getSavedChoice(): SavedStorageChoice? {
        val rootPath = prefs.getString(KEY_ROOT_PATH, null) ?: return null
        return SavedStorageChoice(
            isPrimary = prefs.getBoolean(KEY_IS_PRIMARY, true),
            volumeUuid = prefs.getString(KEY_UUID, null),
            volumeDescription = prefs.getString(KEY_DESC, "Volumen") ?: "Volumen",
            volumeRootPath = rootPath
        )
    }

    fun saveChoice(volume: StorageVolumeRecord) {
        val path = requireNotNull(volume.directoryPath) { "El volumen seleccionado no tiene ruta accesible." }
        prefs.edit()
            .putBoolean(KEY_IS_PRIMARY, volume.isPrimary)
            .putString(KEY_UUID, volume.uuid)
            .putString(KEY_DESC, volume.description)
            .putString(KEY_ROOT_PATH, EmulationPaths.normalizePath(path))
            .apply()
    }

    fun evaluateCurrent(): StorageRootEvaluation {
        val hasPerm = Environment.isExternalStorageManager()
        return StorageRootEvaluator.evaluate(
            saved = getSavedChoice(),
            mountedVolumes = listVolumes(),
            hasManageExternalStorage = hasPerm
        )
    }

    companion object {
        private const val KEY_IS_PRIMARY = "is_primary"
        private const val KEY_UUID = "volume_uuid"
        private const val KEY_DESC = "volume_desc"
        private const val KEY_ROOT_PATH = "volume_root_path"
    }
}
