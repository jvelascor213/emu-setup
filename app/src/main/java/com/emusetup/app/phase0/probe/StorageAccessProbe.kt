package com.emusetup.app.phase0.probe

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.emusetup.app.phase0.model.DirectStorageProbeResult
import com.emusetup.app.phase0.model.SafProbeResult
import java.io.File
import java.time.Instant

object StorageAccessProbe {

    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

    fun hasManageExternalStorage(): Boolean = Environment.isExternalStorageManager()

    /**
     * Prueba (a.1): Intenta leer, listar y escribir en /sdcard/Android/data y
     * /sdcard/Android/data/<pkg>/files usando File APIs con (o sin) MANAGE_EXTERNAL_STORAGE.
     */
    fun probeAndroidDataDirect(targetPackages: List<String>): List<DirectStorageProbeResult> {
        val primaryRoot = Environment.getExternalStorageDirectory()
        val hasPerm = hasManageExternalStorage()
        val results = mutableListOf<DirectStorageProbeResult>()

        results += probeSingleDirectory(
            targetPackage = null,
            dir = File(primaryRoot, "Android/data"),
            hasPerm = hasPerm,
            attemptCreateFile = false
        )

        for (pkg in targetPackages) {
            val pkgFilesDir = File(primaryRoot, "Android/data/$pkg/files")
            results += probeSingleDirectory(
                targetPackage = pkg,
                dir = pkgFilesDir,
                hasPerm = hasPerm,
                attemptCreateFile = true
            )
        }
        return results
    }

    /**
     * Prueba complementaria: verifica que fuera de Android/data (almacenamiento compartido normal)
     * la app SI puede crear carpetas y escribir cuando tiene MANAGE_EXTERNAL_STORAGE.
     */
    fun probeSharedStorageWritable(volumeRoots: List<String>): List<DirectStorageProbeResult> {
        val hasPerm = hasManageExternalStorage()
        return volumeRoots.map { root ->
            val probeDir = File(root, "Emulation/_phase0_probe")
            var createdDir = false
            var createFileSucceeded = false
            var errorType: String? = null
            var errorMessage: String? = null
            try {
                createdDir = probeDir.exists() || probeDir.mkdirs()
                val probeFile = File(probeDir, "write_test.txt")
                probeFile.writeText("emu-setup-phase0-probe\n")
                createFileSucceeded = probeFile.exists() && probeFile.readText().contains("phase0")
                probeFile.delete()
                if (createdDir && probeDir.listFiles().isNullOrEmpty()) {
                    probeDir.delete()
                }
            } catch (t: Throwable) {
                errorType = t::class.java.simpleName
                errorMessage = t.message
            }
            val rootFile = File(root)
            DirectStorageProbeResult(
                timestampIso = Instant.now().toString(),
                targetPackage = null,
                targetPath = probeDir.absolutePath,
                manageExternalStorageGranted = hasPerm,
                exists = rootFile.exists(),
                isDirectory = rootFile.isDirectory,
                canRead = rootFile.canRead(),
                canWrite = rootFile.canWrite(),
                listFilesReturnedNull = rootFile.listFiles() == null,
                listFilesCount = rootFile.listFiles()?.size,
                listFilesSample = rootFile.listFiles()?.take(5)?.map { it.name }.orEmpty(),
                createFileAttempted = true,
                createFileSucceeded = createFileSucceeded,
                errorType = errorType,
                errorMessage = errorMessage
            )
        }
    }

