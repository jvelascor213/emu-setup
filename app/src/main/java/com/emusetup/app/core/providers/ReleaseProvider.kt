package com.emusetup.app.core.providers

import com.emusetup.app.core.manifest.ReleaseSourceSpec

data class ResolvedReleaseAsset(
    val versionTag: String,
    val assetName: String,
    val downloadUrl: String,
    val isPrerelease: Boolean,
    val expectedSha256: String?,
    val expectedSigningCertSha256: String?,
    val fromPinnedFallback: Boolean = false,
    val publishedAtMs: Long? = null
)

sealed class ReleaseProviderException(message: String) : Exception(message) {
    class RateLimited(val httpCode: Int, message: String) : ReleaseProviderException(message)
    class HttpError(val httpCode: Int, message: String) : ReleaseProviderException(message)
    class NoMatchingAsset(message: String) : ReleaseProviderException(message)
    class PrereleaseFilteredOut(message: String) : ReleaseProviderException(message)
    class InsecureUrlRejected(url: String) : ReleaseProviderException("URL insegura rechazada (solo HTTPS): $url")
}

interface ReleaseProvider {
    fun supports(providerId: String): Boolean

    /**
     * Resuelve el asset a descargar. Por defecto respeta la versión FIJADA en el manifiesto (RF-13)
     * y filtra prereleases salvo que `source.allowPrerelease == true` (RF-04).
     */
    suspend fun resolveAsset(
        source: ReleaseSourceSpec,
        preferPinned: Boolean = true
    ): Result<ResolvedReleaseAsset>
}

internal fun requireHttpsUrl(url: String, allowCleartextInTests: Boolean): String {
    if (!allowCleartextInTests && !url.startsWith("https://", ignoreCase = true)) {
        throw ReleaseProviderException.InsecureUrlRejected(url)
    }
    return url
}
