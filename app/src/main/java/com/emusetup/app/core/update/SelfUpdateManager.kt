package com.emusetup.app.core.update

import android.content.Context
import com.emusetup.app.BuildConfig
import com.emusetup.app.core.download.AndroidApkInspector
import com.emusetup.app.core.download.ApkVerificationPolicy
import com.emusetup.app.core.download.ApkVerificationResult
import com.emusetup.app.core.download.DownloadResult
import com.emusetup.app.core.download.ResumableDownloader
import com.emusetup.app.core.installer.AppPackageInstaller
import com.emusetup.app.phase0.probe.InstalledEmulatorProbe
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class GitHubSelfReleaseDto(
    @SerialName("tag_name") val tagName: String,
    val name: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val body: String? = null,
    val assets: List<GitHubSelfAssetDto> = emptyList()
)

@Serializable
private data class GitHubSelfAssetDto(
    val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
    val size: Long = 0L
)

data class SelfUpdateReleaseInfo(
    val tagName: String,
    val normalizedVersion: String,
    val isPrerelease: Boolean,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val expectedSha256: String,
    val isMajorIncompatible: Boolean,
    val releaseNotesSummary: String
)

sealed interface SelfUpdateCheckResult {
    data class UpToDate(val currentVersion: String, val latestTag: String) : SelfUpdateCheckResult
    data class UpdateAvailable(val currentVersion: String, val release: SelfUpdateReleaseInfo) : SelfUpdateCheckResult
    data class PrivateOrNoPublicRelease(val message: String) : SelfUpdateCheckResult
    data class Error(val message: String) : SelfUpdateCheckResult
}

sealed interface SelfUpdateDownloadOutcome {
    data class ReadyToInstall(val apkFile: File, val sha256Hex: String, val certSha256: String) : SelfUpdateDownloadOutcome
    data class Blocked(val reason: String) : SelfUpdateDownloadOutcome
}

/**
 * Comprobador puro (testeable en JVM con MockWebServer) de autoactualización de Emu Setup
 * desde GitHub Releases (distribución fuera de Google Play + RF-14).
 *
 * Reglas de seguridad:
 * - Solo HTTPS (salvo allowCleartextInTests en pruebas).
 * - Filtra drafts y prereleases por defecto.
 * - Exige un archivo `.sha256` o `SHA256SUMS.txt` acompañante con el hash del `.apk` (nunca instala sin SHA-256).
 * - Marca cambios de versión mayor como `isMajorIncompatible = true` para exigir aviso explícito antes de instalar.
 */
