package com.example.kilo.streaming

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URLDecoder

/**
 * JsonObject extensions for easier parsing.
 */
fun JsonObject.str(key: String): String? = this[key]?.let { element ->
    if (element is JsonPrimitive) element.content
    else if (element is JsonObject) element.toString()
    else null
}

fun JsonObject.str(key: String, default: String): String = str(key) ?: default

fun JsonObject.obj(key: String): JsonObject? = this[key]?.let {
    if (it is JsonObject) it else null
}

fun JsonObject.arr(key: String): List<JsonObject> = this[key]?.let {
    if (it is JsonArray) it.mapNotNull { if (it is JsonObject) it else null } else emptyList()
} ?: emptyList()

fun JsonObject.put(key: String, value: Any): JsonObject {
    val map = this.toMutableMap()
    map[key] = value.toJsonElement()
    return JsonObject(map)
}

private fun Any.toJsonElement(): JsonElement = when (this) {
    is String -> JsonPrimitive(this)
    is Number -> JsonPrimitive(this)
    is Boolean -> JsonPrimitive(this)
    is JsonObject -> this
    else -> JsonPrimitive(this.toString())
}

/**
 * Builds a JSON object with a fluent API.
 */
inline fun buildJsonObject(builder: JsonObject.() -> Unit): JsonObject {
    val obj = JsonObject(emptyMap())
    obj.builder()
    return obj
}

/**
 * Parses a signatureCipher/cipher query string into a map.
 */
fun parseCipher(cipher: String): Map<String, String> {
    return cipher.split('&').associate { part ->
        URLDecoder.decode(part.substringBefore('='), "UTF-8") to URLDecoder.decode(part.substringAfter('=', ""), "UTF-8")
    }
}