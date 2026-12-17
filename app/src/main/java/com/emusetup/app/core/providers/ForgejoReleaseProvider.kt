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
internal data class ForgejoReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("published_at") val publishedAt: String? = null,
    val assets: List<ForgejoAssetDto> = emptyList()
)

@Serializable
internal data class ForgejoAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    @SerialName("created_at") val createdAt: String? = null
)

/**
 * Proveedor Forgejo / Gitea (p. ej. git.eden-emu.dev para Eden y Banana Native).
 * Corrige el defecto del prototipo: filtra estrictamente draft y prerelease salvo opt-in en el manifiesto.
 */
class ForgejoReleaseProvider(
    private val httpClient: OkHttpClient,
    private val json: Json,
    private val allowCleartextInTests: Boolean = false
) : ReleaseProvider {

    override fun supports(providerId: String): Boolean = providerId == "forgejo_release"

    override suspend fun resolveAsset(
        source: ReleaseSourceSpec,
        preferPinned: Boolean
    ): Result<ResolvedReleaseAsset> = withContext(Dispatchers.IO) {
        runCatching {
            val regex = Regex(source.assetRegex)

            if (preferPinned && !source.pinnedDownloadUrl.isNullOrBlank()) {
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

            val apiUrl = source.apiUrl ?: run {
                val host = requireNotNull(source.host) { "Falta 'api_url' o 'host' para proveedor Forgejo." }
                val repo = requireNotNull(source.repo) { "Falta 'repo' para proveedor Forgejo." }
                "https://$host/api/v1/repos/$repo/releases?limit=10"
            }

            val body = executeGet(apiUrl)
            val releases = json.decodeFromString<List<ForgejoReleaseDto>>(body)
            val nonDraft = releases.filterNot { it.draft }
            val eligible = nonDraft.filter { !it.prerelease || source.allowPrerelease }

            if (eligible.isEmpty()) {
                if (nonDraft.any { it.prerelease }) {
                    throw ReleaseProviderException.PrereleaseFilteredOut(
                        "Forgejo solo devolvió prereleases y allow_prerelease=false."
                    )
                }
                throw ReleaseProviderException.NoMatchingAsset("No hay releases estables disponibles en Forgejo.")
            }

            val ordered = if (preferPinned && !source.tag.isNullOrBlank()) {
                val exact = eligible.filter { it.tagName == source.tag }
                exact.ifEmpty { eligible }
            } else {
                eligible
            }

            for (rel in ordered) {
                val matched = rel.assets.firstOrNull { regex.containsMatchIn(it.name) }
                if (matched != null) {
                    val safeUrl = requireHttpsUrl(matched.browserDownloadUrl, allowCleartextInTests)
                    return@runCatching ResolvedReleaseAsset(
                        versionTag = rel.tagName,
                        assetName = matched.name,
                        downloadUrl = safeUrl,
                        isPrerelease = rel.prerelease,
                        expectedSha256 = if (rel.tagName == source.tag) source.expectedSha256 else null,
                        expectedSigningCertSha256 = source.signingCertSha256,
                        publishedAtMs = parseIsoToMillis(matched.createdAt ?: rel.publishedAt)
                    )
                }
            }

            throw ReleaseProviderException.NoMatchingAsset(
                "Ningún asset en Forgejo coincide con '${source.assetRegex}'."
            )
        }
    }

    private fun executeGet(url: String): String {
        val safeUrl = requireHttpsUrl(url, allowCleartextInTests)
        val req = Request.Builder()
            .url(safeUrl)
            .header("User-Agent", "EmuSetup/0.2.0")
            .header("Accept", "application/json")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            when {
                resp.code == 403 || resp.code == 429 ->
                    throw ReleaseProviderException.RateLimited(resp.code, "Forgejo limitó peticiones (HTTP ${resp.code}).")
                !resp.isSuccessful ->
                    throw ReleaseProviderException.HttpError(resp.code, "Forgejo devolvió HTTP ${resp.code} en $safeUrl.")
                else -> return resp.body?.string() ?: throw ReleaseProviderException.HttpError(resp.code, "Respuesta vacía.")
            }
        }
    }

    private fun parseIsoToMillis(iso: String?): Long? =
        iso?.takeIf { it.isNotBlank() }?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
}