    private fun probeSingleDirectory(
        targetPackage: String?,
        dir: File,
        hasPerm: Boolean,
        attemptCreateFile: Boolean
    ): DirectStorageProbeResult {
        var exists = false
        var isDir = false
        var canRead = false
        var canWrite = false
        var listFilesNull = true
        var listFilesCount: Int? = null
        var listSample: List<String> = emptyList()
        var createSucceeded = false
        var errorType: String? = null
        var errorMessage: String? = null

        try {
            exists = dir.exists()
            isDir = dir.isDirectory
            canRead = dir.canRead()
            canWrite = dir.canWrite()
            val children = dir.listFiles()
            listFilesNull = children == null
            listFilesCount = children?.size
            listSample = children?.take(5)?.map { it.name }.orEmpty()

            if (attemptCreateFile) {
                val testFile = File(dir, ".emusetup_phase0_probe.tmp")
                try {
                    testFile.writeText("probe")
                    createSucceeded = testFile.exists()
                    testFile.delete()
                } catch (writeErr: Throwable) {
                    errorType = writeErr::class.java.simpleName
                    errorMessage = writeErr.message
                }
            }
        } catch (t: Throwable) {
            errorType = t::class.java.simpleName
            errorMessage = t.message
        }

        return DirectStorageProbeResult(
            timestampIso = Instant.now().toString(),
            targetPackage = targetPackage,
            targetPath = dir.absolutePath,
            manageExternalStorageGranted = hasPerm,
            exists = exists,
            isDirectory = isDir,
            canRead = canRead,
            canWrite = canWrite,
            listFilesReturnedNull = listFilesNull,
            listFilesCount = listFilesCount,
            listFilesSample = listSample,
            createFileAttempted = attemptCreateFile,
            createFileSucceeded = createSucceeded,
            errorType = errorType,
            errorMessage = errorMessage
        )
    }

    /**
     * Construye el Intent SAF (ACTION_OPEN_DOCUMENT_TREE) apuntando a primary:Android/data
     * o primary:Android/data/<pkg> para comprobar el bloqueo de Android 13.
     */
    fun buildSafAndroidDataIntent(subPackage: String?): Pair<String, Intent> {
        val docId = if (subPackage.isNullOrBlank()) {
            "primary:Android/data"
        } else {
            "primary:Android/data/$subPackage"
        }
        val initialUri = DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, docId)
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        return docId to intent
    }

    fun evaluateSafResult(
        context: Context,
        requestedInitialPath: String,
        treeUri: Uri?
    ): SafProbeResult {
        val now = Instant.now().toString()
        if (treeUri == null) {
            return SafProbeResult(
                timestampIso = now,
                requestedInitialPath = requestedInitialPath,
                outcome = "CANCELLED_OR_BLOCKED_BY_SYSTEM",
                returnedTreeUri = null,
                documentName = null,
                canRead = null,
                canWrite = null,
                listFilesCount = null,
                createFileSucceeded = null,
                errorMessage = "El usuario canceló o Android 13 impidió seleccionar la carpeta protegida."
            )
        }

        return try {
            val doc = DocumentFile.fromTreeUri(context, treeUri)
            if (doc == null) {
                SafProbeResult(
                    timestampIso = now,
                    requestedInitialPath = requestedInitialPath,
                    outcome = "INVALID_TREE_URI",
                    returnedTreeUri = treeUri.toString(),
                    documentName = null,
                    canRead = false,
                    canWrite = false,
                    listFilesCount = null,
                    createFileSucceeded = false,
                    errorMessage = "DocumentFile.fromTreeUri devolvió null."
                )
            } else {
                val files = runCatching { doc.listFiles() }.getOrNull()
                var created = false
                var createErr: String? = null
                try {
                    val f = doc.createFile("text/plain", ".emusetup_saf_probe.txt")
                    if (f != null) {
                        context.contentResolver.openOutputStream(f.uri)?.use { it.write("probe".toByteArray()) }
                        created = true
                        f.delete()
                    }
                } catch (t: Throwable) {
                    createErr = "${t::class.java.simpleName}: ${t.message}"
                }

                SafProbeResult(
                    timestampIso = now,
                    requestedInitialPath = requestedInitialPath,
                    outcome = if (created) "GRANTED_AND_WRITABLE" else "GRANTED_NOT_WRITABLE",
                    returnedTreeUri = treeUri.toString(),
                    documentName = doc.name,
                    canRead = doc.canRead(),
                    canWrite = doc.canWrite(),
                    listFilesCount = files?.size,
                    createFileSucceeded = created,
                    errorMessage = createErr
                )
            }
        } catch (t: Throwable) {
            SafProbeResult(
                timestampIso = now,
                requestedInitialPath = requestedInitialPath,
                outcome = "ERROR",
                returnedTreeUri = treeUri.toString(),
                documentName = null,
                canRead = null,
                canWrite = null,
                listFilesCount = null,
                createFileSucceeded = null,
                errorMessage = "${t::class.java.simpleName}: ${t.message}"
            )
        }
    }
}
