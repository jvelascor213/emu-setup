package com.emusetup.app.core.bios

/**
 * Estrategia de verificación de solo lectura para un archivo BIOS, firmware o keys (RF-11).
 */
enum class BiosVerificationMode {
    /** Archivo exacto esperado por nombre + tamaño + hash (MD5/SHA-1/SHA-256) de fuentes públicas citadas. */
    EXACT_FILE_HASH,

    /** Cualquier archivo dentro de la carpeta que coincida con un hash conocido (ej. PS2 BIOS con cualquier nombre). */
    ANY_FILE_IN_DIR_HASH,

    /** Validación sintáctica estricta de archivo de claves en memoria (NUNCA copia, loguea ni muestra el contenido). */
    KEY_FILE_SYNTAX_NO_LEAK,

    /** Verificación de presencia y estructura mínima de carpeta de firmware (ej. .nca / .zip para Switch). */
    FIRMWARE_DIRECTORY_PRESENCE,

    /** Verificación de presencia y estructura binaria de seeddb.bin (cabecera 16B + entradas de 32B). */
    SEEDDB_STRUCTURE,

    /** Archivo que vive dentro del almacenamiento privado de un emulador (Android/data o /data/data): no verificable. */
    PRIVATE_EMULATOR_STORAGE
}

/**
 * Hash conocido procedente de una fuente pública citada (p. ej. libretro-database/dat/System.dat o docs.libretro.com).
 * REGLA OBLIGATORIA: ningún hash aquí es inventado.
 */
data class KnownBiosHash(
    val label: String,
    val expectedSizeBytes: Long,
    val md5: String,
    val sha1: String? = null,
    val sha256: String? = null,
    val isAlternative: Boolean = false,
    val sourceCitation: String
)

enum class KeySyntaxKind {
    SWITCH_PROD_KEYS,
    SWITCH_TITLE_KEYS,
    WIIU_CEMU_KEYS_TXT,
    THREEDS_AES_KEYS_TXT
}

data class BiosCatalogEntry(
    val id: String,
    val systemId: String,
    val systemDisplayName: String,
    val displayName: String,
    val required: Boolean,
    val relativeDirInEmulation: String,
    val expectedFileName: String?,
    val alternativeFileNames: List<String> = emptyList(),
    val additionalSharedRelativeDirs: List<String> = emptyList(),
    val primarySharedFallbackDir: String? = null,
    val mode: BiosVerificationMode,
    val knownHashes: List<KnownBiosHash> = emptyList(),
    val keySyntaxKind: KeySyntaxKind? = null,
    val sourceCitation: String,
    val placementHint: String,
    val privateStorageNote: String? = null
)

/**
 * Catálogo de verificación de BIOS, firmware y keys de solo lectura (RF-11).
 *
 * Fuentes públicas citadas:
 * - Libretro Database (`System.dat`): https://github.com/libretro/libretro-database/blob/master/dat/System.dat
 * - Libretro Docs (Beetle PSX / SwanStation): https://docs.libretro.com/library/beetle_psx/
 * - Libretro Docs (mGBA): https://docs.libretro.com/library/mgba/
 * - Azahar System Files: https://azahar-emu.org/
 *
 * NO incluye, descarga ni enlaza ningún archivo BIOS, firmware ni clave.
 */
object BiosCatalog {

    private const val SRC_LIBRETRO_DAT =
        "libretro/libretro-database (dat/System.dat): https://github.com/libretro/libretro-database/blob/master/dat/System.dat"
    private const val SRC_LIBRETRO_PSX =
        "Libretro Docs Beetle PSX (https://docs.libretro.com/library/beetle_psx/) + $SRC_LIBRETRO_DAT"
    private const val SRC_LIBRETRO_GBA =
        "Libretro Docs mGBA (https://docs.libretro.com/library/mgba/) + $SRC_LIBRETRO_DAT"
    private const val SRC_AZAHAR_DOCS =
        "Documentación oficial Azahar (https://azahar-emu.org/) — solo validación sintáctica/estructural sin hashes propietarios"

