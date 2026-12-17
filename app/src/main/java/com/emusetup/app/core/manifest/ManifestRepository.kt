package com.emusetup.app.core.manifest

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

enum class ManifestOrigin {
    REMOTE_VERIFIED,
    CACHED_VERIFIED,
    EMBEDDED_VERIFIED
}

data class LoadedManifest(
    val manifest: EmuManifest,
    val origin: ManifestOrigin,
    val signatureKeyId: String,
    val warning: String? = null
)

@Singleton
class ManifestRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    private val cacheDir: File
        get() = File(context.filesDir, "manifest_cache").apply { mkdirs() }

    private val cachedManifestFile: File get() = File(cacheDir, "manifest.json")
    private val cachedSigFile: File get() = File(cacheDir, "manifest.json.sig")

    suspend fun loadManifest(
        remoteManifestUrl: String? = null,
        publicKeyBase64: String = ManifestSignatureVerifier.EMBEDDED_DEV_PUBLIC_KEY_BASE64
    ): Result<LoadedManifest> = withContext(Dispatchers.IO) {
        var remoteWarning: String? = null

        if (!remoteManifestUrl.isNullOrBlank()) {
            val remoteResult = fetchAndVerifyRemote(remoteManifestUrl, publicKeyBase64)
            remoteResult.onSuccess { loaded ->
                return@withContext Result.success(loaded)
            }.onFailure { err ->
                remoteWarning = "Manifiesto remoto rechazado/no disponible (${err.message}); usando respaldo local verificado."
            }
        }

        if (cachedManifestFile.exists() && cachedSigFile.exists()) {
            val cachedRes = verifyAndDecode(
                payloadBytes = cachedManifestFile.readBytes(),
                sigBytes = cachedSigFile.readBytes(),
                origin = ManifestOrigin.CACHED_VERIFIED,
                publicKeyBase64 = publicKeyBase64,
                warning = remoteWarning
            )
            if (cachedRes.isSuccess) return@withContext cachedRes
        }

        runCatching {
            val payloadBytes = context.assets.open(EMBEDDED_MANIFEST_ASSET).use { it.readBytes() }
            val sigBytes = context.assets.open(EMBEDDED_SIG_ASSET).use { it.readBytes() }
            verifyAndDecode(
                payloadBytes = payloadBytes,
                sigBytes = sigBytes,
                origin = ManifestOrigin.EMBEDDED_VERIFIED,
                publicKeyBase64 = publicKeyBase64,
                warning = remoteWarning
            ).getOrThrow()
        }
    }

    private fun fetchAndVerifyRemote(
        remoteManifestUrl: String,
        publicKeyBase64: String
    ): Result<LoadedManifest> = runCatching {
        require(remoteManifestUrl.startsWith("https://")) { "Solo se permiten URLs HTTPS para el manifiesto." }
        val sigUrl = "$remoteManifestUrl.sig"

        val payloadBytes = httpGetBytes(remoteManifestUrl)
        val sigBytes = httpGetBytes(sigUrl)

        val loaded = verifyAndDecode(
            payloadBytes = payloadBytes,
            sigBytes = sigBytes,
            origin = ManifestOrigin.REMOTE_VERIFIED,
            publicKeyBase64 = publicKeyBase64,
            warning = null
        ).getOrThrow()

        cachedManifestFile.writeBytes(payloadBytes)
        cachedSigFile.writeBytes(sigBytes)
        loaded
    }

    internal fun verifyAndDecode(
        payloadBytes: ByteArray,
        sigBytes: ByteArray,
        origin: ManifestOrigin,
        publicKeyBase64: String,
        warning: String?
    ): Result<LoadedManifest> = runCatching {
        val sig = json.decodeFromString<DetachedManifestSignature>(sigBytes.decodeToString())
        when (val verdict = ManifestSignatureVerifier.verify(payloadBytes, sig, publicKeyBase64)) {
            is SignatureVerificationResult.Invalid -> error(verdict.reason)
            SignatureVerificationResult.Valid -> Unit
        }
        val parsed = json.decodeFromString<EmuManifest>(payloadBytes.decodeToString())
        LoadedManifest(
            manifest = parsed,
            origin = origin,
            signatureKeyId = sig.keyId,
            warning = warning
        )
    }

    private fun httpGetBytes(url: String): ByteArray {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "EmuSetup/0.2.0")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} al descargar $url")
            return resp.body?.bytes() ?: error("Respuesta vacía para $url")
        }
    }

    companion object {
        const val EMBEDDED_MANIFEST_ASSET = "manifest/manifest.json"
        const val EMBEDDED_SIG_ASSET = "manifest/manifest.json.sig"
    }
}
