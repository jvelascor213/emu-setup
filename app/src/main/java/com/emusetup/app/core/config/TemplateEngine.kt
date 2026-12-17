package com.emusetup.app.core.config

import com.emusetup.app.core.storage.EmulationPaths

/**
 * Variables soportadas en plantillas de configuración (RF-08).
 */
data class TemplateContext(
    val emuRoot: String,
    val romsRoot: String = "$emuRoot/roms",
    val biosDir: String = "$emuRoot/bios",
    val savesDir: String = "$emuRoot/saves",
    val statesDir: String = "$emuRoot/states",
    val driversDir: String = "$emuRoot/drivers",
    val sdUuid: String = "",
    val deviceName: String = "Handheld",
    val controllerName: String = "Generic Gamepad",
    val controllerDescriptor: String = "",
    val controllerGuid: String = "",
    val isDualScreen: Boolean = false,
    val extraVariables: Map<String, String> = emptyMap()
) {
    fun toVariableMap(): Map<String, String> = buildMap {
        put("EMU_ROOT", EmulationPaths.normalizePath(emuRoot))
        put("ROMS_ROOT", EmulationPaths.normalizePath(romsRoot))
        put("BIOS_DIR", EmulationPaths.normalizePath(biosDir))
        put("SAVES_DIR", EmulationPaths.normalizePath(savesDir))
        put("STATES_DIR", EmulationPaths.normalizePath(statesDir))
        put("DRIVERS_DIR", EmulationPaths.normalizePath(driversDir))
        put("SD_UUID", sdUuid)
        put("DEVICE_NAME", deviceName)
        put("CONTROLLER_NAME", controllerName)
        put("CONTROLLER_DESCRIPTOR", controllerDescriptor)
        put("CONTROLLER_GUID", controllerGuid)
        put("IS_DUAL_SCREEN", isDualScreen.toString())
        putAll(extraVariables)
    }
}

sealed interface TemplateRenderResult {
    data class Success(val renderedText: String) : TemplateRenderResult
    data class UnresolvedVariables(val missingKeys: List<String>) : TemplateRenderResult
}

object TemplateEngine {

    private val placeholderRegex = Regex("""\{\{([A-Z0-9_]+)\}\}""")

    fun render(template: String, context: TemplateContext): TemplateRenderResult {
        val vars = context.toVariableMap()
        val missing = linkedSetOf<String>()
        val normalized = template.replace("\r\n", "\n")

        val output = placeholderRegex.replace(normalized) { match ->
            val key = match.groupValues[1]
            val value = vars[key]
            if (value == null) {
                missing += key
                match.value
            } else {
                value
            }
        }

        return if (missing.isNotEmpty()) {
            TemplateRenderResult.UnresolvedVariables(missing.toList())
        } else {
            TemplateRenderResult.Success(output)
        }
    }

    fun findUnresolvedPlaceholders(text: String): List<String> =
        placeholderRegex.findAll(text).map { it.groupValues[1] }.distinct().toList()
}