    val entries: List<BiosCatalogEntry> = listOf(
        // ============================================================
        // 1. PlayStation (PSX) — Emulation/bios/psx/
        // ============================================================
        BiosCatalogEntry(
            id = "psx_scph5500",
            systemId = "psx",
            systemDisplayName = "PlayStation (PSX)",
            displayName = "scph5500.bin (PSX Japón)",
            required = true,
            relativeDirInEmulation = "bios/psx",
            expectedFileName = "scph5500.bin",
            additionalSharedRelativeDirs = listOf("bios"),
            mode = BiosVerificationMode.EXACT_FILE_HASH,
            knownHashes = listOf(
                KnownBiosHash(
                    label = "SCPH-5500 (v3.0 JPN)",
                    expectedSizeBytes = 524_288L,
                    md5 = "8dd7d5296a650fac7319bce665a6a53c",
                    isAlternative = false,
                    sourceCitation = SRC_LIBRETRO_PSX
                )
            ),
            sourceCitation = SRC_LIBRETRO_PSX,
            placementHint = "Coloca tu volcado legal scph5500.bin en Emulation/bios/psx/ (y en Emulation/bios/ si RetroArch apunta ahí)."
        ),
        BiosCatalogEntry(
            id = "psx_scph5501",
            systemId = "psx",
            systemDisplayName = "PlayStation (PSX)",
            displayName = "scph5501.bin (PSX América)",
            required = true,
            relativeDirInEmulation = "bios/psx",
            expectedFileName = "scph5501.bin",
            alternativeFileNames = listOf("scph1001.bin", "scph7001.bin"),
            additionalSharedRelativeDirs = listOf("bios"),
            mode = BiosVerificationMode.EXACT_FILE_HASH,
            knownHashes = listOf(
                KnownBiosHash(
                    label = "SCPH-5501 (v3.0 USA)",
                    expectedSizeBytes = 524_288L,
                    md5 = "490f666e1afb15b7362b406ed1cea246",
                    sha1 = "0555c6fae8906f3f09baf5988f00e55f88e9f30b",
                    sha256 = "11052b6499e466bbf0a709b1f9cb6834a9418e66680387912451e971cf8a1fef",
                    isAlternative = false,
                    sourceCitation = SRC_LIBRETRO_PSX
                ),
                KnownBiosHash(
                    label = "SCPH-1001 (v2.0 USA — alternativa compatible)",
                    expectedSizeBytes = 524_288L,
                    md5 = "924e392ed05558ffdb115408c263dccf",
                    isAlternative = true,
                    sourceCitation = SRC_LIBRETRO_PSX
                ),
                KnownBiosHash(
                    label = "SCPH-7001 (v4.1 USA — alternativa compatible)",
                    expectedSizeBytes = 524_288L,
                    md5 = "1e68c231d0896b7eadcad1d7d8e76129",
                    isAlternative = true,
                    sourceCitation = SRC_LIBRETRO_PSX
                )
            ),
            sourceCitation = SRC_LIBRETRO_PSX,
            placementHint = "Coloca scph5501.bin (o alternativa válida scph1001.bin / scph7001.bin) en Emulation/bios/psx/."
        ),
        BiosCatalogEntry(
            id = "psx_scph5502",
            systemId = "psx",
            systemDisplayName = "PlayStation (PSX)",
            displayName = "scph5502.bin (PSX Europa)",
            required = true,
            relativeDirInEmulation = "bios/psx",
            expectedFileName = "scph5502.bin",
            additionalSharedRelativeDirs = listOf("bios"),
            mode = BiosVerificationMode.EXACT_FILE_HASH,
            knownHashes = listOf(
                KnownBiosHash(
                    label = "SCPH-5502 (v3.0 EUR)",
                    expectedSizeBytes = 524_288L,
                    md5 = "32736f17079d0b2b7024407c39bd3050",
                    sha1 = "f6bc2d1f5eb6593de7d089c425ac681d6fffd3f0",
                    sha256 = "1faaa18fa820a0225e488d9f086296b8e6c46df739666093987ff7d8fd352c09",
                    isAlternative = false,
                    sourceCitation = SRC_LIBRETRO_PSX
                )
            ),
            sourceCitation = SRC_LIBRETRO_PSX,
            placementHint = "Coloca scph5502.bin en Emulation/bios/psx/."
        ),

        // ============================================================
        // 2. PlayStation 2 (PS2) — Emulation/bios/ps2/
        // ============================================================
        BiosCatalogEntry(
            id = "ps2_bios_shared",
            systemId = "ps2",
            systemDisplayName = "PlayStation 2 (PS2)",
            displayName = "BIOS PS2 (4 MB, p. ej. SCPH-39001 / SCPH-39004)",
            required = true,
            relativeDirInEmulation = "bios/ps2",
            expectedFileName = null, // NetherSX2 y PCSX2 detectan cualquier nombre válido en bios/ps2/
            mode = BiosVerificationMode.ANY_FILE_IN_DIR_HASH,
            knownHashes = listOf(
                KnownBiosHash(
                    label = "PS2 USA v1.60 (SCPH-39001 / ps2-0160a-20020207.bin)",
                    expectedSizeBytes = 4_194_304L,
                    md5 = "d5ce2c7d119f563ce04bc04dbc3a323e",
                    sha1 = "f9a5d629a036b99128f7cb530c6e3ca016e9c8b7",
                    isAlternative = false,
                    sourceCitation = SRC_LIBRETRO_DAT
                ),
                KnownBiosHash(
                    label = "PS2 EUR v1.60 (SCPH-39004 / ps2-0160e-20020319.bin)",
                    expectedSizeBytes = 4_194_304L,
                    md5 = "0d2228e6fd4fb639c9c39d077a9ec10c",
                    sha1 = "bff2902bd0ce9729a060581132541e9fd1a9fab6",
                    isAlternative = true,
                    sourceCitation = SRC_LIBRETRO_DAT
                ),
                KnownBiosHash(
                    label = "PS2 JPN v1.60 (ps2-0160j-20010427.bin)",
                    expectedSizeBytes = 4_194_304L,
                    md5 = "ab55cceea548303c22c72570cfd4dd71",
                    sha1 = "e525a0c900e37acf0ae5a655d82a0abcb07c6f1f",
                    isAlternative = true,
                    sourceCitation = SRC_LIBRETRO_DAT
                ),
                KnownBiosHash(
                    label = "PS2 USA v2.00 (ps2-0200a-20040614.bin)",
                    expectedSizeBytes = 4_194_304L,
                    md5 = "d333558cc14561c1fdc334c75d5f37b7",
                    sha1 = "7a62e5f48603582707e9898eb055ea3eaee50d4c",
                    isAlternative = true,
                    sourceCitation = SRC_LIBRETRO_DAT
                ),
                KnownBiosHash(
                    label = "PS2 USA v2.20 (ps2-0220a-20050620.bin)",
                    expectedSizeBytes = 4_194_304L,
                    md5 = "929a14baca1776b00869f983aa6e14d2",
                    sha1 = "48d0445dffd1e879c7ae752c5166ec3101921555",
                    isAlternative = true,
                    sourceCitation = SRC_LIBRETRO_DAT
                )
            ),
            sourceCitation = SRC_LIBRETRO_DAT,
            placementHint = "Coloca tu BIOS PS2 (.bin de 4 MB) en Emulation/bios/ps2/ y selecciona esa carpeta desde NetherSX2."
        ),
        BiosCatalogEntry(
            id = "ps2_nethersx2_private",
            systemId = "ps2",
            systemDisplayName = "PlayStation 2 (PS2)",
            displayName = "BIOS ya importado dentro de NetherSX2",
            required = false,
            relativeDirInEmulation = "bios/ps2",
            expectedFileName = null,
            mode = BiosVerificationMode.PRIVATE_EMULATOR_STORAGE,
            sourceCitation = "Restricción de Android 13+ (Android/data y /data/data)",
            placementHint = "Si importaste un BIOS directamente dentro de NetherSX2, compruébalo en Ajustes > BIOS dentro del emulador.",
            privateStorageNote = "No verificable desde fuera de la app: Android 13+ impide inspeccionar la carpeta privada de NetherSX2."
        ),

        // ============================================================
        // 3. Nintendo DS — Emulation/bios/nds/
        // ============================================================
        BiosCatalogEntry(
            id = "nds_bios7",
            systemId = "nds",
            systemDisplayName = "Nintendo DS",
            displayName = "bios7.bin (ARM7 BIOS)",
            required = true,
            relativeDirInEmulation = "bios/nds",
            expectedFileName = "bios7.bin",
            mode = BiosVerificationMode.EXACT_FILE_HASH,
            knownHashes = listOf(
                KnownBiosHash(
                    label = "Nintendo DS ARM7 BIOS (16 KB)",
                    expectedSizeBytes = 16_384L,
                    md5 = "df692a80a5b1bc90728bc3dfc76cd948",
                    sha1 = "24f67bdea115a2c847c8813a262502ee1607b7df",
                    isAlternative = false,
                    sourceCitation = SRC_LIBRETRO_DAT
                )
            ),
            sourceCitation = SRC_LIBRETRO_DAT,
            placementHint = "Coloca bios7.bin en Emulation/bios/nds/ y apunta melonDS a esa carpeta."
        ),
        BiosCatalogEntry(
            id = "nds_bios9",
            systemId = "nds",
            systemDisplayName = "Nintendo DS",
            displayName = "bios9.bin (ARM9 BIOS)",
            required = true,
            relativeDirInEmulation = "bios/nds",
            expectedFileName = "bios9.bin",
            mode = BiosVerificationMode.EXACT_FILE_HASH,
            knownHashes = listOf(
                KnownBiosHash(
                    label = "Nintendo DS ARM9 BIOS (4 KB)",
                    expectedSizeBytes = 4_096L,
                    md5 = "a392174eb3e572fed6447e956bde4b25",
                    sha1 = "bfaac75f101c135e32e2aaf541de6b1be4c8c62d",
                    isAlternative = false,
                    sourceCitation = SRC_LIBRETRO_DAT
                )
            ),
            sourceCitation = SRC_LIBRETRO_DAT,
            placementHint = "Coloca bios9.bin en Emulation/bios/nds/."
        ),
        BiosCatalogEntry(
            id = "nds_firmware",
            systemId = "nds",
            systemDisplayName = "Nintendo DS",
            displayName = "firmware.bin (NDS Firmware)",
            required = true,
            relativeDirInEmulation = "bios/nds",
            expectedFileName = "firmware.bin",
            mode = BiosVerificationMode.EXACT_FILE_HASH,
            knownHashes = listOf(
                KnownBiosHash(
                    label = "Nintendo DS Firmware estándar (256 KB)",
                    expectedSizeBytes = 262_144L,
                    md5 = "e45033d9b0fa6b0de071292bba7c9d13",
                    sha1 = "cfe072921ee3fb93f688743f8beef89043c3e9ad",
                    isAlternative = false,
                    sourceCitation = SRC_LIBRETRO_DAT
                ),
                KnownBiosHash(
                    label = "Nintendo DS Firmware (variante volcada por usuario)",
                    expectedSizeBytes = 262_144L,
                    md5 = "94bc5094607c5e6598d50472c52f27f2",
                    isAlternative = true,
                    sourceCitation = SRC_LIBRETRO_DAT
                )
            ),
            sourceCitation = SRC_LIBRETRO_DAT,
            placementHint = "Coloca firmware.bin (256 KB) en Emulation/bios/nds/."
        ),

        // ============================================================
        // 4. Game Boy Advance (GBA) — Emulation/bios/gba/
        // ============================================================
        BiosCatalogEntry(
            id = "gba_bios",
            systemId = "gba",
            systemDisplayName = "Game Boy Advance (GBA)",
            displayName = "gba_bios.bin (GBA BIOS)",
            required = false, // mGBA incluye HLE integrado, pero BIOS real mejora compatibilidad/boot
            relativeDirInEmulation = "bios/gba",
            expectedFileName = "gba_bios.bin",
            additionalSharedRelativeDirs = listOf("bios"),
            mode = BiosVerificationMode.EXACT_FILE_HASH,
            knownHashes = listOf(
                KnownBiosHash(
                    label = "Game Boy Advance BIOS oficial (16 KB)",
                    expectedSizeBytes = 16_384L,
                    md5 = "a860e8c0b6d573d191e4ec7db1b1e4f6",
                    sha1 = "300c20df6731a33952ded8c436f7f186d25d3492",
                    isAlternative = false,
                    sourceCitation = SRC_LIBRETRO_GBA
                )
            ),
            sourceCitation = SRC_LIBRETRO_GBA,
            placementHint = "Coloca gba_bios.bin en Emulation/bios/gba/ (opcional para mGBA)."
        ),

        // ============================================================
        // 5. Nintendo Switch — Emulation/switch/{keys,firmware}/
        // ============================================================
        BiosCatalogEntry(
            id = "switch_prod_keys",
            systemId = "switch",
            systemDisplayName = "Nintendo Switch",
            displayName = "prod.keys (en almacenamiento compartido)",
            required = true,
            relativeDirInEmulation = "switch/keys",
            expectedFileName = "prod.keys",
            mode = BiosVerificationMode.KEY_FILE_SYNTAX_NO_LEAK,
            keySyntaxKind = KeySyntaxKind.SWITCH_PROD_KEYS,
            sourceCitation = "Validación estructural local (sin hashes propietarios ni lectura pública de claves)",
            placementHint = "Coloca prod.keys en Emulation/switch/keys/ e impórtalo desde Eden / Peanuts / Banana."
        ),
        BiosCatalogEntry(
            id = "switch_title_keys",
            systemId = "switch",
            systemDisplayName = "Nintendo Switch",
            displayName = "title.keys (opcional, en almacenamiento compartido)",
            required = false,
            relativeDirInEmulation = "switch/keys",
            expectedFileName = "title.keys",
            mode = BiosVerificationMode.KEY_FILE_SYNTAX_NO_LEAK,
            keySyntaxKind = KeySyntaxKind.SWITCH_TITLE_KEYS,
            sourceCitation = "Validación estructural local (32 hex = 32 hex, sin loguear contenido)",
            placementHint = "Opcional: coloca title.keys en Emulation/switch/keys/."
        ),
        BiosCatalogEntry(
            id = "switch_firmware",
            systemId = "switch",
            systemDisplayName = "Nintendo Switch",
            displayName = "Firmware Switch (.nca o .zip en carpeta compartida)",
            required = true,
            relativeDirInEmulation = "switch/firmware",
            expectedFileName = null,
            mode = BiosVerificationMode.FIRMWARE_DIRECTORY_PRESENCE,
            sourceCitation = "Verificación estructural local de archivos .nca / .zip de firmware",
            placementHint = "Coloca tu paquete de firmware (.zip o archivos .nca) en Emulation/switch/firmware/ e impórtalo desde el emulador."
        ),
        BiosCatalogEntry(
            id = "switch_private_installed",
            systemId = "switch",
            systemDisplayName = "Nintendo Switch",
            displayName = "Keys / Firmware ya instalados dentro de Eden, Peanuts o Banana",
            required = false,
            relativeDirInEmulation = "switch/keys",
            expectedFileName = null,
            mode = BiosVerificationMode.PRIVATE_EMULATOR_STORAGE,
            sourceCitation = "Restricción de Android 13+ (Android/data inaccesible)",
            placementHint = "Comprueba el estado real de keys/firmware instalados abriendo Eden, Peanuts o Banana.",
            privateStorageNote = "No verificable desde fuera de la app: las keys y firmware ya importados dentro de la carpeta privada del emulador no son accesibles en Android 13+."
        ),

        // ============================================================
        // 6. Wii U (Cemu) — Emulation/configs/cemu/keys.txt
        // ============================================================
        BiosCatalogEntry(
            id = "wiiu_keys_txt",
            systemId = "wiiu",
            systemDisplayName = "Wii U (Cemu)",
            displayName = "keys.txt de Cemu (para WUD/WUX encriptados)",
            required = false, // No requerido para ROMs en formato WUA
            relativeDirInEmulation = "configs/cemu",
            expectedFileName = "keys.txt",
            additionalSharedRelativeDirs = listOf("wiiu", "bios"),
            mode = BiosVerificationMode.KEY_FILE_SYNTAX_NO_LEAK,
            keySyntaxKind = KeySyntaxKind.WIIU_CEMU_KEYS_TXT,
            sourceCitation = "Validación sintáctica local de keys.txt para Cemu (sin loguear contenido)",
            placementHint = "Coloca keys.txt en Emulation/configs/cemu/ (solo necesario para juegos WUD/WUX; innecesario para WUA)."
        ),
        BiosCatalogEntry(
            id = "wiiu_cemu_private",
            systemId = "wiiu",
            systemDisplayName = "Wii U (Cemu)",
            displayName = "keys.txt ya guardado en almacenamiento privado de Cemu",
            required = false,
            relativeDirInEmulation = "configs/cemu",
            expectedFileName = null,
            mode = BiosVerificationMode.PRIVATE_EMULATOR_STORAGE,
            sourceCitation = "Restricción de Android 13+ (Android/data/info.cemu.cemu)",
            placementHint = "Si ya importaste keys.txt dentro de Cemu, compruébalo en la propia app.",
            privateStorageNote = "No verificable desde fuera de la app: Android 13+ impide leer la carpeta privada de Cemu."
        ),

        // ============================================================
        // 7. Nintendo 3DS (Azahar) — Emulation/bios/3ds/ y Azahar/sysdata/
        // ============================================================
        BiosCatalogEntry(
            id = "3ds_aes_keys",
            systemId = "3ds",
            systemDisplayName = "Nintendo 3DS (Azahar)",
            displayName = "aes_keys.txt (opcional, solo para ROMs encriptadas)",
            required = false,
            relativeDirInEmulation = "bios/3ds",
            expectedFileName = "aes_keys.txt",
            primarySharedFallbackDir = "Azahar/sysdata",
            mode = BiosVerificationMode.KEY_FILE_SYNTAX_NO_LEAK,
            keySyntaxKind = KeySyntaxKind.THREEDS_AES_KEYS_TXT,
            sourceCitation = SRC_AZAHAR_DOCS,
            placementHint = "Opcional: coloca aes_keys.txt en Emulation/bios/3ds/ o en Azahar/sysdata/ (no necesario para ROMs desencriptadas)."
        ),
        BiosCatalogEntry(
            id = "3ds_seeddb",
            systemId = "3ds",
            systemDisplayName = "Nintendo 3DS (Azahar)",
            displayName = "seeddb.bin (opcional, para títulos con seed eShop)",
            required = false,
            relativeDirInEmulation = "bios/3ds",
            expectedFileName = "seeddb.bin",
            primarySharedFallbackDir = "Azahar/sysdata",
            mode = BiosVerificationMode.SEEDDB_STRUCTURE,
            sourceCitation = SRC_AZAHAR_DOCS,
            placementHint = "Opcional: coloca seeddb.bin en Emulation/bios/3ds/ o en Azahar/sysdata/."
        )
    )
}
