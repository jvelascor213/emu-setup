package com.emusetup.app.core.storage

import java.io.File

data class TreeBuildResult(
    val emulationRootPath: String,
    val createdDirs: List<String>,
    val alreadyExistedDirs: List<String>,
    val failedDirs: List<String>
) {
    val isSuccess: Boolean get() = failedDirs.isEmpty()
    val totalVerifiedDirs: Int get() = createdDirs.size + alreadyExistedDirs.size
}

/**
 * Crea la estructura normalizada `Emulation/` de forma estrictamente idempotente (RF-07):
 * - Nunca elimina ni sobrescribe archivos existentes del usuario.
 * - Si un destino ya es un archivo del usuario (no directorio), lo reporta en `failedDirs` sin tocarlo.
 */
object EmulationTreeBuilder {

    fun ensureStructure(volumeRoot: File): TreeBuildResult {
        val emuRoot = EmulationPaths.emulationRootDir(volumeRoot)
        val created = mutableListOf<String>()
        val existed = mutableListOf<String>()
        val failed = mutableListOf<String>()

        if (!ensureDir(emuRoot, created, existed, failed, EmulationPaths.ROOT_DIR_NAME)) {
            return TreeBuildResult(
                emulationRootPath = EmulationPaths.normalizePath(emuRoot.absolutePath),
                createdDirs = created,
                alreadyExistedDirs = existed,
                failedDirs = failed
            )
        }

        for (rel in EmulationPaths.requiredRelativeDirectories()) {
            val target = File(emuRoot, rel)
            ensureDir(target, created, existed, failed, rel)
        }

        return TreeBuildResult(
            emulationRootPath = EmulationPaths.normalizePath(emuRoot.absolutePath),
            createdDirs = created,
            alreadyExistedDirs = existed,
            failedDirs = failed
        )
    }

    private fun ensureDir(
        dir: File,
        created: MutableList<String>,
        existed: MutableList<String>,
        failed: MutableList<String>,
        label: String
    ): Boolean {
        return when {
            dir.exists() && dir.isDirectory -> {
                existed += label
                true
            }
            dir.exists() && !dir.isDirectory -> {
                // Nunca pisar un archivo existente del usuario
                failed += "$label (existe un archivo con el mismo nombre; no se sobrescribe)"
                false
            }
            else -> {
                val ok = runCatching { dir.mkdirs() }.getOrDefault(false) || dir.isDirectory
                if (ok) {
                    created += label
                } else {
                    failed += "$label (no se pudo crear el directorio)"
                }
                ok
            }
        }
    }
}
