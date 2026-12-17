package com.emusetup.app.core

import com.emusetup.app.core.bios.BiosCatalog
import com.emusetup.app.core.bios.BiosCatalogEntry
import com.emusetup.app.core.bios.BiosCheckStatus
import com.emusetup.app.core.bios.BiosVerificationEngine
import com.emusetup.app.core.bios.BiosVerificationMode
import com.emusetup.app.core.bios.FileDigests
import com.emusetup.app.core.bios.KnownBiosHash
import com.emusetup.app.core.storage.EmulationTreeBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Pruebas unitarias de FASE 5 (RF-11):
 * - Cobertura de los 7 sistemas mínimos (PSX, PS2, NDS, Switch, Wii U, GBA, 3DS) con citas de fuentes públicas.
 * - Estados: falta, hash incorrecto (nombre correcto + contenido erróneo), correcto y versión alternativa válida.
 * - Validación sintáctica de keys (prod.keys, title.keys, keys.txt, aes_keys.txt) con formato válido y roto,
 *   garantizando CERO fuga de contenido de claves en resultados o logs.
 * - Etiqueta explícita "No verificable desde fuera de la app" para carpetas privadas.
 * - Estricto modo solo lectura e idempotencia al ejecutarse dos veces.
 */
class BiosVerifierTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun catalog_coversAllSevenMinimumSystemsAndCitesPublicSources() {
        val systems = BiosCatalog.entries.map { it.systemId }.toSet()
        assertTrue(systems.containsAll(setOf("psx", "ps2", "nds", "switch", "wiiu", "gba", "3ds")))

        // Archivos clave requeridos explícitamente por RF-11
        val ids = BiosCatalog.entries.map { it.id }.toSet()
        assertTrue("nds_bios7" in ids)
        assertTrue("nds_bios9" in ids)
        assertTrue("nds_firmware" in ids)
        assertTrue("switch_prod_keys" in ids)
        assertTrue("switch_title_keys" in ids)
        assertTrue("switch_firmware" in ids)
        assertTrue("wiiu_keys_txt" in ids)
        assertTrue("gba_bios" in ids)
        assertTrue("3ds_aes_keys" in ids)

