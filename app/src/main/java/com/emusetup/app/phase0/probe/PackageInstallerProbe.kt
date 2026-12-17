package com.emusetup.app.phase0.probe

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.emusetup.app.phase0.model.InstalledPackageRecord
import com.emusetup.app.phase0.model.PackageInstallerEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import java.security.DigestInputStream
import java.security.MessageDigest
import java.time.Instant

data class PendingUserActionPrompt(
    val operation: String,
    val confirmIntent: Intent
)

object PackageInstallerEventBus {
    private val _events = MutableSharedFlow<PackageInstallerEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<PackageInstallerEvent> = _events.asSharedFlow()

    private val _userActions = MutableSharedFlow<PendingUserActionPrompt>(extraBufferCapacity = 8)
    val userActions: SharedFlow<PendingUserActionPrompt> = _userActions.asSharedFlow()

    fun emitEvent(event: PackageInstallerEvent) {
        _events.tryEmit(event)
    }

    fun emitUserAction(prompt: PendingUserActionPrompt) {
        _userActions.tryEmit(prompt)
    }
}

class PackageInstallerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val otherPkg = intent.getStringExtra(PackageInstaller.EXTRA_OTHER_PACKAGE_NAME)
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1).takeIf { it >= 0 }
        val operation = intent.getStringExtra(EXTRA_OPERATION) ?: "UNKNOWN"
        val assetName = intent.getStringExtra(EXTRA_ASSET_NAME)
        val apkSha256 = intent.getStringExtra(EXTRA_APK_SHA256)
        val targetPackage = intent.getStringExtra(EXTRA_TARGET_PACKAGE)
            ?: intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
            ?: PackageInstallerProbe.DUMMY_PACKAGE_NAME

        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirmIntent: Intent? = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            if (confirmIntent != null) {
                PackageInstallerEventBus.emitUserAction(
                    PendingUserActionPrompt(operation = operation, confirmIntent = confirmIntent)
                )
            }
            PackageInstallerEventBus.emitEvent(
                PackageInstallerEvent(
                    timestampIso = Instant.now().toString(),
                    operation = operation,
                    assetName = assetName,
                    apkSha256 = apkSha256,
                    targetPackage = targetPackage,
                    sessionId = sessionId,
                    statusCode = status,
                    statusName = statusCodeName(status),
                    statusMessage = message ?: "Esperando confirmación del usuario en pantalla.",
                    otherPackageName = otherPkg
                )
            )
            return
        }

        PackageInstallerEventBus.emitEvent(
            PackageInstallerEvent(
                timestampIso = Instant.now().toString(),
                operation = operation,
                assetName = assetName,
                apkSha256 = apkSha256,
                targetPackage = targetPackage,
                sessionId = sessionId,
                statusCode = status,
                statusName = statusCodeName(status),
                statusMessage = message,
                otherPackageName = otherPkg
            )
        )
    }

    companion object {
        const val EXTRA_OPERATION = "com.emusetup.app.EXTRA_OPERATION"
        const val EXTRA_ASSET_NAME = "com.emusetup.app.EXTRA_ASSET_NAME"
        const val EXTRA_APK_SHA256 = "com.emusetup.app.EXTRA_APK_SHA256"
        const val EXTRA_TARGET_PACKAGE = "com.emusetup.app.EXTRA_TARGET_PACKAGE"

        fun statusCodeName(status: Int): String = when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> "STATUS_PENDING_USER_ACTION"
            PackageInstaller.STATUS_SUCCESS -> "STATUS_SUCCESS"
            PackageInstaller.STATUS_FAILURE -> "STATUS_FAILURE"
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "STATUS_FAILURE_BLOCKED"
            PackageInstaller.STATUS_FAILURE_ABORTED -> "STATUS_FAILURE_ABORTED"
            PackageInstaller.STATUS_FAILURE_INVALID -> "STATUS_FAILURE_INVALID"
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "STATUS_FAILURE_CONFLICT"
            PackageInstaller.STATUS_FAILURE_STORAGE -> "STATUS_FAILURE_STORAGE"
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "STATUS_FAILURE_INCOMPATIBLE"
            PackageInstaller.STATUS_FAILURE_TIMEOUT -> "STATUS_FAILURE_TIMEOUT"
            else -> "STATUS_UNKNOWN($status)"
        }
    }
}

object PackageInstallerProbe {

    const val DUMMY_PACKAGE_NAME = "com.emusetup.probedummy"
    const val ASSET_V1_SAME_SIG = "probe/probe-dummy-v1.apk"
    const val ASSET_V2_SAME_SIG = "probe/probe-dummy-v2-same-sig.apk"
    const val ASSET_V2_DIFF_SIG = "probe/probe-dummy-v2-diff-sig.apk"

