package com.emusetup.app.core.storage

import java.io.File

/**
 * Especificación normalizada de la raíz Emulation/ (RF-07).
 * Todas las rutas son relativas al volumen elegido (interno o microSD).
 */
object EmulationPaths {

    const val ROOT_DIR_NAME = "Emulation"

    val romSystems: List<String> = listOf(
        "3ds",
        "nds",
        "psx",
        "ps2",
        "switch",
        "wiiu",
        "nes",
        "snes",
        "gb",
        "gbc",
        "gba",
        "arcade"
    )

    val biosSystems: List<String> = listOf(
        "psx",
        "ps2",
        "nds",
        "gba",
        "3ds"
    )

    val emulatorConfigDirs: List<String> = listOf(
        "azahar",
        "banana",
        "eden",
        "melonds",
        "nethersx2",
        "peanuts",
        "retroarch",
        "cemu",
        "watermelonds"
    )

    /**
     * Lista completa y determinista de subcarpetas dentro de `Emulation/`.
     */
    fun requiredRelativeDirectories(): List<String> = buildList {
        add("roms")
        romSystems.forEach { add("roms/$it") }
        add("bios")
        biosSystems.forEach { add("bios/$it") }
        add("saves")
        add("states")
        add("switch")
        add("switch/updates")
        add("switch/dlc")
        add("switch/keys")
        add("switch/firmware")
        add("wiiu")
        add("wiiu/updates")
        add("wiiu/dlc")
        add("drivers")
        add("configs")
        emulatorConfigDirs.forEach { add("configs/$it") }
        add("configs/peanuts/packs")
        add("backups")
        add("logs")
    }

    /**
     * Normaliza rutas eliminando barras duplicadas, separadores Windows y barras finales redundantes.
     */
    fun normalizePath(rawPath: String): String {
        val unified = rawPath.trim().replace('\\', '/')
        val collapsed = unified.replace(Regex("/+"), "/")
        return if (collapsed.length > 1) collapsed.trimEnd('/') else collapsed
    }

    fun emulationRootDir(volumeRoot: File): File = File(volumeRoot, ROOT_DIR_NAME)

    fun romsDir(emulationRoot: File): File = File(emulationRoot, "roms")
    fun biosDir(emulationRoot: File): File = File(emulationRoot, "bios")
    fun savesDir(emulationRoot: File): File = File(emulationRoot, "saves")
    fun statesDir(emulationRoot: File): File = File(emulationRoot, "states")
    fun driversDir(emulationRoot: File): File = File(emulationRoot, "drivers")
    fun configsDir(emulationRoot: File): File = File(emulationRoot, "configs")
    fun emulatorConfigDir(emulationRoot: File, emulatorId: String): File = File(configsDir(emulationRoot), emulatorId)
    fun backupsDir(emulationRoot: File): File = File(emulationRoot, "backups")
    fun logsDir(emulationRoot: File): File = File(emulationRoot, "logs")
}
