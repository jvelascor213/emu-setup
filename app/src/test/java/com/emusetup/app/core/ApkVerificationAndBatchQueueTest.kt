package com.emusetup.app.core

import com.emusetup.app.core.download.ApkArchiveMetadata
import com.emusetup.app.core.download.ApkRejectionCode
import com.emusetup.app.core.download.ApkVerificationPolicy
import com.emusetup.app.core.download.ApkVerificationResult
import com.emusetup.app.core.installer.AppInstallStatus
import com.emusetup.app.core.installer.BatchInstallQueueState
import com.emusetup.app.core.installer.InstallQueueItem
import com.emusetup.app.core.installer.QueueItemOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkVerificationAndBatchQueueTest {

    private val validMeta = ApkArchiveMetadata(
        packageName = "dev.eden.eden_emulator",
        versionName = "0.2.1",
        versionCode = 100L,
        signingCertSha256 = listOf("7fca26483b2d1b3dc3e6d9bb836e2fee18f09dc644353befd2fce8606bd2a40a")
    )

    @Test
    fun apkVerificationPolicy_allowsDirectDownloadWithoutPinnedHash_andRejectsMismatch() {
        val hash = "a".repeat(64)
        val cert = validMeta.signingCertSha256.first()

        // Modo directo (por defecto): sin hash ni cert fijados NO bloquea si el APK y packageId son válidos
        val directNoHash = ApkVerificationPolicy.verify(hash, null, "dev.eden.eden_emulator", null, validMeta)
        assertTrue(directNoHash is ApkVerificationResult.Verified)

        val directWithCertOnly = ApkVerificationPolicy.verify(hash, null, "dev.eden.eden_emulator", cert, validMeta)
        assertTrue(directWithCertOnly is ApkVerificationResult.Verified)

        val okBoth = ApkVerificationPolicy.verify(hash, hash, "dev.eden.eden_emulator", cert, validMeta)
        assertTrue(okBoth is ApkVerificationResult.Verified)

        // Si se declara un hash o cert y NO coincide, SIEMPRE rechaza
        val wrongHash = ApkVerificationPolicy.verify(hash, "b".repeat(64), "dev.eden.eden_emulator", cert, validMeta)
        assertEquals(ApkRejectionCode.SHA256_MISMATCH, (wrongHash as ApkVerificationResult.Rejected).code)

        val wrongPkg = ApkVerificationPolicy.verify(hash, null, "other.pkg", cert, validMeta)
        assertEquals(ApkRejectionCode.PACKAGE_ID_MISMATCH, (wrongPkg as ApkVerificationResult.Rejected).code)

        val wrongCert = ApkVerificationPolicy.verify(hash, null, "dev.eden.eden_emulator", "f".repeat(64), validMeta)
        assertEquals(ApkRejectionCode.SIGNING_CERT_MISMATCH, (wrongCert as ApkVerificationResult.Rejected).code)

        // En modo estricto (autoactualización), la ausencia de hash sigue rechazándose
        val strictMissingHash = ApkVerificationPolicy.verify(
            hash, null, "dev.eden.eden_emulator", cert, validMeta, requirePinnedHashes = true
        )
        assertEquals(ApkRejectionCode.MISSING_EXPECTED_SHA256, (strictMissingHash as ApkVerificationResult.Rejected).code)
    }

    @Test
    fun batchInstallQueue_continuesWithRemainingAppsWhenOneCancelledOrConflicted() {
        val queue = BatchInstallQueueState(
            listOf(
                InstallQueueItem("azahar", "io.github.lime3ds.android"),
                InstallQueueItem("eden", "dev.eden.eden_emulator"),
                InstallQueueItem("cemu", "info.cemu.cemu"),
                InstallQueueItem("retroarch", "com.retroarch.aarch64")
            )
        )

        assertEquals("azahar", queue.nextPending()?.emulatorId)
        queue.markInProgress("azahar")
        queue.recordResult("azahar", AppInstallStatus.SUCCESS, "OK")

        assertEquals("eden", queue.nextPending()?.emulatorId)
        queue.recordResult("eden", AppInstallStatus.USER_ABORTED, "Cancelado por usuario")

        assertEquals("cemu", queue.nextPending()?.emulatorId)
        queue.recordResult("cemu", AppInstallStatus.CONFLICT, "Firma distinta")

        // La cola continúa sin bloquearse hasta retroarch
        assertEquals("retroarch", queue.nextPending()?.emulatorId)
        queue.recordResult("retroarch", AppInstallStatus.SUCCESS, "OK")

        assertTrue(queue.isFinished())
        assertEquals(QueueItemOutcome.INSTALLED, queue.items[0].outcome)
        assertEquals(QueueItemOutcome.USER_CANCELLED, queue.items[1].outcome)
        assertEquals(QueueItemOutcome.CONFLICT_NEEDS_UNINSTALL, queue.items[2].outcome)
        assertEquals(QueueItemOutcome.INSTALLED, queue.items[3].outcome)
    }
}
