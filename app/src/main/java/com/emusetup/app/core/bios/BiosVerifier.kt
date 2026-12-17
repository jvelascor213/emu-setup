package com.emusetup.app.core.bios

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resultado por archivo del verificador de BIOS/firmware/keys (RF-11).
 */
enum class BiosCheckStatus {
    VALID_PRIMARY,
    VALID_ALTERNATIVE,
    MISSING,
    HASH_MISMATCH,
    UNVERIFIABLE_PRIVATE
}

data class BiosCheckResult(
    val entryId: String,
    val systemId: String,
    val systemDisplayName: String,
    val displayName: String,
    val required: Boolean,
    val status: BiosCheckStatus,
    val statusLabel: String,
    val detail: String,
    val expectedPlacementPath: String,
    val foundFilePath: String? = null,
    val detectedSizeBytes: Long? = null,
    val matchedVariantLabel: String? = null,
    val sourceCitation: String
)

data class BiosVerificationReport(
    val emulationRootPath: String,
    val results: List<BiosCheckResult>
) {
    val validCount: Int get() = results.count {
        it.status == BiosCheckStatus.VALID_PRIMARY || it.status == BiosCheckStatus.VALID_ALTERNATIVE
    }
    val missingRequiredCount: Int get() = results.count {
        it.required && it.status == BiosCheckStatus.MISSING
    }
    val mismatchCount: Int get() = results.count { it.status == BiosCheckStatus.HASH_MISMATCH }
    val unverifiableCount: Int get() = results.count { it.status == BiosCheckStatus.UNVERIFIABLE_PRIVATE }

    /**
     * Resumen estrictamente libre de claves o contenido de archivos para registrar en OperationLogger (RF-11 / RF-15).
     */
    fun toSafeAuditSummary(): String =
        "BIOS/Keys verificados (solo lectura): correctos=$validCount, faltantes_obligatorios=$missingRequiredCount, " +
            "hash_o_formato_incorrecto=$mismatchCount, no_verificables_privado=$unverifiableCount, total=${results.size}."
}

data class FileDigests(
    val sizeBytes: Long,
    val md5: String,
    val sha1: String,
    val sha256: String
)

/**
 * Motor puro (JVM testeable) de verificación de solo lectura para BIOS, firmware y keys (RF-11).
 *
 * Garantías de privacidad y seguridad:
 * - Solo lectura estricta: jamás crea, modifica, copia ni sube ningún archivo.
 * - Para archivos de claves (`prod.keys`, `title.keys`, `keys.txt`, `aes_keys.txt`):
 *   valida únicamente sintaxis en memoria y NUNCA incluye valores, líneas ni fragmentos de claves
 *   en resultados, excepciones ni logs.
 */
object BiosVerificationEngine {

    private val switchProdKeyLineRegex = Regex("""^[a-zA-Z0-9_.-]+\s*=\s*[0-9a-fA-F]{16,}$""")
    private val switchTitleKeyLineRegex = Regex("""^[0-9a-fA-F]{32}\s*=\s*[0-9a-fA-F]{32}$""")
    private val wiiuKeyLineRegex = Regex("""^[0-9a-fA-F]{32}(\s*(#|//|;).*)?$""")
    private val threeDsAesLineRegex = Regex("""^[a-zA-Z0-9_]+\s*=\s*[0-9a-fA-F]{32}$""")

    fun verifyAll(
        emulationRoot: File,
        primarySharedStorageRoot: File? = null,
        catalog: List<BiosCatalogEntry> = BiosCatalog.entries
    ): BiosVerificationReport {
        val results = catalog.map { entry ->
            verifyEntry(entry, emulationRoot, primarySharedStorageRoot)
        }
        return BiosVerificationReport(
            emulationRootPath = emulationRoot.absolutePath,
            results = results
        )
    }

