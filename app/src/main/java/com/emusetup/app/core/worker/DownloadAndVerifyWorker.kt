package com.emusetup.app.core.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.emusetup.app.core.data.EmulatorInstallStateDao
import com.emusetup.app.core.data.EmulatorInstallStateEntity
import com.emusetup.app.core.data.OperationLogger
import com.emusetup.app.core.download.AndroidApkInspector
import com.emusetup.app.core.download.ApkVerificationPolicy
import com.emusetup.app.core.download.ApkVerificationResult
import com.emusetup.app.core.download.DownloadFailureKind
import com.emusetup.app.core.download.DownloadResult
import com.emusetup.app.core.download.ResumableDownloader
import com.emusetup.app.phase0.probe.InstalledEmulatorProbe
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.File
import java.time.Instant

@HiltWorker
class DownloadAndVerifyWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val downloader: ResumableDownloader,
    private val apkInspector: AndroidApkInspector,
    private val installStateDao: EmulatorInstallStateDao,
    private val logger: OperationLogger
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val emulatorId = inputData.getString(KEY_EMULATOR_ID) ?: return Result.failure()
        val packageId = inputData.getString(KEY_PACKAGE_ID) ?: return Result.failure()
        val variantId = inputData.getString(KEY_VARIANT_ID) ?: return Result.failure()
        val url = inputData.getString(KEY_DOWNLOAD_URL) ?: return Result.failure()
        val filename = inputData.getString(KEY_FILENAME) ?: "$emulatorId.apk"
        val expectedSha256 = inputData.getString(KEY_EXPECTED_SHA256)
        val expectedCert = inputData.getString(KEY_EXPECTED_CERT_SHA256)
        val releaseTag = inputData.getString(KEY_RELEASE_TAG)

        val destDir = File(applicationContext.filesDir, "downloads/apks").apply { mkdirs() }
        val destFile = File(destDir, filename)

        installStateDao.upsert(
            EmulatorInstallStateEntity(
                emulatorId = emulatorId,
                packageId = packageId,
                variantId = variantId,
                status = "DOWNLOADING",
                downloadedApkPath = null,
                downloadedSha256 = null,
                installedVersionName = null,
                appliedSchemaVersion = null,
                lastMessage = "Descargando $filename...",
                updatedAtIso = Instant.now().toString()
            )
        )
        logger.log("DOWNLOAD", "INFO", "Iniciando descarga reanudable de $filename", emulatorId)

        return when (val dl = downloader.download(url, destFile, expectedSha256)) {
            is DownloadResult.Failure -> {
                logger.log("DOWNLOAD", "ERROR", dl.message, emulatorId)
                installStateDao.upsert(
                    EmulatorInstallStateEntity(
                        emulatorId = emulatorId,
                        packageId = packageId,
                        variantId = variantId,
                        status = "FAILED",
                        downloadedApkPath = null,
                        downloadedSha256 = null,
                        installedVersionName = null,
                        appliedSchemaVersion = null,
                        lastMessage = dl.message,
                        updatedAtIso = Instant.now().toString()
                    )
                )
                if (dl.kind == DownloadFailureKind.NETWORK_INTERRUPTED) {
                    Result.retry()
                } else {
                    Result.failure(workDataOf(KEY_ERROR to dl.message))
                }
            }
            is DownloadResult.Success -> {
                val archive = apkInspector.inspectApk(dl.file)
                when (
                    val verdict = ApkVerificationPolicy.verify(
                        actualFileSha256 = dl.sha256Hex,
                        expectedFileSha256 = expectedSha256,
                        expectedPackageId = packageId,
                        expectedSigningCertSha256 = expectedCert,
                        archiveMetadata = archive
                    )
                ) {
                    is ApkVerificationResult.Rejected -> {
                        logger.log("VERIFY", "ERROR", verdict.reason, emulatorId)
                        installStateDao.upsert(
                            EmulatorInstallStateEntity(
                                emulatorId = emulatorId,
                                packageId = packageId,
                                variantId = variantId,
                                status = "FAILED",
                                downloadedApkPath = dl.file.absolutePath,
                                downloadedSha256 = dl.sha256Hex,
                                installedVersionName = null,
                                appliedSchemaVersion = null,
                                lastMessage = verdict.reason,
                                updatedAtIso = Instant.now().toString()
                            )
                        )
                        Result.failure(workDataOf(KEY_ERROR to verdict.reason))
                    }
                    is ApkVerificationResult.Verified -> {
                        val currentInstalled = InstalledEmulatorProbe.inspectPackage(
                            pm = applicationContext.packageManager,
                            id = emulatorId,
                            displayName = emulatorId,
                            packageName = packageId
                        )
                        val installedCode = currentInstalled.versionCode
                        val downloadedCode = verdict.archiveMetadata.versionCode
                        if (currentInstalled.installed && installedCode != null && downloadedCode < installedCode) {
                            dl.file.delete()
                            val downgradeMsg = "Downgrade bloqueado: el APK descargado (v${verdict.archiveMetadata.versionName ?: "?"}, code $downloadedCode) " +
                                "es inferior a la versión ya instalada (v${currentInstalled.versionName ?: "?"}, code $installedCode)."
                            logger.log("VERIFY", "WARN", downgradeMsg, emulatorId)
                            installStateDao.upsert(
                                EmulatorInstallStateEntity(
                                    emulatorId = emulatorId,
                                    packageId = packageId,
                                    variantId = variantId,
                                    status = "DOWNGRADE_BLOCKED",
                                    downloadedApkPath = null,
                                    downloadedSha256 = null,
                                    installedVersionName = currentInstalled.versionName,
                                    appliedSchemaVersion = null,
                                    lastMessage = downgradeMsg,
                                    updatedAtIso = Instant.now().toString()
                                )
                            )
                            return Result.failure(workDataOf(KEY_ERROR to downgradeMsg))
                        }

                        logger.log("VERIFY", "SUCCESS", "APK descargado y verificado (packageId válido, SHA-256=${verdict.fileSha256.take(12)}...).", emulatorId)
                        installStateDao.upsert(
                            EmulatorInstallStateEntity(
                                emulatorId = emulatorId,
                                packageId = packageId,
                                variantId = variantId,
                                status = "VERIFIED",
                                downloadedApkPath = dl.file.absolutePath,
                                downloadedSha256 = dl.sha256Hex,
                                installedVersionName = verdict.archiveMetadata.versionName,
                                appliedSchemaVersion = null,
                                lastMessage = "APK listo para instalar (v${verdict.archiveMetadata.versionName ?: "?"}).",
                                updatedAtIso = Instant.now().toString(),
                                downloadedReleaseTag = releaseTag,
                                downloadedVersionCode = downloadedCode
                            )
                        )
                        Result.success(workDataOf(KEY_APK_PATH to dl.file.absolutePath))
                    }
                }
            }
        }
    }

    companion object {
        const val KEY_EMULATOR_ID = "emulator_id"
        const val KEY_PACKAGE_ID = "package_id"
        const val KEY_VARIANT_ID = "variant_id"
        const val KEY_DOWNLOAD_URL = "download_url"
        const val KEY_FILENAME = "filename"
        const val KEY_EXPECTED_SHA256 = "expected_sha256"
        const val KEY_EXPECTED_CERT_SHA256 = "expected_cert_sha256"
        const val KEY_RELEASE_TAG = "release_tag"
        const val KEY_APK_PATH = "apk_path"
        const val KEY_ERROR = "error"
    }
}