        // Todas las entradas tienen fuente citada no vacía
        assertTrue(BiosCatalog.entries.all { it.sourceCitation.isNotBlank() })
        // Todos los hashes conocidos tienen MD5 hex de 32 caracteres y fuente pública citada
        val allHashes = BiosCatalog.entries.flatMap { it.knownHashes }
        assertTrue(allHashes.isNotEmpty())
        allHashes.forEach { h ->
            assertTrue("MD5 inválido en ${h.label}", h.md5.matches(Regex("^[0-9a-f]{32}$")))
            assertTrue(h.sourceCitation.isNotBlank())
        }
    }

    @Test
    fun matchKnownHash_recognizesPrimaryAndAlternativeOfficialChecksums() {
        // PSX US primary (scph5501) vs alternative (scph1001)
        val psxEntry = BiosCatalog.entries.first { it.id == "psx_scph5501" }
        val primaryMatch = BiosVerificationEngine.matchKnownHash(
            FileDigests(
                sizeBytes = 524_288L,
                md5 = "490f666e1afb15b7362b406ed1cea246",
                sha1 = "0555c6fae8906f3f09baf5988f00e55f88e9f30b",
                sha256 = "11052b6499e466bbf0a709b1f9cb6834a9418e66680387912451e971cf8a1fef"
            ),
            psxEntry.knownHashes
        )
        assertNotNull(primaryMatch)
        assertFalse(primaryMatch!!.isAlternative)

        val altMatch = BiosVerificationEngine.matchKnownHash(
            FileDigests(
                sizeBytes = 524_288L,
                md5 = "924e392ed05558ffdb115408c263dccf",
                sha1 = "0000",
                sha256 = "0000"
            ),
            psxEntry.knownHashes
        )
        assertNotNull(altMatch)
        assertTrue(altMatch!!.isAlternative)

        // Tamaño incorrecto debe fallar incluso si se fuerza hash
        val wrongSize = BiosVerificationEngine.matchKnownHash(
            FileDigests(
                sizeBytes = 1024L,
                md5 = "490f666e1afb15b7362b406ed1cea246",
                sha1 = "0555c6fae8906f3f09baf5988f00e55f88e9f30b",
                sha256 = "11052b6499e466bbf0a709b1f9cb6834a9418e66680387912451e971cf8a1fef"
            ),
            psxEntry.knownHashes
        )
        assertNull(wrongSize)
    }

    @Test
    fun verifyOnDisk_correctFilenameWrongHashReportsMismatch_andSyntheticPrimaryAndAltPass() {
        val sdRoot = tempFolder.newFolder("sd_bios")
        EmulationTreeBuilder.ensureStructure(sdRoot)
        val emuRoot = File(sdRoot, "Emulation")

        // Caso obligatorio: BIOS con nombre correcto (scph5501.bin) y hash incorrecto
        File(emuRoot, "bios/psx/scph5501.bin").writeBytes(ByteArray(524_288) { 0x42 })
        val realReport = BiosVerificationEngine.verifyAll(emuRoot, sdRoot)
        val scph5501 = realReport.results.first { it.entryId == "psx_scph5501" }
        assertEquals(BiosCheckStatus.HASH_MISMATCH, scph5501.status)
        assertEquals("Hash incorrecto", scph5501.statusLabel)

        val scph5500 = realReport.results.first { it.entryId == "psx_scph5500" }
        assertEquals(BiosCheckStatus.MISSING, scph5500.status)
        assertEquals("Falta", scph5500.statusLabel)

        // Verificación real en disco de primario vs alternativa con catálogo de prueba sintético
        val primaryFile = File(emuRoot, "bios/nds/test_bios_primary.bin").apply { writeBytes("SYNTH_PRIMARY_PAYLOAD".toByteArray()) }
        val altFile = File(emuRoot, "bios/ps2/any_ps2_dump.bin").apply { writeBytes("SYNTH_ALT_PS2_PAYLOAD".toByteArray()) }
        val primaryDigests = BiosVerificationEngine.computeDigests(primaryFile)
        val altDigests = BiosVerificationEngine.computeDigests(altFile)

        val syntheticCatalog = listOf(
            BiosCatalogEntry(
                id = "synth_primary",
                systemId = "nds",
                systemDisplayName = "NDS",
                displayName = "test_bios_primary.bin",
                required = true,
                relativeDirInEmulation = "bios/nds",
                expectedFileName = "test_bios_primary.bin",
                mode = BiosVerificationMode.EXACT_FILE_HASH,
                knownHashes = listOf(
                    KnownBiosHash("Primary", primaryDigests.sizeBytes, primaryDigests.md5, primaryDigests.sha1, primaryDigests.sha256, false, "test")
                ),
                sourceCitation = "test",
                placementHint = "test"
            ),
            BiosCatalogEntry(
                id = "synth_alt_dir",
                systemId = "ps2",
                systemDisplayName = "PS2",
                displayName = "PS2 Alt",
                required = true,
                relativeDirInEmulation = "bios/ps2",
                expectedFileName = null,
                mode = BiosVerificationMode.ANY_FILE_IN_DIR_HASH,
                knownHashes = listOf(
                    KnownBiosHash("Alt PS2", altDigests.sizeBytes, altDigests.md5, altDigests.sha1, altDigests.sha256, true, "test")
                ),
                sourceCitation = "test",
                placementHint = "test"
            )
        )

        val synthReport = BiosVerificationEngine.verifyAll(emuRoot, sdRoot, catalog = syntheticCatalog)
        assertEquals(BiosCheckStatus.VALID_PRIMARY, synthReport.results[0].status)
        assertEquals("Correcto", synthReport.results[0].statusLabel)
        assertEquals(BiosCheckStatus.VALID_ALTERNATIVE, synthReport.results[1].status)
        assertEquals("Versión alternativa válida", synthReport.results[1].statusLabel)
    }

    @Test
    fun verifyKeysSyntax_malformedAndValidKeys_neverLeakKeyContentIntoResultOrLogs() {
        val sdRoot = tempFolder.newFolder("sd_keys")
        EmulationTreeBuilder.ensureStructure(sdRoot)
        val emuRoot = File(sdRoot, "Emulation")

        val secretHex1 = "deadbeefcafebabe0123456789abcdef"
        val secretHex2 = "feedface1234567890abcdef11223344"
        val brokenSecretToken = "TOP_SECRET_BROKEN_KEY_LINE_DO_NOT_LOG"

        // 1) Caso obligatorio: prod.keys con formato roto -> error sin filtrar contenido
        val prodKeys = File(emuRoot, "switch/keys/prod.keys")
        prodKeys.writeText(
            """
            # Comentario permitido
            master_key_00 = $secretHex1
            $brokenSecretToken
            """.trimIndent()
        )

        // 2) title.keys, Wii U keys.txt y 3DS aes_keys.txt válidos sintácticamente
        File(emuRoot, "switch/keys/title.keys").writeText("$secretHex1 = $secretHex2\n")
        File(emuRoot, "configs/cemu/keys.txt").writeText("# Wii U test\n$secretHex2 # common key placeholder\n")
        File(emuRoot, "bios/3ds/aes_keys.txt").writeText("slot0x25KeyX=$secretHex1\n")

        val report = BiosVerificationEngine.verifyAll(emuRoot, sdRoot)

        val prodRes = report.results.first { it.entryId == "switch_prod_keys" }
        assertEquals(BiosCheckStatus.HASH_MISMATCH, prodRes.status)
        assertEquals("Formato incorrecto", prodRes.statusLabel)

        assertEquals(BiosCheckStatus.VALID_PRIMARY, report.results.first { it.entryId == "switch_title_keys" }.status)
        assertEquals(BiosCheckStatus.VALID_PRIMARY, report.results.first { it.entryId == "wiiu_keys_txt" }.status)
        assertEquals(BiosCheckStatus.VALID_PRIMARY, report.results.first { it.entryId == "3ds_aes_keys" }.status)

        // Verificación estricta de CERO FUGA en cualquier campo de salida o resumen de auditoría
        val allTextOutput = buildString {
            appendLine(report.toSafeAuditSummary())
            report.results.forEach { r ->
                appendLine(r.statusLabel)
                appendLine(r.detail)
                appendLine(r.expectedPlacementPath)
                appendLine(r.foundFilePath.orEmpty())
            }
        }
        assertFalse("Fuga de secretHex1 detectada", allTextOutput.contains(secretHex1, ignoreCase = true))
        assertFalse("Fuga de secretHex2 detectada", allTextOutput.contains(secretHex2, ignoreCase = true))
        assertFalse("Fuga de línea rota detectada", allTextOutput.contains(brokenSecretToken))

        // Corregir prod.keys -> pasa a VALID_PRIMARY y sigue sin filtrar nada
        prodKeys.writeText("master_key_00 = $secretHex1\nheader_key = $secretHex1$secretHex2\n")
        val reportFixed = BiosVerificationEngine.verifyAll(emuRoot, sdRoot)
        val prodFixed = reportFixed.results.first { it.entryId == "switch_prod_keys" }
        assertEquals(BiosCheckStatus.VALID_PRIMARY, prodFixed.status)
        assertFalse(prodFixed.detail.contains(secretHex1, ignoreCase = true))
    }

    @Test
    fun privateEmulatorPaths_reportUnverifiable_andVerifierIsReadOnlyAndIdempotent() {
        val sdRoot = tempFolder.newFolder("sd_ro")
        EmulationTreeBuilder.ensureStructure(sdRoot)
        val emuRoot = File(sdRoot, "Emulation")

        // Switch firmware .zip (alternativa válida) y 3DS seeddb.bin (16 + 32*2 = 80 bytes)
        File(emuRoot, "switch/firmware/Firmware_18.1.0.zip").writeBytes(ByteArray(2048) { 1 })
        File(emuRoot, "bios/3ds/seeddb.bin").writeBytes(ByteArray(16 + 64) { 2 })

        val filesBefore = emuRoot.walkTopDown().map { "${it.relativeTo(emuRoot).path}:${it.length()}:${it.lastModified()}" }.sorted().toList()

        val run1 = BiosVerificationEngine.verifyAll(emuRoot, sdRoot)
        val run2 = BiosVerificationEngine.verifyAll(emuRoot, sdRoot)

        val filesAfter = emuRoot.walkTopDown().map { "${it.relativeTo(emuRoot).path}:${it.length()}:${it.lastModified()}" }.sorted().toList()

        // Estricto solo lectura e idempotencia
        assertEquals(filesBefore, filesAfter)
        assertEquals(run1, run2)

        // Firmware zip y seeddb válidos
        assertEquals(BiosCheckStatus.VALID_ALTERNATIVE, run1.results.first { it.entryId == "switch_firmware" }.status)
        assertEquals(BiosCheckStatus.VALID_PRIMARY, run1.results.first { it.entryId == "3ds_seeddb" }.status)

        // Todas las rutas privadas declaran explícitamente "No verificable desde fuera de la app"
        val privateEntries = run1.results.filter { it.status == BiosCheckStatus.UNVERIFIABLE_PRIVATE }
        assertTrue(privateEntries.size >= 3)
        privateEntries.forEach { entry ->
            assertEquals("No verificable desde fuera de la app", entry.statusLabel)
            assertTrue(entry.detail.contains("No verificable desde fuera de la app", ignoreCase = true))
        }
    }
}