    fun canRequestPackageInstalls(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun inspectDummyApp(context: Context): InstalledPackageRecord =
        InstalledEmulatorProbe.inspectPackage(
            pm = context.packageManager,
            id = "probe_dummy",
            displayName = "EmuSetup Probe Dummy",
            packageName = DUMMY_PACKAGE_NAME
        )

    suspend fun installBundledApk(
        context: Context,
        assetPath: String,
        operationLabel: String,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val stagingDir = java.io.File(context.cacheDir, "probe_apk_staging").apply { mkdirs() }
            val stagedApk = java.io.File(stagingDir, assetPath.substringAfterLast('/'))
            val sha256: String
            try {
                // Usa assets.open() (stream) en lugar de openFd() para soportar assets comprimidos en el APK
                val md = MessageDigest.getInstance("SHA-256")
                context.assets.open(assetPath).use { rawIn ->
                    DigestInputStream(rawIn, md).use { din ->
                        stagedApk.outputStream().use { fileOut ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val read = din.read(buf)
                                if (read <= 0) break
                                fileOut.write(buf, 0, read)
                            }
                        }
                    }
                }
                sha256 = md.digest().joinToString("") { "%02x".format(it) }
                val apkSize = stagedApk.length()
                require(apkSize > 0L) { "El APK de prueba '$assetPath' está vacío." }

                val installer = context.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(DUMMY_PACKAGE_NAME)
                    setSize(apkSize)
                }

                val sessionId = installer.createSession(params)
                installer.openSession(sessionId).use { session ->
                    var bytesCopied = 0L
                    stagedApk.inputStream().use { fileIn ->
                        session.openWrite("base.apk", 0, apkSize).use { out ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val read = fileIn.read(buffer)
                                if (read <= 0) break
                                out.write(buffer, 0, read)
                                bytesCopied += read
                                onProgress((bytesCopied.toFloat() / apkSize.toFloat()).coerceIn(0f, 1f))
                            }
                            session.fsync(out)
                        }
                    }

                    val callbackIntent = Intent(context, PackageInstallerReceiver::class.java).apply {
                        putExtra(PackageInstallerReceiver.EXTRA_OPERATION, operationLabel)
                        putExtra(PackageInstallerReceiver.EXTRA_ASSET_NAME, assetPath)
                        putExtra(PackageInstallerReceiver.EXTRA_APK_SHA256, sha256)
                        putExtra(PackageInstallerReceiver.EXTRA_TARGET_PACKAGE, DUMMY_PACKAGE_NAME)
                    }
                    val pendingIntent = PendingIntent.getBroadcast(
                        context,
                        sessionId,
                        callbackIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                    )
                    session.commit(pendingIntent.intentSender)
                }
            } finally {
                stagedApk.delete()
            }
        }
    }

    /**
     * Desinstala el paquete de prueba mediante PackageInstaller.uninstall.
     * La UI SIEMPRE debe haber mostrado advertencia explícita de pérdida de datos antes de llamar aquí.
     */
    fun uninstallDummy(context: Context) {
        val installer = context.packageManager.packageInstaller
        val callbackIntent = Intent(context, PackageInstallerReceiver::class.java).apply {
            putExtra(PackageInstallerReceiver.EXTRA_OPERATION, "UNINSTALL_DUMMY")
            putExtra(PackageInstallerReceiver.EXTRA_TARGET_PACKAGE, DUMMY_PACKAGE_NAME)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            99001,
            callbackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        installer.uninstall(DUMMY_PACKAGE_NAME, pendingIntent.intentSender)
    }
}

/**
 * Evalúa conflictos de firma o packageId compartido antes de instalar (RF-06).
 * Lógica pura en JVM para pruebas unitarias.
 */
enum class InstallConflictKind {
    NONE_NOT_INSTALLED,
    NONE_COMPATIBLE_UPDATE,
    SIGNATURE_MISMATCH,
    SHARED_PACKAGE_ID_FORK_CONFLICT
}

data class InstallConflictEvaluation(
    val kind: InstallConflictKind,
    val requiresUninstallConfirmation: Boolean,
    val explanation: String
)

object PackageConflictEvaluator {

    fun evaluate(
        installed: InstalledPackageRecord,
        expectedCertSha256: String?,
        knownSharedPackageIds: Set<String> = setOf("info.cemu.cemu")
    ): InstallConflictEvaluation {
        if (!installed.installed) {
            return InstallConflictEvaluation(
                kind = InstallConflictKind.NONE_NOT_INSTALLED,
                requiresUninstallConfirmation = false,
                explanation = "El paquete ${installed.packageName} no está instalado; instalación limpia."
            )
        }

        if (expectedCertSha256.isNullOrBlank()) {
            return if (installed.packageName in knownSharedPackageIds) {
                InstallConflictEvaluation(
                    kind = InstallConflictKind.SHARED_PACKAGE_ID_FORK_CONFLICT,
                    requiresUninstallConfirmation = true,
                    explanation = "${installed.packageName} es un packageId compartido (p. ej. Cemu oficial vs Cemu Dual Screen) y no hay firma esperada fijada aún; podría fallar por firma distinta."
                )
            } else {
                InstallConflictEvaluation(
                    kind = InstallConflictKind.NONE_COMPATIBLE_UPDATE,
                    requiresUninstallConfirmation = false,
                    explanation = "Instalado (v${installed.versionName}); firma esperada pendiente de fijar en manifiesto."
                )
            }
        }

        val normalizedExpected = expectedCertSha256.lowercase()
        val matches = installed.signingCertSha256.any { it.lowercase() == normalizedExpected }
        if (matches) {
            return InstallConflictEvaluation(
                kind = InstallConflictKind.NONE_COMPATIBLE_UPDATE,
                requiresUninstallConfirmation = false,
                explanation = "Firma coincide con la esperada; actualización compatible sobre v${installed.versionName}."
            )
        }

        val kind = if (installed.packageName in knownSharedPackageIds) {
            InstallConflictKind.SHARED_PACKAGE_ID_FORK_CONFLICT
        } else {
            InstallConflictKind.SIGNATURE_MISMATCH
        }
        return InstallConflictEvaluation(
            kind = kind,
            requiresUninstallConfirmation = true,
            explanation = "Conflicto de firma en ${installed.packageName}: la versión instalada tiene otro certificado. " +
                "Android impedirá actualizar encima; desinstalar borrará todos sus datos privados sin posibilidad de respaldo desde Emu Setup."
        )
    }
}