class SelfUpdateChecker(
    private val httpClient: OkHttpClient,
    private val allowCleartextInTests: Boolean = false
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkForUpdate(
        releasesApiUrl: String,
        currentVersion: String,
        allowPrerelease: Boolean = false
    ): SelfUpdateCheckResult = withContext(Dispatchers.IO) {
        if (!allowCleartextInTests && !releasesApiUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext SelfUpdateCheckResult.Error("URL de autoactualización rechazada: solo se permite HTTPS.")
        }

        val req = Request.Builder()
            .url(releasesApiUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "EmuSetup/$currentVersion")
            .build()

        val releases = try {
            httpClient.newCall(req).execute().use { resp ->
                when (resp.code) {
                    404 -> return@withContext SelfUpdateCheckResult.PrivateOrNoPublicRelease(
                        "No se encontró un release público en esta URL (HTTP 404). " +
                            "Nota PA-12: si el repositorio es privado, publica los releases de autoactualización en un repositorio público."
                    )
                    403, 429 -> return@withContext SelfUpdateCheckResult.Error(
                        "Límite de peticiones de GitHub alcanzado (HTTP ${resp.code}). Inténtalo más tarde."
                    )
                    !in 200..299 -> return@withContext SelfUpdateCheckResult.Error(
                        "Error HTTP ${resp.code} consultando GitHub Releases."
                    )
                    else -> {
                        val raw = resp.body?.string().orEmpty()
                        json.decodeFromString<List<GitHubSelfReleaseDto>>(raw)
                    }
                }
            }
        } catch (t: Throwable) {
            return@withContext SelfUpdateCheckResult.Error("No se pudo consultar actualizaciones: ${t.message}")
        }

        val candidate = releases.firstOrNull { rel ->
            !rel.draft && (allowPrerelease || !rel.prerelease) &&
                rel.assets.any { it.name.endsWith(".apk", ignoreCase = true) }
        } ?: return@withContext SelfUpdateCheckResult.PrivateOrNoPublicRelease(
            if (allowPrerelease) {
                "No hay releases ni pre-releases/betas con APK publicados todavía."
            } else {
                "No hay releases estables con APK publicados todavía. Activa el canal Beta para incluir pre-releases."
            }
        )

        val apkAsset = candidate.assets.first { it.name.endsWith(".apk", ignoreCase = true) }
        if (!allowCleartextInTests && !apkAsset.browserDownloadUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext SelfUpdateCheckResult.Error("URL de APK en release no es HTTPS.")
        }

        val shaAsset = candidate.assets.firstOrNull { asset ->
            asset.name.equals("${apkAsset.name}.sha256", ignoreCase = true) ||
                asset.name.equals("SHA256SUMS.txt", ignoreCase = true) ||
                asset.name.endsWith(".sha256", ignoreCase = true)
        } ?: return@withContext SelfUpdateCheckResult.Error(
            "Release ${candidate.tagName} rechazado por seguridad: falta archivo SHA256SUMS.txt o .sha256 para verificar el APK."
        )

        val expectedSha = fetchExpectedSha256(shaAsset.browserDownloadUrl, apkAsset.name)
            ?: return@withContext SelfUpdateCheckResult.Error(
                "No se pudo leer un SHA-256 válido (64 hex) para ${apkAsset.name} desde ${shaAsset.name}."
            )

        val candidateNorm = normalizeVersion(candidate.tagName)
        val currentNorm = normalizeVersion(currentVersion)
        val cmp = compareSemver(candidate.tagName, currentVersion)

        if (cmp <= 0) {
            return@withContext SelfUpdateCheckResult.UpToDate(
                currentVersion = currentVersion,
                latestTag = candidate.tagName
            )
        }

        val isMajorJump = majorOf(candidateNorm) > majorOf(currentNorm)
        val summary = candidate.body
            ?.lineSequence()
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.take(4)
            ?.joinToString("\n")
            .orEmpty()
            .ifBlank { "Sin notas de versión." }

        SelfUpdateCheckResult.UpdateAvailable(
            currentVersion = currentVersion,
            release = SelfUpdateReleaseInfo(
                tagName = candidate.tagName,
                normalizedVersion = candidateNorm,
                isPrerelease = candidate.prerelease,
                apkName = apkAsset.name,
                apkDownloadUrl = apkAsset.browserDownloadUrl,
                apkSizeBytes = apkAsset.size,
                expectedSha256 = expectedSha,
                isMajorIncompatible = isMajorJump,
                releaseNotesSummary = summary
            )
        )
    }

    private fun fetchExpectedSha256(url: String, apkName: String): String? {
        if (!allowCleartextInTests && !url.startsWith("https://", ignoreCase = true)) return null
        val req = Request.Builder().url(url).header("User-Agent", "EmuSetup/1.0.0").build()
        val text = runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string().orEmpty()
            }
        }.getOrNull() ?: return null

        return parseSha256ForFile(text, apkName)
    }

    companion object {
        private val shaLineRegex = Regex("""^([0-9a-fA-F]{64})(?:\s+\*?(.+))?$""")

        fun parseSha256ForFile(content: String, targetFileName: String): String? {
            val lines = content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            // Prioridad 1: línea que nombra exactamente el archivo APK
            for (line in lines) {
                val m = shaLineRegex.matchEntire(line) ?: continue
                val hash = m.groupValues[1].lowercase()
                val fileRef = m.groupValues[2].trim()
                if (fileRef.isNotEmpty() && (fileRef.equals(targetFileName, ignoreCase = true) || fileRef.endsWith("/$targetFileName", ignoreCase = true))) {
                    return hash
                }
            }
            // Prioridad 2: archivo .sha256 de una sola línea solo con el hash
            if (lines.size == 1) {
                val m = shaLineRegex.matchEntire(lines.first())
                if (m != null && m.groupValues[2].isBlank()) {
                    return m.groupValues[1].lowercase()
                }
            }
            return null
        }

        fun normalizeVersion(raw: String): String {
            return raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore("-")
                .substringBefore("+")
        }

        fun majorOf(normalizedVersion: String): Int =
            normalizedVersion.split('.').firstOrNull()?.toIntOrNull() ?: 0

        /**
         * Comparación SemVer con soporte para sufijos pre-release (`1.0.1-pre.1 < 1.0.1-pre.2 < 1.0.1 < 1.0.2-beta.1`).
         * Devuelve >0 si `a > b`, 0 si iguales, <0 si `a < b`.
         */
        fun compareSemver(a: String, b: String): Int {
            val pa = normalizeVersion(a).split('.').map { it.toIntOrNull() ?: 0 }
            val pb = normalizeVersion(b).split('.').map { it.toIntOrNull() ?: 0 }
            val len = maxOf(pa.size, pb.size, 3)
            for (i in 0 until len) {
                val va = pa.getOrElse(i) { 0 }
                val vb = pb.getOrElse(i) { 0 }
                if (va != vb) return va.compareTo(vb)
            }
            val preA = extractPrerelease(a)
            val preB = extractPrerelease(b)
            if (preA == null && preB == null) return 0
            if (preA == null) return 1 // estable > pre-release de la misma base
            if (preB == null) return -1
            val segsA = preA.split('.', '-')
            val segsB = preB.split('.', '-')
            val preLen = maxOf(segsA.size, segsB.size)
            for (i in 0 until preLen) {
                val sa = segsA.getOrNull(i) ?: return -1
                val sb = segsB.getOrNull(i) ?: return 1
                val na = sa.toIntOrNull()
                val nb = sb.toIntOrNull()
                val cmp = if (na != null && nb != null) na.compareTo(nb) else sa.compareTo(sb, ignoreCase = true)
                if (cmp != 0) return cmp
            }
            return 0
        }

        private fun extractPrerelease(raw: String): String? {
            val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("+")
            val idx = cleaned.indexOf('-')
            return if (idx >= 0 && idx + 1 < cleaned.length) cleaned.substring(idx + 1) else null
        }
    }
}

