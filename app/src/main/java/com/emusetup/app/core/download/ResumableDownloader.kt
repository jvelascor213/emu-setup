package com.emusetup.app.core.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest

data class DownloadProgress(
    val bytesDownloaded: Long,
    val totalBytes: Long?,
    val resumedFromBytes: Long
) {
    val fraction: Float
        get() = if (totalBytes != null && totalBytes > 0L) {
            (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

sealed interface DownloadResult {
    data class Success(
        val file: File,
        val sha256Hex: String,
        val bytesTotal: Long,
        val wasResumed: Boolean
    ) : DownloadResult

    data class Failure(
        val kind: DownloadFailureKind,
        val message: String,
        val httpCode: Int? = null,
        val expectedSha256: String? = null,
        val actualSha256: String? = null
    ) : DownloadResult
}

enum class DownloadFailureKind {
    INSECURE_URL,
    RATE_LIMITED,
    HTTP_ERROR,
    NETWORK_INTERRUPTED,
    HASH_MISMATCH,
    INSUFFICIENT_SPACE,
    IO_ERROR
}

/**
 * Descargador HTTP/HTTPS reanudable con verificación SHA-256 obligatoria antes de publicar el archivo final (RF-04).
 * Escribe en `<destino>.part` y solo promueve a `<destino>` si el archivo está íntegro.
 * Comprueba espacio libre antes de descargar para evitar estado corrupto por disco lleno.
 */
class ResumableDownloader(
    private val httpClient: OkHttpClient,
    private val allowCleartextInTests: Boolean = false,
    private val minSafetyMarginBytes: Long = 16L * 1024L * 1024L,
    private val usableSpaceProvider: (File) -> Long = { dir -> dir.usableSpace }
) {

    suspend fun download(
        url: String,
        destinationFile: File,
        expectedSha256: String? = null,
        onProgress: (DownloadProgress) -> Unit = {}
    ): DownloadResult = withContext(Dispatchers.IO) {
        if (!allowCleartextInTests && !url.startsWith("https://", ignoreCase = true)) {
            return@withContext DownloadResult.Failure(
                kind = DownloadFailureKind.INSECURE_URL,
                message = "URL rechazada (solo HTTPS permitido): $url"
            )
        }

        destinationFile.parentFile?.mkdirs()

        // Reusar archivo ya existente si coincide con el SHA-256 esperado
        if (destinationFile.exists() && destinationFile.length() > 0L && !expectedSha256.isNullOrBlank()) {
            val existingHash = computeSha256(destinationFile)
            if (existingHash.equals(expectedSha256, ignoreCase = true)) {
                return@withContext DownloadResult.Success(
                    file = destinationFile,
                    sha256Hex = existingHash,
                    bytesTotal = destinationFile.length(),
                    wasResumed = false
                )
            } else {
                destinationFile.delete()
            }
        }

        val partFile = File(destinationFile.parentFile, "${destinationFile.name}.part")
        val existingPartBytes = if (partFile.exists()) partFile.length() else 0L

        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", "EmuSetup/1.0.0")
        if (existingPartBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingPartBytes-")
        }

        try {
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 403 || resp.code == 429) {
                    return@withContext DownloadResult.Failure(
                        kind = DownloadFailureKind.RATE_LIMITED,
                        message = "El servidor limitó la descarga (HTTP ${resp.code}).",
                        httpCode = resp.code
                    )
                }

                if (resp.code == 416) {
                    // Range inválido: limpiar .part corrupto
                    partFile.delete()
                    return@withContext DownloadResult.Failure(
                        kind = DownloadFailureKind.HTTP_ERROR,
                        message = "Rango de reanudación inválido (HTTP 416); .part reiniciado para reintentar.",
                        httpCode = 416
                    )
                }

                if (!resp.isSuccessful) {
                    return@withContext DownloadResult.Failure(
                        kind = DownloadFailureKind.HTTP_ERROR,
                        message = "Error HTTP ${resp.code} descargando $url",
                        httpCode = resp.code
                    )
                }

                val isResumed = resp.code == 206 && existingPartBytes > 0L
                val resumeOffset = if (isResumed) existingPartBytes else 0L
                val body = resp.body ?: return@withContext DownloadResult.Failure(
                    kind = DownloadFailureKind.IO_ERROR,
                    message = "Respuesta HTTP sin cuerpo."
                )

                val bodyLen = body.contentLength().takeIf { it >= 0L }
                val totalExpectedBytes = bodyLen?.let { resumeOffset + it }

                // Comprobación previa de espacio libre (RNF robustez: disco lleno no corrompe estado)
                val targetDir = destinationFile.parentFile ?: destinationFile
                val usableBytes = usableSpaceProvider(targetDir)
                val remainingToWrite = bodyLen ?: 0L
                if (usableBytes > 0L && remainingToWrite > 0L && usableBytes < (remainingToWrite + minSafetyMarginBytes)) {
                    return@withContext DownloadResult.Failure(
                        kind = DownloadFailureKind.INSUFFICIENT_SPACE,
                        message = "Espacio insuficiente en disco: disponibles ${usableBytes / (1024 * 1024)} MB, " +
                            "requeridos ${(remainingToWrite + minSafetyMarginBytes) / (1024 * 1024)} MB (incluye margen de seguridad)."
                    )
                }

                var written = resumeOffset
                body.byteStream().use { input ->
                    FileOutputStream(partFile, isResumed).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            written += read
                            onProgress(
                                DownloadProgress(
                                    bytesDownloaded = written,
                                    totalBytes = totalExpectedBytes,
                                    resumedFromBytes = resumeOffset
                                )
                            )
                        }
                        output.flush()
                    }
                }

                if (totalExpectedBytes != null && written < totalExpectedBytes) {
                    return@withContext DownloadResult.Failure(
                        kind = DownloadFailureKind.NETWORK_INTERRUPTED,
                        message = "Descarga incompleta ($written / $totalExpectedBytes bytes). Reanudable."
                    )
                }

                val actualSha256 = computeSha256(partFile)
                if (!expectedSha256.isNullOrBlank() && !actualSha256.equals(expectedSha256, ignoreCase = true)) {
                    partFile.delete()
                    return@withContext DownloadResult.Failure(
                        kind = DownloadFailureKind.HASH_MISMATCH,
                        message = "SHA-256 no coincide. Esperado=$expectedSha256, obtenido=$actualSha256.",
                        expectedSha256 = expectedSha256.lowercase(),
                        actualSha256 = actualSha256
                    )
                }

                if (destinationFile.exists()) destinationFile.delete()
                if (!partFile.renameTo(destinationFile)) {
                    partFile.copyTo(destinationFile, overwrite = true)
                    partFile.delete()
                }

                DownloadResult.Success(
                    file = destinationFile,
                    sha256Hex = actualSha256,
                    bytesTotal = destinationFile.length(),
                    wasResumed = isResumed
                )
            }
        } catch (e: IOException) {
            // Conservamos .part para que el siguiente intento reanude desde donde quedó
            DownloadResult.Failure(
                kind = DownloadFailureKind.NETWORK_INTERRUPTED,
                message = "Conexión interrumpida (${e.message}). Progreso conservado para reanudar."
            )
        } catch (t: Throwable) {
            DownloadResult.Failure(
                kind = DownloadFailureKind.IO_ERROR,
                message = "Error de E/S durante descarga: ${t.message}"
            )
        }
    }

    companion object {
        fun computeSha256(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    md.update(buf, 0, read)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
