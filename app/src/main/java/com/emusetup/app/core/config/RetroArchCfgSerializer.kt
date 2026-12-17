package com.emusetup.app.core.config

/**
 * Serializador para RetroArch `retroarch.cfg` y opciones de cores `.opt` (`key = "value"`).
 * Sanitiza claves específicas de dispositivo como `bundle_assets_src_path` (PA-07) y `cheevos_token`/`cheevos_password`.
 */
class RetroArchCfgDocument internal constructor(
    private val entries: LinkedHashMap<String, String>
) {
    fun get(key: String): String? = entries[key]

    fun set(key: String, value: String): RetroArchCfgDocument {
        entries[key] = value
        return this
    }

    fun remove(key: String): RetroArchCfgDocument {
        entries.remove(key)
        return this
    }

    fun keys(): Set<String> = entries.keys

    fun sanitizeDeviceSpecificAndSecrets(): RetroArchCfgDocument {
        // PA-07: ruta aleatoria /data/app/~~.../base.apk única de la instalación origen
        entries.remove("bundle_assets_src_path")
        if (entries.containsKey("cheevos_token")) entries["cheevos_token"] = ""
        if (entries.containsKey("cheevos_password")) entries["cheevos_password"] = ""
        return this
    }

    fun serialize(): String = entries.entries.joinToString("\n") { (k, v) ->
        "$k = \"$v\""
    }
}

object RetroArchCfgSerializer {

    private val lineRegex = Regex("""^\s*([A-Za-z0-9_.\-]+)\s*=\s*"(.*)"\s*$""")

    fun parse(content: String): RetroArchCfgDocument {
        val map = LinkedHashMap<String, String>()
        val normalized = content.replace("\r\n", "\n")
        for (line in normalized.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val m = lineRegex.matchEntire(trimmed)
            if (m != null) {
                map[m.groupValues[1]] = m.groupValues[2]
            } else if (trimmed.contains("=")) {
                val idx = trimmed.indexOf('=')
                val k = trimmed.substring(0, idx).trim()
                val v = trimmed.substring(idx + 1).trim().removeSurrounding("\"")
                map[k] = v
            }
        }
        return RetroArchCfgDocument(map)
    }
}
