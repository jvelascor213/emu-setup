package com.emusetup.app.phase0.matrix

import android.content.Context
import com.emusetup.app.phase0.model.CapabilityMatrixEntry
import com.emusetup.app.phase0.model.ConfigLocation
import com.emusetup.app.phase0.model.ConfigTier
import com.emusetup.app.phase0.model.TriState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object CapabilityTierRules {

    /**
     * Deriva el config_tier sugerido únicamente a partir de hechos observados en la Matriz de Capacidades.
     * Nunca asume AUTO sin evidencia de almacenamiento compartido o directorio configurable.
     */
    fun deriveSuggestedTier(entry: CapabilityMatrixEntry): ConfigTier {
        if (!entry.tested) return ConfigTier.PENDING_VALIDATION

        val writesDirectlyInShared = entry.configLocation == ConfigLocation.SHARED_STORAGE
        val hasAssistedPath =
            entry.configLocation == ConfigLocation.BOTH_SHARED_AND_PRIVATE ||
                entry.supportsCustomDataDirInSharedStorage == TriState.YES ||
                entry.supportsConfigImportFromSharedStorage == TriState.YES ||
                entry.supportsGpuDriverInstallFromSharedStorage == TriState.YES

        return when {
            writesDirectlyInShared && entry.supportsCustomDataDirInSharedStorage != TriState.NO -> ConfigTier.AUTO
            writesDirectlyInShared -> ConfigTier.AUTO
            hasAssistedPath -> ConfigTier.ASISTIDO
            entry.configLocation == ConfigLocation.ANDROID_DATA ||
                entry.configLocation == ConfigLocation.DATA_DATA -> ConfigTier.MANUAL
            else -> ConfigTier.PENDING_VALIDATION
        }
    }
}

object CapabilityMatrixDefaults {

