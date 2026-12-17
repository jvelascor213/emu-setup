package com.emusetup.app.core.config

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Serializador JSON estructurado para emuladores o perfiles en formato JSON (RF-08).
 */
class JsonConfigDocument internal constructor(
    private val map: LinkedHashMap<String, JsonElement>
) {
    fun getString(key: String): String? = (map[key] as? JsonPrimitive)?.content

    fun setString(key: String, value: String): JsonConfigDocument {
        map[key] = JsonPrimitive(value)
        return this
    }

    fun setBoolean(key: String, value: Boolean): JsonConfigDocument {
        map[key] = JsonPrimitive(value)
        return this
    }

    fun setInt(key: String, value: Int): JsonConfigDocument {
        map[key] = JsonPrimitive(value)
        return this
    }

    fun keys(): Set<String> = map.keys

    fun serialize(): String = JsonConfigSerializer.prettyJson.encodeToString(JsonObject(map))
}

object JsonConfigSerializer {

    internal val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    fun parse(content: String): JsonConfigDocument {
        val obj = prettyJson.decodeFromString<JsonObject>(content)
        return JsonConfigDocument(LinkedHashMap(obj))
    }
}
