package com.emusetup.app.core.providers

import com.emusetup.app.core.manifest.ReleaseSourceSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant

@Serializable
internal data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("published_at") val publishedAt: String? = null,
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
internal data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    @SerialName("updated_at") val updatedAt: String? = null
)

class GitHubReleaseProvider(
    private val httpClient: OkHttpClient,
    private val json: Json,
    private val apiBaseUrl: String = "https://api.github.com",
    private val allowCleartextInTests: Boolean = false
) : ReleaseProvider {

    override fun supports(providerId: String): Boolean =
        providerId == "github_release" || providerId == "github_tag"

    override suspend fun resolveAsset(
        source: ReleaseSourceSpec,
        preferPinned: Boolean
    ): Result<ResolvedReleaseAsset> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = requireNotNull(source.repo) { "Falta campo 'repo' para proveedor GitHub." }
            val regex = Regex(source.assetRegex)

            // Si estamos en modo fijado y tenemos URL fijada directa, se puede usar tras validar HTTPS
            if (preferPinned && !source.pinnedDownloadUrl.isNullOrBlank() && source.provider != "github_tag") {
                val safeUrl = requireHttpsUrl(source.pinnedDownloadUrl, allowCleartextInTests)
                val fileName = safeUrl.substringBefore('?').substringAfterLast('/')
                return@runCatching ResolvedReleaseAsset(
                    versionTag = source.tag ?: source.pinnedVersion,
                    assetName = fileName,
                    downloadUrl = safeUrl,
                    isPrerelease = source.allowPrerelease,
                    expectedSha256 = source.expectedSha256,
                    expectedSigningCertSha256 = source.signingCertSha256,
                    fromPinnedFallback = true
                )
            }

            val base = apiBaseUrl.trimEnd('/')
            val endpoint = when {
                (preferPinned || source.provider == "github_tag") && !source.tag.isNullOrBlank() ->
                    "$base/repos/$repo/releases/tags/${source.tag}"
                else ->
                    "$base/repos/$repo/releases?per_page=10"
            }

            val body = executeGet(endpoint)
            val candidates: List<GitHubReleaseDto> = if (endpoint.contains("/releases/tags/")) {
                listOf(json.decodeFromString<GitHubReleaseDto>(body))
            } else {
                json.decodeFromString<List<GitHubReleaseDto>>(body)
            }

            val nonDraft = candidates.filterNot { it.draft }
            val eligible = nonDraft.filter { !it.prerelease || source.allowPrerelease }
            if (eligible.isEmpty()) {
                if (nonDraft.any { it.prerelease }) {
                    throw ReleaseProviderException.PrereleaseFilteredOut(
                        "Solo se encontraron prereleases en $repo y allow_prerelease=false."
                    )
                }
                throw ReleaseProviderException.NoMatchingAsset("No hay releases publicados en $repo.")
            }

            for (rel in eligible) {
                val matched = rel.assets.firstOrNull { regex.containsMatchIn(it.name) }
                if (matched != null) {
                    val safeUrl = requireHttpsUrl(matched.browserDownloadUrl, allowCleartextInTests)
                    return@runCatching ResolvedReleaseAsset(
                        versionTag = rel.tagName,
                        assetName = matched.name,
                        downloadUrl = safeUrl,
                        isPrerelease = rel.prerelease,
                        expectedSha256 = if (rel.tagName == source.tag || rel.tagName.removePrefix("v") == source.pinnedVersion.removePrefix("v")) {
                            source.expectedSha256
                        } else {
                            null
                        },
                        expectedSigningCertSha256 = source.signingCertSha256,
                        publishedAtMs = parseIsoToMillis(matched.updatedAt ?: rel.publishedAt)
                    )
                }
            }

            throw ReleaseProviderException.NoMatchingAsset(
                "Ningún asset en $repo coincide con '${source.assetRegex}'."
            )
        }
    }

    private fun executeGet(url: String): String {
        val safeUrl = requireHttpsUrl(url, allowCleartextInTests)
        val req = Request.Builder()
            .url(safeUrl)
            .header("User-Agent", "EmuSetup/0.2.0")
            .header("Accept", "application/vnd.github+json")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            when {
                resp.code == 403 || resp.code == 429 ->
                    throw ReleaseProviderException.RateLimited(resp.code, "GitHub limitó peticiones (HTTP ${resp.code}).")
                !resp.isSuccessful ->
                    throw ReleaseProviderException.HttpError(resp.code, "GitHub devolvió HTTP ${resp.code} en $safeUrl.")
                else -> return resp.body?.string() ?: throw ReleaseProviderException.HttpError(resp.code, "Respuesta vacía.")
            }
        }
    }

    private fun parseIsoToMillis(iso: String?): Long? =
        iso?.takeIf { it.isNotBlank() }?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
}