    fun verifyEntry(
        entry: BiosCatalogEntry,
        emulationRoot: File,
        primarySharedStorageRoot: File? = null
    ): BiosCheckResult {
        val targetDir = File(emulationRoot, entry.relativeDirInEmulation)
        val placementPath = if (entry.expectedFileName != null) {
            File(targetDir, entry.expectedFileName).absolutePath
        } else {
            targetDir.absolutePath
        }

        return when (entry.mode) {
            BiosVerificationMode.PRIVATE_EMULATOR_STORAGE -> BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.UNVERIFIABLE_PRIVATE,
                statusLabel = "No verificable desde fuera de la app",
                detail = entry.privateStorageNote
                    ?: "No verificable desde fuera de la app (carpeta privada del emulador).",
                expectedPlacementPath = placementPath,
                sourceCitation = entry.sourceCitation
            )

            BiosVerificationMode.EXACT_FILE_HASH -> verifyExactFileHash(
                entry, emulationRoot, primarySharedStorageRoot, placementPath
            )

            BiosVerificationMode.ANY_FILE_IN_DIR_HASH -> verifyAnyFileInDirHash(
                entry, targetDir, placementPath
            )

            BiosVerificationMode.KEY_FILE_SYNTAX_NO_LEAK -> verifyKeyFileSyntax(
                entry, emulationRoot, primarySharedStorageRoot, placementPath
            )

            BiosVerificationMode.FIRMWARE_DIRECTORY_PRESENCE -> verifySwitchFirmwareDir(
                entry, targetDir, placementPath
            )

            BiosVerificationMode.SEEDDB_STRUCTURE -> verifySeedDb(
                entry, emulationRoot, primarySharedStorageRoot, placementPath
            )
        }
    }

    private fun verifyExactFileHash(
        entry: BiosCatalogEntry,
        emulationRoot: File,
        primarySharedStorageRoot: File?,
        placementPath: String
    ): BiosCheckResult {
        val candidateFile = locateNamedFile(entry, emulationRoot, primarySharedStorageRoot)
            ?: return BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.MISSING,
                statusLabel = "Falta",
                detail = entry.placementHint,
                expectedPlacementPath = placementPath,
                sourceCitation = entry.sourceCitation
            )

        val digests = computeDigests(candidateFile)
        val matched = matchKnownHash(digests, entry.knownHashes)

        return if (matched != null) {
            val status = if (matched.isAlternative) {
                BiosCheckStatus.VALID_ALTERNATIVE
            } else {
                BiosCheckStatus.VALID_PRIMARY
            }
            val label = if (matched.isAlternative) "Versión alternativa válida" else "Correcto"
            BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = status,
                statusLabel = label,
                detail = "Coincide con ${matched.label} (${digests.sizeBytes} bytes, MD5 ${digests.md5}).",
                expectedPlacementPath = placementPath,
                foundFilePath = candidateFile.absolutePath,
                detectedSizeBytes = digests.sizeBytes,
                matchedVariantLabel = matched.label,
                sourceCitation = matched.sourceCitation
            )
        } else {
            val expectedSizes = entry.knownHashes.map { it.expectedSizeBytes }.distinct().joinToString("/")
            BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.HASH_MISMATCH,
                statusLabel = "Hash incorrecto",
                detail = "Archivo encontrado (${digests.sizeBytes} bytes; esperado $expectedSizes bytes), " +
                    "pero su MD5 (${digests.md5}) no coincide con ningún volcado verificado de la base de datos.",
                expectedPlacementPath = placementPath,
                foundFilePath = candidateFile.absolutePath,
                detectedSizeBytes = digests.sizeBytes,
                sourceCitation = entry.sourceCitation
            )
        }
    }

    private fun verifyAnyFileInDirHash(
        entry: BiosCatalogEntry,
        targetDir: File,
        placementPath: String
    ): BiosCheckResult {
        val files = targetDir.listFiles()
            ?.filter { it.isFile && !it.name.startsWith(".") }
            ?.sortedBy { it.name.lowercase() }
            .orEmpty()

        if (files.isEmpty()) {
            return BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.MISSING,
                statusLabel = "Falta",
                detail = entry.placementHint,
                expectedPlacementPath = placementPath,
                sourceCitation = entry.sourceCitation
            )
        }

        // Busca primero una coincidencia primaria; si no, una alternativa válida.
        var bestAlt: Pair<File, Pair<FileDigests, KnownBiosHash>>? = null
        var firstUnmatched: Pair<File, FileDigests>? = null

        for (file in files) {
            val digests = computeDigests(file)
            val matched = matchKnownHash(digests, entry.knownHashes)
            if (matched != null) {
                if (!matched.isAlternative) {
                    return BiosCheckResult(
                        entryId = entry.id,
                        systemId = entry.systemId,
                        systemDisplayName = entry.systemDisplayName,
                        displayName = entry.displayName,
                        required = entry.required,
                        status = BiosCheckStatus.VALID_PRIMARY,
                        statusLabel = "Correcto",
                        detail = "${file.name} coincide con ${matched.label} (${digests.sizeBytes} bytes, MD5 ${digests.md5}).",
                        expectedPlacementPath = placementPath,
                        foundFilePath = file.absolutePath,
                        detectedSizeBytes = digests.sizeBytes,
                        matchedVariantLabel = matched.label,
                        sourceCitation = matched.sourceCitation
                    )
                } else if (bestAlt == null) {
                    bestAlt = file to (digests to matched)
                }
            } else if (firstUnmatched == null) {
                firstUnmatched = file to digests
            }
        }

        if (bestAlt != null) {
            val (file, pair) = bestAlt
            val (digests, matched) = pair
            return BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.VALID_ALTERNATIVE,
                statusLabel = "Versión alternativa válida",
                detail = "${file.name} coincide con ${matched.label} (${digests.sizeBytes} bytes, MD5 ${digests.md5}).",
                expectedPlacementPath = placementPath,
                foundFilePath = file.absolutePath,
                detectedSizeBytes = digests.sizeBytes,
                matchedVariantLabel = matched.label,
                sourceCitation = matched.sourceCitation
            )
        }

        val (badFile, badDigests) = firstUnmatched!!
        return BiosCheckResult(
            entryId = entry.id,
            systemId = entry.systemId,
            systemDisplayName = entry.systemDisplayName,
            displayName = entry.displayName,
            required = entry.required,
            status = BiosCheckStatus.HASH_MISMATCH,
            statusLabel = "Hash incorrecto",
            detail = "Se encontraron ${files.size} archivo(s) en ${targetDir.name}/ (ej. ${badFile.name}, " +
                "${badDigests.sizeBytes} bytes, MD5 ${badDigests.md5}), pero ninguno coincide con un BIOS verificado.",
            expectedPlacementPath = placementPath,
            foundFilePath = badFile.absolutePath,
            detectedSizeBytes = badDigests.sizeBytes,
            sourceCitation = entry.sourceCitation
        )
    }

    /**
     * Valida sintaxis de archivos de claves en memoria SIN JAMÁS devolver ni registrar el contenido de las claves.
     */
    private fun verifyKeyFileSyntax(
        entry: BiosCatalogEntry,
        emulationRoot: File,
        primarySharedStorageRoot: File?,
        placementPath: String
    ): BiosCheckResult {
        val file = locateNamedFile(entry, emulationRoot, primarySharedStorageRoot)
            ?: return BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.MISSING,
                statusLabel = "Falta",
                detail = entry.placementHint,
                expectedPlacementPath = placementPath,
                sourceCitation = entry.sourceCitation
            )

        val size = file.length()
        if (size <= 0L || size > 4L * 1024L * 1024L) {
            return BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.HASH_MISMATCH,
                statusLabel = "Formato incorrecto",
                detail = "Tamaño anómalo ($size bytes) para archivo de claves; contenido no mostrado por privacidad.",
                expectedPlacementPath = placementPath,
                foundFilePath = file.absolutePath,
                detectedSizeBytes = size,
                sourceCitation = entry.sourceCitation
            )
        }

        val kind = entry.keySyntaxKind ?: KeySyntaxKind.SWITCH_PROD_KEYS
        val syntaxOutcome = validateKeyLinesSafely(file, kind)

        return if (syntaxOutcome.valid) {
            BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.VALID_PRIMARY,
                statusLabel = "Correcto",
                detail = "Formato sintáctico válido (${syntaxOutcome.validEntryCount} entradas detectadas; contenido nunca leído para logs ni UI).",
                expectedPlacementPath = placementPath,
                foundFilePath = file.absolutePath,
                detectedSizeBytes = size,
                sourceCitation = entry.sourceCitation
            )
        } else {
            BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.HASH_MISMATCH,
                statusLabel = "Formato incorrecto",
                detail = "Archivo con formato roto (${syntaxOutcome.malformedLineCount} línea(s) malformadas, " +
                    "${syntaxOutcome.validEntryCount} válidas). Por privacidad no se muestra ni registra el contenido.",
                expectedPlacementPath = placementPath,
                foundFilePath = file.absolutePath,
                detectedSizeBytes = size,
                sourceCitation = entry.sourceCitation
            )
        }
    }

    private data class KeySyntaxOutcome(
        val valid: Boolean,
        val validEntryCount: Int,
        val malformedLineCount: Int
    )

    private fun validateKeyLinesSafely(file: File, kind: KeySyntaxKind): KeySyntaxOutcome {
        val regex = when (kind) {
            KeySyntaxKind.SWITCH_PROD_KEYS -> switchProdKeyLineRegex
            KeySyntaxKind.SWITCH_TITLE_KEYS -> switchTitleKeyLineRegex
            KeySyntaxKind.WIIU_CEMU_KEYS_TXT -> wiiuKeyLineRegex
            KeySyntaxKind.THREEDS_AES_KEYS_TXT -> threeDsAesLineRegex
        }
        var validEntries = 0
        var malformedLines = 0

        val readable = runCatching {
            file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (rawLine in lines) {
                    // Descarta bytes nulos binarios inmediatamente sin retener la línea
                    if (rawLine.indexOf('\u0000') >= 0) {
                        malformedLines++
                        continue
                    }
                    val trimmed = rawLine.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";") || trimmed.startsWith("//")) {
                        continue
                    }
                    if (regex.matches(trimmed)) {
                        validEntries++
                    } else {
                        malformedLines++
                    }
                }
            }
        }.isSuccess

        if (!readable) {
            return KeySyntaxOutcome(valid = false, validEntryCount = 0, malformedLineCount = 1)
        }
        val ok = validEntries > 0 && malformedLines == 0
        return KeySyntaxOutcome(valid = ok, validEntryCount = validEntries, malformedLineCount = malformedLines)
    }

    private fun verifySwitchFirmwareDir(
        entry: BiosCatalogEntry,
        targetDir: File,
        placementPath: String
    ): BiosCheckResult {
        val children = targetDir.listFiles()?.filter { it.isFile && !it.name.startsWith(".") }.orEmpty()
        val ncaFiles = children.filter { it.name.endsWith(".nca", ignoreCase = true) }
        val zipFiles = children.filter { it.name.endsWith(".zip", ignoreCase = true) && it.length() > 1024L }

        return when {
            ncaFiles.isNotEmpty() -> BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.VALID_PRIMARY,
                statusLabel = "Correcto",
                detail = "Detectados ${ncaFiles.size} archivo(s) .nca de firmware en almacenamiento compartido.",
                expectedPlacementPath = placementPath,
                foundFilePath = targetDir.absolutePath,
                sourceCitation = entry.sourceCitation
            )

            zipFiles.isNotEmpty() -> BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.VALID_ALTERNATIVE,
                statusLabel = "Versión alternativa válida",
                detail = "Detectado paquete .zip de firmware (${zipFiles.first().name}) listo para importar en el emulador.",
                expectedPlacementPath = placementPath,
                foundFilePath = zipFiles.first().absolutePath,
                detectedSizeBytes = zipFiles.first().length(),
                sourceCitation = entry.sourceCitation
            )

            children.isNotEmpty() -> BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.HASH_MISMATCH,
                statusLabel = "Formato incorrecto",
                detail = "La carpeta contiene ${children.size} archivo(s), pero ninguno es .nca ni .zip de firmware.",
                expectedPlacementPath = placementPath,
                foundFilePath = targetDir.absolutePath,
                sourceCitation = entry.sourceCitation
            )

            else -> BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.MISSING,
                statusLabel = "Falta",
                detail = entry.placementHint,
                expectedPlacementPath = placementPath,
                sourceCitation = entry.sourceCitation
            )
        }
    }

    private fun verifySeedDb(
        entry: BiosCatalogEntry,
        emulationRoot: File,
        primarySharedStorageRoot: File?,
        placementPath: String
    ): BiosCheckResult {
        val file = locateNamedFile(entry, emulationRoot, primarySharedStorageRoot)
            ?: return BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.MISSING,
                statusLabel = "Falta",
                detail = entry.placementHint,
                expectedPlacementPath = placementPath,
                sourceCitation = entry.sourceCitation
            )

        val size = file.length()
        val validStructure = size >= 48L && ((size - 16L) % 32L == 0L)
        return if (validStructure) {
            val seedCount = (size - 16L) / 32L
            BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.VALID_PRIMARY,
                statusLabel = "Correcto",
                detail = "Estructura válida de seeddb.bin ($size bytes, ~$seedCount seeds).",
                expectedPlacementPath = placementPath,
                foundFilePath = file.absolutePath,
                detectedSizeBytes = size,
                sourceCitation = entry.sourceCitation
            )
        } else {
            BiosCheckResult(
                entryId = entry.id,
                systemId = entry.systemId,
                systemDisplayName = entry.systemDisplayName,
                displayName = entry.displayName,
                required = entry.required,
                status = BiosCheckStatus.HASH_MISMATCH,
                statusLabel = "Formato incorrecto",
                detail = "Tamaño inválido para seeddb.bin ($size bytes; se esperaba cabecera de 16 B + múltiplos de 32 B).",
                expectedPlacementPath = placementPath,
                foundFilePath = file.absolutePath,
                detectedSizeBytes = size,
                sourceCitation = entry.sourceCitation
            )
        }
    }

    private fun locateNamedFile(
        entry: BiosCatalogEntry,
        emulationRoot: File,
        primarySharedStorageRoot: File?
    ): File? {
        val candidateNames = buildList {
            entry.expectedFileName?.let { add(it) }
            addAll(entry.alternativeFileNames)
        }
        if (candidateNames.isEmpty()) return null

        val dirs = buildList {
            add(File(emulationRoot, entry.relativeDirInEmulation))
            entry.additionalSharedRelativeDirs.forEach { add(File(emulationRoot, it)) }
            if (entry.primarySharedFallbackDir != null && primarySharedStorageRoot != null) {
                add(File(primarySharedStorageRoot, entry.primarySharedFallbackDir))
            }
        }
        for (fileName in candidateNames) {
            for (dir in dirs) {
                val exact = File(dir, fileName)
                if (exact.isFile) return exact
                // Búsqueda case-insensitive en la carpeta si existe
                val ciMatch = dir.listFiles()?.firstOrNull { it.isFile && it.name.equals(fileName, ignoreCase = true) }
                if (ciMatch != null) return ciMatch
            }
        }
        return null
    }

    fun matchKnownHash(digests: FileDigests, knownHashes: List<KnownBiosHash>): KnownBiosHash? {
        return knownHashes.firstOrNull { known ->
            if (known.expectedSizeBytes > 0L && digests.sizeBytes != known.expectedSizeBytes) {
                return@firstOrNull false
            }
            val md5Match = digests.md5.equals(known.md5, ignoreCase = true)
            val sha1Match = known.sha1 == null || digests.sha1.equals(known.sha1, ignoreCase = true)
            val sha256Match = known.sha256 == null || digests.sha256.equals(known.sha256, ignoreCase = true)
            md5Match && sha1Match && sha256Match
        }
    }

    fun computeDigests(file: File): FileDigests {
        val md5 = MessageDigest.getInstance("MD5")
        val sha1 = MessageDigest.getInstance("SHA-1")
        val sha256 = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var totalBytes = 0L

        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                totalBytes += read
                md5.update(buffer, 0, read)
                sha1.update(buffer, 0, read)
                sha256.update(buffer, 0, read)
            }
        }

        return FileDigests(
            sizeBytes = totalBytes,
            md5 = md5.digest().toHexLower(),
            sha1 = sha1.digest().toHexLower(),
            sha256 = sha256.digest().toHexLower()
        )
    }

    private fun ByteArray.toHexLower(): String = joinToString("") { "%02x".format(it) }
}

@Singleton
class AndroidBiosVerifier @Inject constructor() {
    suspend fun verify(
        emulationRoot: File,
        primarySharedStorageRoot: File?
    ): BiosVerificationReport = withContext(Dispatchers.IO) {
        BiosVerificationEngine.verifyAll(
            emulationRoot = emulationRoot,
            primarySharedStorageRoot = primarySharedStorageRoot
        )
    }
}
