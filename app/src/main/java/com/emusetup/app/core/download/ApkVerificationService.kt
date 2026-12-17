package com.emusetup.app.core.download

import android.content.pm.PackageManager
import com.emusetup.app.phase0.probe.InstalledEmulatorProbe
import java.io.File

data class ApkArchiveMetadata(
    val packageName: String,
    val versionName: String?,
    val versionCode: Long,
    val signingCertSha256: List<String>
)

sealed interface ApkVerificationResult {
    data class Verified(
        val fileSha256: String,
        val archiveMetadata: ApkArchiveMetadata
    ) : ApkVerificationResult

    data class Rejected(
        val reason: String,
        val code: ApkRejectionCode
    ) : ApkVerificationResult
}

enum class ApkRejectionCode {
    MISSING_EXPECTED_SHA256,
    MISSING_EXPECTED_SIGNING_CERT,
    SHA256_MISMATCH,
    INVALID_APK_ARCHIVE,
    PACKAGE_ID_MISMATCH,
    SIGNING_CERT_MISMATCH
}

/**
 * Verificación obligatoria antes de instalar un APK (RF-04 y requisitos de seguridad):
 * exige coincidencia de SHA-256 del archivo, packageId y certificado de firma SHA-256.
 */
object ApkVerificationPolicy {

    fun verify(
        actualFileSha256: String,
        expectedFileSha256: String?,
        expectedPackageId: String,
        expectedSigningCertSha256: String?,
        archiveMetadata: ApkArchiveMetadata?
    ): ApkVerificationResult {
        if (expectedFileSha256.isNullOrBlank()) {
            return ApkVerificationResult.Rejected(
                reason = "El manifiesto no fija expected_sha256 para $expectedPackageId; instalación bloqueada por política de seguridad.",
                code = ApkRejectionCode.MISSING_EXPECTED_SHA256
            )
        }
        if (expectedSigningCertSha256.isNullOrBlank()) {
            return ApkVerificationResult.Rejected(
                reason = "El manifiesto no fija signing_cert_sha256 para $expectedPackageId; instalación bloqueada por política de seguridad.",
                code = ApkRejectionCode.MISSING_EXPECTED_SIGNING_CERT
            )
        }
        if (!actualFileSha256.equals(expectedFileSha256, ignoreCase = true)) {
            return ApkVerificationResult.Rejected(
                reason = "SHA-256 del APK no coincide (esperado=$expectedFileSha256, real=$actualFileSha256).",
                code = ApkRejectionCode.SHA256_MISMATCH
            )
        }
        if (archiveMetadata == null) {
            return ApkVerificationResult.Rejected(
                reason = "No se pudo inspeccionar el archivo APK (archivo corrupto o firma ilegible).",
                code = ApkRejectionCode.INVALID_APK_ARCHIVE
            )
        }
        if (archiveMetadata.packageName != expectedPackageId) {
            return ApkVerificationResult.Rejected(
                reason = "El APK pertenece al paquete '${archiveMetadata.packageName}', pero se esperaba '$expectedPackageId'.",
                code = ApkRejectionCode.PACKAGE_ID_MISMATCH
            )
        }
        val certMatches = archiveMetadata.signingCertSha256.any {
            it.equals(expectedSigningCertSha256, ignoreCase = true)
        }
        if (!certMatches) {
            return ApkVerificationResult.Rejected(
                reason = "El certificado de firma del APK no coincide con el fingerprint fijado en el manifiesto.",
                code = ApkRejectionCode.SIGNING_CERT_MISMATCH
            )
        }

        return ApkVerificationResult.Verified(
            fileSha256 = actualFileSha256.lowercase(),
            archiveMetadata = archiveMetadata
        )
    }
}

class AndroidApkInspector(private val packageManager: PackageManager) {

    fun inspectApk(apkFile: File): ApkArchiveMetadata? {
        if (!apkFile.exists()) return null
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
        val info = packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return null
        val signers = info.signingInfo?.let { si ->
            if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
        }?.map { InstalledEmulatorProbe.sha256Hex(it.toByteArray()) }.orEmpty()

        return ApkArchiveMetadata(
            packageName = info.packageName,
            versionName = info.versionName,
            versionCode = info.longVersionCode,
            signingCertSha256 = signers
        )
    }
}
