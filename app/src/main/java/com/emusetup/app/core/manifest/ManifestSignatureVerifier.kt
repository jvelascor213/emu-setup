package com.emusetup.app.core.manifest

import com.google.crypto.tink.subtle.Ed25519Sign
import com.google.crypto.tink.subtle.Ed25519Verify
import java.util.Base64

sealed interface SignatureVerificationResult {
    data object Valid : SignatureVerificationResult
    data class Invalid(val reason: String) : SignatureVerificationResult
}

/**
 * Verificador Ed25519 (RFC 8032) sobre los bytes UTF-8 exactos del manifiesto JSON (RF-13).
 * Usa Tink Ed25519Verify (puro Java, sin dependencias nativas ni diferencias entre OEMs).
 */
object ManifestSignatureVerifier {

    const val SUPPORTED_ALGORITHM = "Ed25519"

    /**
     * Clave pública Ed25519 (32 bytes en Base64) embebida en la app para el canal de desarrollo de Fase 1.
     * En Fase 6 (publicación) se rotará por la clave de producción del repositorio de releases.
     */
    const val EMBEDDED_DEV_PUBLIC_KEY_ID = "emusetup-dev-2026-01"
    const val EMBEDDED_DEV_PUBLIC_KEY_BASE64 = "QLbCu879L5GyBSGF2W//Xk9PcE1dat/5cmY5Sda8C8Y="

    fun verify(
        payloadBytes: ByteArray,
        signature: DetachedManifestSignature,
        publicKeyBase64: String = EMBEDDED_DEV_PUBLIC_KEY_BASE64
    ): SignatureVerificationResult {
        if (signature.algorithm != SUPPORTED_ALGORITHM) {
            return SignatureVerificationResult.Invalid("Algoritmo no soportado: ${signature.algorithm}")
        }
        val pubKeyBytes = runCatching { Base64.getDecoder().decode(publicKeyBase64) }.getOrNull()
            ?: return SignatureVerificationResult.Invalid("Clave pública Base64 inválida.")
        if (pubKeyBytes.size != 32) {
            return SignatureVerificationResult.Invalid("Longitud de clave pública Ed25519 inválida (${pubKeyBytes.size} bytes).")
        }
        val sigBytes = runCatching { Base64.getDecoder().decode(signature.signatureBase64) }.getOrNull()
            ?: return SignatureVerificationResult.Invalid("Firma Base64 inválida.")
        if (sigBytes.size != 64) {
            return SignatureVerificationResult.Invalid("Longitud de firma Ed25519 inválida (${sigBytes.size} bytes).")
        }

        return try {
            Ed25519Verify(pubKeyBytes).verify(sigBytes, payloadBytes)
            SignatureVerificationResult.Valid
        } catch (t: Throwable) {
            SignatureVerificationResult.Invalid("Firma Ed25519 no válida: ${t.message}")
        }
    }

    /**
     * Utilidad determinista para firmar en pruebas unitarias y tooling de build (nunca con clave privada en la app).
     */
    fun signForTooling(
        payloadBytes: ByteArray,
        privateKeySeedBase64: String,
        keyId: String
    ): DetachedManifestSignature {
        val seed = Base64.getDecoder().decode(privateKeySeedBase64)
        require(seed.size == 32) { "La semilla privada Ed25519 debe medir 32 bytes." }
        val sig = Ed25519Sign(seed).sign(payloadBytes)
        return DetachedManifestSignature(
            algorithm = SUPPORTED_ALGORITHM,
            keyId = keyId,
            signatureBase64 = Base64.getEncoder().encodeToString(sig)
        )
    }

    fun generateKeyPairForTooling(): Pair<String, String> {
        val kp = Ed25519Sign.KeyPair.newKeyPair()
        val pubB64 = Base64.getEncoder().encodeToString(kp.publicKey)
        val privB64 = Base64.getEncoder().encodeToString(kp.privateKey)
        return pubB64 to privB64
    }
}
