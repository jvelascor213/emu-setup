package com.emusetup.app.core.config

/**
 * Serializador Qt-INI (formato Eden `config.ini` y perfiles en `custom/`):
 * soporta secciones escapadas como `[Data%20Storage]`, subkeys con `\` (`clave\default=false`),
 * valores entre comillas y sanitización de campos sensibles (`eden_token`, `serial_battery`, `serial_unit`).
 */
object QtIniSerializer {

    fun parse(content: String): IniDocument = IniSerializer.parse(content, defaultSeparator = "=")

    fun setWithDefaultFlag(doc: IniDocument, section: String, key: String, value: String, isDefault: Boolean = false): IniDocument {
        doc.set(section, "$key\\default", isDefault.toString())
        doc.set(section, key, value)
        return doc
    }

    fun sanitizeSensitiveKeys(doc: IniDocument, safeDeviceName: String = "Handheld"): IniDocument {
        if (doc.get("WebService", "eden_token") != null) {
            setWithDefaultFlag(doc, "WebService", "eden_token", "", isDefault = true)
        }
        if (doc.get("Miscellaneous", "serial_battery") != null) {
            setWithDefaultFlag(doc, "Miscellaneous", "serial_battery", "", isDefault = true)
        }
        if (doc.get("Miscellaneous", "serial_unit") != null) {
            setWithDefaultFlag(doc, "Miscellaneous", "serial_unit", "", isDefault = true)
        }
        if (doc.get("System", "serial_battery") != null) {
            setWithDefaultFlag(doc, "System", "serial_battery", "", isDefault = true)
        }
        if (doc.get("System", "serial_unit") != null) {
            setWithDefaultFlag(doc, "System", "serial_unit", "", isDefault = true)
        }
        if (doc.get("System", "device_name") != null) {
            setWithDefaultFlag(doc, "System", "device_name", safeDeviceName, isDefault = false)
        }
        return doc
    }
}
