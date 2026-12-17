package com.emusetup.app.core

import com.emusetup.app.core.manifest.DetachedManifestSignature
import com.emusetup.app.core.manifest.EmuManifest
import com.emusetup.app.core.manifest.ManifestSignatureVerifier
import com.emusetup.app.core.manifest.SignatureVerificationResult
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ManifestSignatureAndEmbeddedIntegrityTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun ed25519SignAndVerify_acceptsValidAndRejectsTamperedPayload() {
        val (pubB64, privB64) = ManifestSignatureVerifier.generateKeyPairForTooling()
        val payload = """{"manifest_version":"1.0.0"}""".toByteArray(Charsets.UTF_8)
        val sig = ManifestSignatureVerifier.signForTooling(payload, privB64, "test-key")

        assertEquals(
            SignatureVerificationResult.Valid,
            ManifestSignatureVerifier.verify(payload, sig, pubB64)
        )

        val tampered = """{"manifest_version":"1.0.1"}""".toByteArray(Charsets.UTF_8)
        val tamperedVerdict = ManifestSignatureVerifier.verify(tampered, sig, pubB64)
        assertTrue(tamperedVerdict is SignatureVerificationResult.Invalid)
    }

    @Test
    fun ed25519Verify_rejectsWrongAlgorithmOrWrongPublicKey() {
        val (pubB64, privB64) = ManifestSignatureVerifier.generateKeyPairForTooling()
        val (otherPubB64, _) = ManifestSignatureVerifier.generateKeyPairForTooling()
        val payload = "hello".toByteArray()
        val sig = ManifestSignatureVerifier.signForTooling(payload, privB64, "k1")

        assertTrue(
            ManifestSignatureVerifier.verify(payload, sig.copy(algorithm = "RSA"), pubB64)
                is SignatureVerificationResult.Invalid
        )
        assertTrue(
            ManifestSignatureVerifier.verify(payload, sig, otherPubB64)
                is SignatureVerificationResult.Invalid
        )
    }

    @Test
    fun bundledEmbeddedManifest_hasValidEd25519SignatureAndConsistentBananaRepo() {
        val manifestFile = File("src/main/assets/manifest/manifest.json")
        val sigFile = File("src/main/assets/manifest/manifest.json.sig")
        assertTrue("Falta manifest.json embebido en ${manifestFile.absolutePath}", manifestFile.exists())
        assertTrue("Falta manifest.json.sig embebido en ${sigFile.absolutePath}", sigFile.exists())

        val payloadBytes = manifestFile.readBytes()
        val sig = json.decodeFromString<DetachedManifestSignature>(sigFile.readText())
        val verdict = ManifestSignatureVerifier.verify(payloadBytes, sig)
        assertEquals(SignatureVerificationResult.Valid, verdict)

        val manifest = json.decodeFromString<EmuManifest>(payloadBytes.decodeToString())
        assertEquals(9, manifest.emulators.size)
        val banana = manifest.emulators.first { it.id == "banana" }
        assertEquals("Wick3dPhant0m/BananaNative", banana.variants.dual?.source?.repo)
    }
}
