package com.emusetup.app.core.config

sealed interface SchemaValidationResult {
    data object Valid : SchemaValidationResult
    data class Invalid(val errors: List<String>) : SchemaValidationResult
}

/**
 * Valida una configuración renderizada contra el esquema declarado por la versión del emulador (RF-08).
 * Comprueba: cero placeholders sin resolver, cero secretos/seriales filtrados y claves mínimas por esquema.
 */
object ConfigSchemaValidator {

    private val forbiddenNonEmptySecrets = listOf(
        "eden_token",
        "citra_token",
        "network_token",
        "cheevos_token",
        "cheevos_password",
        "serial_battery",
        "serial_unit"
    )

    fun validate(schemaVersion: String, renderedText: String): SchemaValidationResult {
        val errors = mutableListOf<String>()

        val unresolved = TemplateEngine.findUnresolvedPlaceholders(renderedText)
        if (unresolved.isNotEmpty()) {
            errors += "Variables de plantilla sin resolver: ${unresolved.joinToString()}"
        }

        // Comprobar fugas de tokens o seriales no vacíos (solo espacios horizontales tras '=')
        for (secretKey in forbiddenNonEmptySecrets) {
            val regex = Regex("""(?im)^[ \t]*${Regex.escape(secretKey)}[ \t]*=[ \t]*"?([^"\r\n]+)"?[ \t]*$""")
            val match = regex.find(renderedText)
            if (match != null && match.groupValues[1].isNotBlank()) {
                errors += "Campo sensible '$secretKey' debe estar vacío/sanitizado antes de escribir la configuración."
            }
        }

        when (schemaVersion) {
            "azahar-ini-v1" -> validateAzaharIni(renderedText, errors)
            "eden-qt-ini-v1" -> validateEdenQtIni(renderedText, errors)
            "cemu-xml-v1" -> validateCemuSettingsXml(renderedText, errors)
            "cemu-controller-xml-v1" -> validateCemuControllerXml(renderedText, errors)
            "retroarch-cfg-v1" -> validateRetroArchCfg(renderedText, errors)
            "retroarch-opt-v1" -> validateRetroArchOpt(renderedText, errors)
            "json-v1" -> validateJson(renderedText, errors)
            else -> errors += "Esquema de configuración desconocido: $schemaVersion"
        }

        return if (errors.isEmpty()) SchemaValidationResult.Valid else SchemaValidationResult.Invalid(errors)
    }

    private fun validateAzaharIni(text: String, errors: MutableList<String>) {
        val doc = IniSerializer.parse(text)
        val requiredSections = listOf("Controls", "Renderer", "Layout", "System")
        for (sec in requiredSections) {
            if (sec !in doc.sections()) errors += "Falta sección [$sec] en Azahar config.ini."
        }
        val gfxApi = doc.get("Renderer", "graphics_api")
        if (gfxApi !in listOf("1", "2")) {
            errors += "Azahar Renderer.graphics_api inválido ('$gfxApi'); esperado 1 (OpenGL) o 2 (Vulkan)."
        }
        if (doc.get("Layout", "layout_option").isNullOrBlank()) {
            errors += "Falta Layout.layout_option en Azahar config.ini."
        }
    }

    private fun validateEdenQtIni(text: String, errors: MutableList<String>) {
        val doc = QtIniSerializer.parse(text)
        val requiredSections = listOf("Controls", "Renderer", "System", "Data%20Storage")
        for (sec in requiredSections) {
            if (sec !in doc.sections()) errors += "Falta sección [$sec] en Eden config.ini."
        }
        if (doc.get("Renderer", "backend").isNullOrBlank()) {
            errors += "Falta Renderer.backend en Eden config.ini."
        }
    }

    private fun validateCemuSettingsXml(text: String, errors: MutableList<String>) {
        val doc = runCatching { XmlConfigSerializer.parse(text) }.getOrElse {
            errors += "XML mal formado en Cemu settings.xml: ${it.message}"
            return
        }
        if (doc.rootTagName() != "content") {
            errors += "Nodo raíz inválido en Cemu settings.xml: esperado <content>, obtenido <${doc.rootTagName()}>."
        }
        if (doc.getText("content", "Graphic", "api").isNullOrBlank()) {
            errors += "Falta <Graphic><api> en Cemu settings.xml."
        }
    }

    private fun validateCemuControllerXml(text: String, errors: MutableList<String>) {
        val doc = runCatching { XmlConfigSerializer.parse(text, indentUnit = "\t") }.getOrElse {
            errors += "XML mal formado en Cemu controller0.xml: ${it.message}"
            return
        }
        if (doc.rootTagName() != "emulated_controller") {
            errors += "Nodo raíz inválido en controller0.xml: esperado <emulated_controller>."
        }
        if (doc.getText("emulated_controller", "controller", "display_name").isNullOrBlank()) {
            errors += "Falta <controller><display_name> en Cemu controller0.xml."
        }
    }

    private fun validateRetroArchCfg(text: String, errors: MutableList<String>) {
        val doc = RetroArchCfgSerializer.parse(text)
        if (doc.get("bundle_assets_src_path") != null) {
            errors += "retroarch.cfg contiene 'bundle_assets_src_path' específico de dispositivo (debe omitirse según PA-07)."
        }
        val requiredKeys = listOf("system_directory", "savefile_directory", "savestate_directory", "menu_driver", "video_driver")
        for (k in requiredKeys) {
            if (doc.get(k).isNullOrBlank()) errors += "Falta clave obligatoria '$k' en retroarch.cfg."
        }
    }

    private fun validateRetroArchOpt(text: String, errors: MutableList<String>) {
        val doc = RetroArchCfgSerializer.parse(text)
        if (doc.keys().isEmpty()) {
            errors += "Archivo .opt de core RetroArch vacío o sin pares clave = \"valor\" válidos."
        }
    }

    private fun validateJson(text: String, errors: MutableList<String>) {
        runCatching { JsonConfigSerializer.parse(text) }.onFailure {
            errors += "JSON inválido: ${it.message}"
        }
    }
}
