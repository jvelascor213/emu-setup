package com.emusetup.app.core

import com.emusetup.app.core.manifest.EmuManifest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Valida la integridad estructural del catálogo JSON embebido sin requerir firma Ed25519 externa.
 */
class EmbeddedCatalogIntegrityTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun bundledEmbeddedCatalog_loadsDirectlyWithoutSignatureAndHasConsistentRepos() {
        val catalogFile = File("src/main/assets/manifest/manifest.json")
        assertTrue("Falta catálogo embebido en ${catalogFile.absolutePath}", catalogFile.exists())

        val catalog = json.decodeFromString<EmuManifest>(catalogFile.readText(Charsets.UTF_8))
        assertEquals(9, catalog.emulators.size)
        assertTrue(catalog.deviceProfiles.any { it.id == "ayn_thor" })

        val banana = catalog.emulators.first { it.id == "banana" }
        assertEquals("Wick3dPhant0m/BananaNative", banana.variants.dual?.source?.repo)
    }
}