@Singleton
class AndroidSelfUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val appPackageInstaller: AppPackageInstaller
) {
    private val checker = SelfUpdateChecker(httpClient)
    private val downloader = ResumableDownloader(httpClient)
    private val apkInspector = AndroidApkInspector(context.packageManager)
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun currentVersionName(): String = BuildConfig.VERSION_NAME

    fun isBetaChannelEnabled(): Boolean = prefs.getBoolean(KEY_ALLOW_BETA, false)

    fun setBetaChannelEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ALLOW_BETA, enabled).apply()
    }

    fun defaultReleasesApiUrl(): String =
        "https://api.github.com/repos/jvelascor213/emu-setup/releases?per_page=10"

    suspend fun checkForUpdate(
        releasesApiUrl: String = defaultReleasesApiUrl(),
        allowPrerelease: Boolean = isBetaChannelEnabled()
    ): SelfUpdateCheckResult =
        checker.checkForUpdate(
            releasesApiUrl = releasesApiUrl,
            currentVersion = BuildConfig.VERSION_NAME,
            allowPrerelease = allowPrerelease
        )

    /**
     * Descarga el APK de autoactualización, verifica SHA-256 y exige que el certificado de firma
     * coincida EXACTAMENTE con el certificado de la app instalada actualmente antes de abrir PackageInstaller.
     */
    suspend fun downloadAndVerifyUpdate(release: SelfUpdateReleaseInfo): SelfUpdateDownloadOutcome =
        withContext(Dispatchers.IO) {
            val ownInstalled = InstalledEmulatorProbe.inspectPackage(
                pm = context.packageManager,
                id = "emu_setup_self",
                displayName = "Emu Setup",
                packageName = context.packageName
            )
            val ownCert = ownInstalled.signingCertSha256.firstOrNull()
                ?: return@withContext SelfUpdateDownloadOutcome.Blocked(
                    "No se pudo leer el certificado de firma actual de Emu Setup para validar la actualización."
                )

            val updateDir = File(context.cacheDir, "self_updates").apply { mkdirs() }
            val targetApk = File(updateDir, release.apkName)

            val dl = downloader.download(
                url = release.apkDownloadUrl,
                destinationFile = targetApk,
                expectedSha256 = release.expectedSha256
            )
            if (dl is DownloadResult.Failure) {
                return@withContext SelfUpdateDownloadOutcome.Blocked(dl.message)
            }
            val downloaded = dl as DownloadResult.Success
            val archiveMeta = apkInspector.inspectApk(targetApk)

            when (val verify = ApkVerificationPolicy.verify(
                actualFileSha256 = downloaded.sha256Hex,
                expectedFileSha256 = release.expectedSha256,
                expectedPackageId = context.packageName,
                expectedSigningCertSha256 = ownCert,
                archiveMetadata = archiveMeta,
                requirePinnedHashes = true
            )) {
                is ApkVerificationResult.Verified -> SelfUpdateDownloadOutcome.ReadyToInstall(
                    apkFile = targetApk,
                    sha256Hex = verify.fileSha256,
                    certSha256 = ownCert
                )
                is ApkVerificationResult.Rejected -> {
                    targetApk.delete()
                    SelfUpdateDownloadOutcome.Blocked(
                        "Actualización rechazada por verificación criptográfica: ${verify.reason}"
                    )
                }
            }
        }

    suspend fun launchVerifiedSelfInstall(
        apkFile: File,
        expectedSha256: String,
        expectedCertSha256: String
    ): Result<Unit> =
        appPackageInstaller.verifyAndStartInstall(
            emulatorId = "emu_setup_self",
            apkFile = apkFile,
            expectedPackageId = context.packageName,
            expectedSha256 = expectedSha256,
            expectedSigningCertSha256 = expectedCertSha256,
            onProgress = {}
        )

    /** Limpia archivos parciales antiguos en caché de descargas/actualizaciones para evitar acumulación. */
    fun cleanupOrphanedCacheFiles(maxAgeMs: Long = 7L * 24L * 60L * 60L * 1000L): Int {
        val now = System.currentTimeMillis()
        var deleted = 0
        val dirs = listOf(
            File(context.cacheDir, "self_updates"),
            File(context.cacheDir, "probe_apk_staging")
        )
        for (dir in dirs) {
            dir.listFiles()?.forEach { f ->
                if (f.isFile && (now - f.lastModified()) > maxAgeMs) {
                    if (f.delete()) deleted++
                }
            }
        }
        return deleted
    }

    companion object {
        private const val PREFS_NAME = "emu_setup_update_prefs"
        private const val KEY_ALLOW_BETA = "allow_beta_prereleases"
    }
}
