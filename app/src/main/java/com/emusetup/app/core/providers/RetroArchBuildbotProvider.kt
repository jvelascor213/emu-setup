package com.emusetup.app.core.providers

import com.emusetup.app.core.manifest.ReleaseSourceSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Proveedor específico para RetroArch 64-bit (buildbot.libretro.com/stable/<ver>/android/RetroArch_aarch64.apk).
 */
class RetroArchBuildbotProvider(
    private val httpClient: OkHttpClient,
    private val json: Json,
    private val githubApiBaseUrl: String = "https://api.github.com",
    private val buildbotBaseUrl: String = "https://buildbot.libretro.com",
    private val allowCleartextInTests: Boolean = false
) : ReleaseProvider {

    override fun supports(providerId: String): Boolean = providerId == "retroarch_buildbot"

    override suspend fun resolveAsset(
        source: ReleaseSourceSpec,
        preferPinned: Boolean
    ): Result<ResolvedReleaseAsset> = withContext(Dispatchers.IO) {
        runCatching {
            if (preferPinned && !source.pinnedDownloadUrl.isNullOrBlank()) {
                val safeUrl = requireHttpsUrl(source.pinnedDownloadUrl, allowCleartextInTests)
                return@runCatching ResolvedReleaseAsset(
                    versionTag = source.pinnedVersion,
                    assetName = "RetroArch_aarch64.apk",
                    downloadUrl = safeUrl,
                    isPrerelease = false,
                    expectedSha256 = source.expectedSha256,
                    expectedSigningCertSha256 = source.signingCertSha256,
                    fromPinnedFallback = true
                )
            }

            val repo = source.repo ?: "libretro/RetroArch"
            val apiUrl = requireHttpsUrl("${githubApiBaseUrl.trimEnd('/')}/repos/$repo/releases?per_page=5", allowCleartextInTests)
            val req = Request.Builder()
                .url(apiUrl)
                .header("User-Agent", "EmuSetup/0.2.0")
                .build()
            val body = httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 403 || resp.code == 429) {
                    throw ReleaseProviderException.RateLimited(resp.code, "GitHub limitó peticiones (HTTP ${resp.code}).")
                }
                if (!resp.isSuccessful) {
                    throw ReleaseProviderException.HttpError(resp.code, "GitHub devolvió HTTP ${resp.code}.")
                }
                resp.body?.string() ?: throw ReleaseProviderException.HttpError(resp.code, "Respuesta vacía.")
            }

            val releases = json.decodeFromString<List<GitHubReleaseDto>>(body)
            val latestStable = releases.firstOrNull { !it.draft && (!it.prerelease || source.allowPrerelease) }
                ?: throw ReleaseProviderException.PrereleaseFilteredOut("Sin release estable de RetroArch.")

            val ver = latestStable.tagName.removePrefix("v")
            val candidateUrl = requireHttpsUrl(
                "${buildbotBaseUrl.trimEnd('/')}/stable/$ver/android/RetroArch_aarch64.apk",
                allowCleartextInTests
            )
            val headReq = Request.Builder().url(candidateUrl).head().header("User-Agent", "EmuSetup/0.2.0").build()
            httpClient.newCall(headReq).execute().use { headResp ->
                if (!headResp.isSuccessful) {
                    throw ReleaseProviderException.NoMatchingAsset(
                        "Buildbot no tiene RetroArch_aarch64.apk para $ver (HTTP ${headResp.code})."
                    )
                }
            }

            ResolvedReleaseAsset(
                versionTag = ver,
                assetName = "RetroArch_aarch64.apk",
                downloadUrl = candidateUrl,
                isPrerelease = false,
                expectedSha256 = if (ver == source.pinnedVersion.removePrefix("v")) source.expectedSha256 else null,
                expectedSigningCertSha256 = source.signingCertSha256
            )
        }
    }
}
