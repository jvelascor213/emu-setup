package com.emusetup.app.core.installer

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.emusetup.app.core.download.AndroidApkInspector
import com.emusetup.app.core.download.ApkVerificationPolicy
import com.emusetup.app.core.download.ApkVerificationResult
import com.emusetup.app.core.download.ResumableDownloader
import com.emusetup.app.phase0.probe.InstalledEmulatorProbe
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class AppInstallConfirmationPrompt(
    val emulatorId: String,
    val packageId: String,
    val confirmIntent: Intent
)

enum class AppInstallStatus {
    PENDING_USER_ACTION,
    SUCCESS,
    USER_ABORTED,
    CONFLICT,
    STORAGE_FULL,
    FAILED
}

data class AppInstallResultEvent(
    val emulatorId: String,
    val packageId: String,
    val operation: String,
    val status: AppInstallStatus,
    val rawStatusCode: Int,
    val message: String?
)

object AppPackageInstallerBus {
    private val _results = MutableSharedFlow<AppInstallResultEvent>(extraBufferCapacity = 32)
    val results: SharedFlow<AppInstallResultEvent> = _results.asSharedFlow()

    private val _prompts = MutableSharedFlow<AppInstallConfirmationPrompt>(extraBufferCapacity = 8)
    val prompts: SharedFlow<AppInstallConfirmationPrompt> = _prompts.asSharedFlow()

    fun emitResult(ev: AppInstallResultEvent) {
        _results.tryEmit(ev)
    }

    fun emitPrompt(prompt: AppInstallConfirmationPrompt) {
        _prompts.tryEmit(prompt)
    }
}

class AppPackageInstallerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val emulatorId = intent.getStringExtra(EXTRA_EMULATOR_ID) ?: "unknown"
        val packageId = intent.getStringExtra(EXTRA_PACKAGE_ID)
            ?: intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
            ?: "unknown"
        val operation = intent.getStringExtra(EXTRA_OPERATION) ?: "INSTALL"

        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirmIntent = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            if (confirmIntent != null) {
                AppPackageInstallerBus.emitPrompt(
                    AppInstallConfirmationPrompt(
                        emulatorId = emulatorId,
                        packageId = packageId,
                        confirmIntent = confirmIntent
                    )
                )
            }
            AppPackageInstallerBus.emitResult(
                AppInstallResultEvent(
                    emulatorId = emulatorId,
                    packageId = packageId,
                    operation = operation,
                    status = AppInstallStatus.PENDING_USER_ACTION,
                    rawStatusCode = status,
                    message = "Esperando confirmación del usuario en pantalla."
                )
            )
            return
        }

        val mapped = when (status) {
            PackageInstaller.STATUS_SUCCESS -> AppInstallStatus.SUCCESS
            PackageInstaller.STATUS_FAILURE_ABORTED -> AppInstallStatus.USER_ABORTED
            PackageInstaller.STATUS_FAILURE_CONFLICT -> AppInstallStatus.CONFLICT
            PackageInstaller.STATUS_FAILURE_STORAGE -> AppInstallStatus.STORAGE_FULL
            else -> AppInstallStatus.FAILED
        }
        AppPackageInstallerBus.emitResult(
            AppInstallResultEvent(
                emulatorId = emulatorId,
                packageId = packageId,
                operation = operation,
                status = mapped,
                rawStatusCode = status,
                message = message
            )
        )
    }

    companion object {
        const val EXTRA_EMULATOR_ID = "com.emusetup.app.installer.EMULATOR_ID"
        const val EXTRA_PACKAGE_ID = "com.emusetup.app.installer.PACKAGE_ID"
        const val EXTRA_OPERATION = "com.emusetup.app.installer.OPERATION"
    }
}

@Singleton
class AppPackageInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apkInspector: AndroidApkInspector
) {
    fun canRequestPackageInstalls(): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * Verifica SHA-256 + packageId + certificado de firma ANTES de abrir sesión PackageInstaller (RF-04, RF-05).
     */
    suspend fun verifyAndStartInstall(
        emulatorId: String,
        apkFile: File,
        expectedPackageId: String,
        expectedSha256: String?,
        expectedSigningCertSha256: String?,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(canRequestPackageInstalls()) {
                "Permiso REQUEST_INSTALL_PACKAGES no concedido (modo limitado)."
            }
            require(apkFile.exists() && apkFile.length() > 0L) {
                "APK no encontrado: ${apkFile.name}"
            }

            val actualSha = ResumableDownloader.computeSha256(apkFile)
            val archiveMeta = apkInspector.inspectApk(apkFile)
            when (
                val verdict = ApkVerificationPolicy.verify(
                    actualFileSha256 = actualSha,
                    expectedFileSha256 = expectedSha256,
                    expectedPackageId = expectedPackageId,
                    expectedSigningCertSha256 = expectedSigningCertSha256,
                    archiveMetadata = archiveMeta
                )
            ) {
                is ApkVerificationResult.Rejected -> error(verdict.reason)
                is ApkVerificationResult.Verified -> {
                    val current = InstalledEmulatorProbe.inspectPackage(
                        pm = context.packageManager,
                        id = emulatorId,
                        displayName = emulatorId,
                        packageName = expectedPackageId
                    )
                    val installedCode = current.versionCode
                    if (current.installed && installedCode != null && verdict.archiveMetadata.versionCode < installedCode) {
                        error(
                            "Downgrade bloqueado: el APK (v${verdict.archiveMetadata.versionName ?: "?"}, code ${verdict.archiveMetadata.versionCode}) " +
                                "es inferior a la versión instalada (v${current.versionName ?: "?"}, code $installedCode)."
                        )
                    }
                }
            }

            val apkSize = apkFile.length()
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(expectedPackageId)
                setSize(apkSize)
            }
            val sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                var copied = 0L
                apkFile.inputStream().use { input ->
                    session.openWrite("base.apk", 0, apkSize).use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            copied += read
                            onProgress((copied.toFloat() / apkSize.toFloat()).coerceIn(0f, 1f))
                        }
                        session.fsync(out)
                    }
                }

                val callback = Intent(context, AppPackageInstallerReceiver::class.java).apply {
                    putExtra(AppPackageInstallerReceiver.EXTRA_EMULATOR_ID, emulatorId)
                    putExtra(AppPackageInstallerReceiver.EXTRA_PACKAGE_ID, expectedPackageId)
                    putExtra(AppPackageInstallerReceiver.EXTRA_OPERATION, "INSTALL")
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    callback,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                session.commit(pi.intentSender)
            }
        }
    }

    /**
     * Inicia desinstalación SOLO después de que la UI haya obtenido confirmación explícita de pérdida de datos (RF-06).
     */
    fun uninstallPackage(emulatorId: String, packageId: String) {
        val installer = context.packageManager.packageInstaller
        val callback = Intent(context, AppPackageInstallerReceiver::class.java).apply {
            putExtra(AppPackageInstallerReceiver.EXTRA_EMULATOR_ID, emulatorId)
            putExtra(AppPackageInstallerReceiver.EXTRA_PACKAGE_ID, packageId)
            putExtra(AppPackageInstallerReceiver.EXTRA_OPERATION, "UNINSTALL")
        }
        val pi = PendingIntent.getBroadcast(
            context,
            packageId.hashCode(),
            callback,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        installer.uninstall(packageId, pi.intentSender)
    }
}