    fun createInitialEntries(): List<CapabilityMatrixEntry> = listOf(
        CapabilityMatrixEntry(
            emulatorId = "azahar",
            emulatorName = "Azahar (3DS)",
            packageName = "io.github.lime3ds.android",
            hypothesisTier = ConfigTier.AUTO,
            testChecklistSteps = listOf(
                "1. Abre Azahar y comprueba si en el primer arranque o en Ajustes -> Directorio de usuario permite elegir /sdcard/Azahar (o Emulation/configs/azahar).",
                "2. Verifica si lee config/config.ini directamente desde la carpeta compartida elegida.",
                "3. Comprueba si en Ajustes -> Driver GPU lee el zip desde gpu_drivers/ o permite instalarlo desde Emulation/drivers/.",
                "4. Confirma si respeta la carpeta de ROMs en Emulation/roms/3ds (interno o microSD) y el layout de pantalla secundaria."
            )
        ),
        CapabilityMatrixEntry(
            emulatorId = "retroarch",
            emulatorName = "RetroArch 64-bit",
            packageName = "com.retroarch.aarch64",
            hypothesisTier = ConfigTier.ASISTIDO,
            testChecklistSteps = listOf(
                "1. Verifica si RetroArch lee archivos .opt de cores desde /sdcard/RetroArch/config/<Core>/<Core>.opt sin acceso a Android/data.",
                "2. Comprueba si retroarch.cfg activo vive en Android/data/com.retroarch.aarch64/files/.",
                "3. Prueba Menú principal -> Archivo de configuración -> Cargar configuración apuntando a Emulation/configs/retroarch/retroarch.cfg.",
                "4. Comprueba si Ajustes -> Directorios permite apuntar system/BIOS, saves y states a Emulation/ (interno o microSD)."
            )
        ),
        CapabilityMatrixEntry(
            emulatorId = "eden",
            emulatorName = "Eden (Switch)",
            packageName = "dev.eden.eden_emulator",
            hypothesisTier = ConfigTier.ASISTIDO,
            testChecklistSteps = listOf(
                "1. Verifica dónde guarda config.ini y gpu_drivers (hipótesis: Android/data/dev.eden.eden_emulator/files/).",
                "2. Revisa Ajustes -> Administrar datos de Eden: ¿permite Importar/Exportar datos de usuario (zip) o cambiar la carpeta de datos?",
                "3. Revisa Ajustes -> Administrador de drivers GPU: ¿permite instalar los .zip Turnip desde Emulation/drivers/?",
                "4. Confirma si las carpetas de juegos, prod.keys y firmware se seleccionan desde almacenamiento compartido/microSD y dónde se copian internamente."
            )
        ),
        CapabilityMatrixEntry(
            emulatorId = "cemu",
            emulatorName = "Cemu Dual Screen (Wii U)",
            packageName = "info.cemu.cemu",
            hypothesisTier = ConfigTier.ASISTIDO,
            testChecklistSteps = listOf(
                "1. Verifica dónde guarda settings.xml y controllerProfiles/controller0.xml (hipótesis: Android/data/info.cemu.cemu/files/).",
                "2. Comprueba si Cemu tiene opción de cambiar carpeta de datos, importar/exportar ajustes o cargar perfiles de mando desde almacenamiento compartido.",
                "3. Comprueba si el instalador de Custom Drivers permite elegir Turnip .zip desde Emulation/drivers/.",
                "4. Verifica si respeta carpetas de juegos Wii U en almacenamiento compartido/microSD y dónde guarda Graphic Packs y ajustes de pantalla dual."
            )
        ),
        CapabilityMatrixEntry(
            emulatorId = "peanuts",
            emulatorName = "Peanuts Native",
            packageName = "dev.nxnative.android.peanuts",
            hypothesisTier = ConfigTier.ASISTIDO,
            testChecklistSteps = listOf(
                "1. Verifica dónde guarda su config y los packs dual screen (hipótesis: Android/data/dev.nxnative.android.peanuts/files/packs/peanuts/).",
                "2. Comprueba si permite importar packs (.dsmod.zip), drivers Turnip o elegir carpeta de datos desde almacenamiento compartido.",
                "3. Confirma si los ajustes de pantalla secundaria y rutas de juegos/keys se gestionan solo dentro de la app."
            )
        ),
        CapabilityMatrixEntry(
            emulatorId = "banana",
            emulatorName = "Banana Native",
            packageName = "dev.bananative.android",
            hypothesisTier = ConfigTier.MANUAL,
            testChecklistSteps = listOf(
                "1. Comprueba dónde guarda su configuración (almacenamiento compartido vs Android/data vs /data/data).",
                "2. Verifica si permite importar configuración o instalar drivers Turnip desde Emulation/drivers/.",
                "3. Verifica si permite elegir carpeta de juegos y dónde almacena keys/firmware (¿carpeta privada no verificable?)."
            )
        ),
        CapabilityMatrixEntry(
            emulatorId = "melonds",
            emulatorName = "melonDS Nightly (Dual Screen)",
            packageName = "me.magnum.melonds.nightly",
            hypothesisTier = ConfigTier.MANUAL,
            testChecklistSteps = listOf(
                "1. Confirma que sus preferencias viven en /data/data/me.magnum.melonds.nightly (inaccesibles sin root).",
                "2. Verifica si ofrece exportar/importar ajustes o layouts desde almacenamiento compartido.",
                "3. Confirma que permite seleccionar carpetas de ROMs (Emulation/roms/nds) y BIOS DS (Emulation/bios/nds: bios7.bin, bios9.bin, firmware.bin).",
                "4. Verifica cómo se configura el layout de segunda pantalla física."
            )
        ),
        CapabilityMatrixEntry(
            emulatorId = "nethersx2",
            emulatorName = "NetherSX2 (PS2)",
            packageName = "xyz.aethersx2.android",
            hypothesisTier = ConfigTier.MANUAL,
            testChecklistSteps = listOf(
                "1. Confirma si PCSX2.ini vive en /data/data o Android/data (inaccesible desde Emu Setup).",
                "2. Prueba Ajustes -> Transferir datos -> Importar/Exportar: ¿acepta carpeta/archivo desde almacenamiento compartido?",
                "3. Confirma que permite seleccionar la carpeta de BIOS PS2 (Emulation/bios/ps2) y la carpeta de ISOs (Emulation/roms/ps2) en interno o microSD."
            )
        ),
        CapabilityMatrixEntry(
            emulatorId = "watermelonds",
            emulatorName = "WatermelonDS (Opcional)",
            packageName = "me.magnum.melonds",
            hypothesisTier = ConfigTier.MANUAL,
            testChecklistSteps = listOf(
                "1. Si la tienes instalada, confirma dónde guarda preferencias y si difiere de melonDS Nightly.",
                "2. Comprueba si permite importar/exportar layouts o ajustes desde almacenamiento compartido.",
                "3. Verifica rutas de ROMs y BIOS DS en almacenamiento compartido/microSD."
            )
        )
    )
}

class CapabilityMatrixStore(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val file: File
        get() = File(context.filesDir, "phase0_capability_matrix.json")

    fun load(): List<CapabilityMatrixEntry> {
        val defaults = CapabilityMatrixDefaults.createInitialEntries()
        if (!file.exists()) return defaults
        return runCatching {
            val saved = json.decodeFromString<List<CapabilityMatrixEntry>>(file.readText())
            val byId = saved.associateBy { it.emulatorId }
            defaults.map { def ->
                byId[def.emulatorId]?.copy(testChecklistSteps = def.testChecklistSteps) ?: def
            }
        }.getOrElse { defaults }
    }

    fun save(entries: List<CapabilityMatrixEntry>) {
        runCatching {
            file.writeText(json.encodeToString(entries))
        }
    }
}
