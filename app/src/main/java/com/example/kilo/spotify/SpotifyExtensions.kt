package com.example.kilo.spotify

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.long
import org.json.JSONArray
import org.json.JSONObject

// Extension functions for kotlinx.serialization.json.JsonObject (matching YumaPlayer)
public fun JsonObject.obj(key: String): JsonObject? =
    try { (this[key] as? JsonObject)?.takeIf { it !is JsonNull } } catch (_: Exception) { null }

public fun JsonObject.arr(key: String): JsonArray? =
    try { (this[key] as? JsonArray)?.takeIf { it !is JsonNull } } catch (_: Exception) { null }

public fun JsonObject.str(key: String): String? =
    try { (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content } catch (_: Exception) { null }

public fun JsonObject.int(key: String): Int? =
    try { (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.int } catch (_: Exception) { null }

public fun JsonObject.bool(key: String): Boolean? =
    try { (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.boolean } catch (_: Exception) { null }

public fun JsonElement.jsonObject(): JsonObject = this as JsonObject
public fun JsonElement.jsonArray(): JsonArray = this as JsonArray

// Extension functions for org.json.JSONObject (used by SpotifyGraphqlClient.graphqlPost)
public fun JSONObject.obj(key: String): JSONObject? =
    try { this.optJSONObject(key)?.takeIf { it.length() > 0 } } catch (_: Exception) { null }

public fun JSONObject.arr(key: String): JSONArray? =
    try { this.optJSONArray(key)?.takeIf { it.length() > 0 } } catch (_: Exception) { null }

public fun JSONObject.str(key: String): String? =
    try { this.optString(key).takeIf { it.isNotBlank() } } catch (_: Exception) { null }

public fun JSONObject.int(key: String): Int? =
    try { this.optInt(key) } catch (_: Exception) { null }

public fun JSONObject.bool(key: String): Boolean? =
    try { this.optBoolean(key) } catch (_: Exception) { null }

public fun JSONObject.long(key: String): Long? =
    try { this.optLong(key) } catch (_: Exception) { null }

// Extension functions for org.json.JSONArray
public fun JSONArray.iterator(): Iterator<Any> = object : Iterator<Any> {
    private var index = 0
    override fun hasNext(): Boolean = index < length()
    override fun next(): Any = get(index++)
}

@JvmName("mapNotNullKilo") public inline fun <R> JSONArray.mapNotNull(transform: (Any) -> R?): List<R> {
    val list = mutableListOf<R>()
    for (i in 0 until length()) {
        val result = transform(get(i))
        if (result != null) list.add(result)
    }
    return list
}

@JvmName("mapKilo") public inline fun <R> JSONArray.map(transform: (Any) -> R): List<R> {
    val list = mutableListOf<R>()
    for (i in 0 until length()) {
        list.add(transform(get(i)))
    }
    return list
}

@JvmName("filterKilo") public fun JSONArray.filter(predicate: (Any) -> Boolean): List<Any> {
    val list = mutableListOf<Any>()
    for (i in 0 until length()) {
        val item = get(i)
        if (predicate(item)) list.add(item)
    }
    return list
}

@JvmName("firstOrNullKilo") public fun JSONArray.firstOrNull(): Any? = if (length() > 0) get(0) else null

// Nullable variants
@JvmName("mapNotNullOrEmptyKilo") public inline fun <R> JSONArray?.mapNotNull(transform: (Any) -> R?): List<R> = this?.mapNotNull(transform) ?: emptyList()
@JvmName("mapOrEmptyKilo") public inline fun <R> JSONArray?.map(transform: (Any) -> R): List<R> = this?.map(transform) ?: emptyList()
@JvmName("filterOrEmptyKilo") public fun JSONArray?.filter(predicate: (Any) -> Boolean): List<Any> = this?.filter(predicate) ?: emptyList()
@JvmName("firstOrNullOrNullKilo") public fun JSONArray?.firstOrNull(): Any? = this?.firstOrNull()

public fun Any.jsonObject(): JSONObject? = this as? JSONObject

// Convert org.json.JSONObject to kotlinx.serialization.json.JsonObject
public fun JSONObject.toKotlinxJsonObject(): JsonObject {
    return kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString(this.toString())
}

// Convert org.json.JSONArray to kotlinx.serialization.json.JsonArray
public fun JSONArray.toKotlinxJsonArray(): JsonArray {
    return kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString(this.toString())
}

// Convert kotlinx.serialization.json.JsonObject to org.json.JSONObject
public fun JsonObject.toOrgJsonObject(): org.json.JSONObject {
    return org.json.JSONObject(this.toString())
}

// Helper to create JsonPrimitive from primitives for buildJsonObject (kotlinx.serialization 1.6+)
// Use JsonPrimitive factory functions instead of constructor (protected in 1.6+)
public fun String.toJsonPrimitive(): JsonPrimitive = JsonPrimitive(this)
public fun Int.toJsonPrimitive(): JsonPrimitive = JsonPrimitive(this)
public fun Long.toJsonPrimitive(): JsonPrimitive = JsonPrimitive(this)
public fun Boolean.toJsonPrimitive(): JsonPrimitive = JsonPrimitive(this)
public fun Double.toJsonPrimitive(): JsonPrimitive = JsonPrimitive(this)
public fun Float.toJsonPrimitive(): JsonPrimitive = JsonPrimitive(this)
public fun String?.toJsonPrimitiveOrNull(): JsonPrimitive? = this?.toJsonPrimitive()
public fun Int?.toJsonPrimitiveOrNull(): JsonPrimitive? = this?.toJsonPrimitive()
public fun Long?.toJsonPrimitiveOrNull(): JsonPrimitive? = this?.toJsonPrimitive()
public fun Boolean?.toJsonPrimitiveOrNull(): JsonPrimitive? = this?.toJsonPrimitive()
public fun Double?.toJsonPrimitiveOrNull(): JsonPrimitive? = this?.toJsonPrimitive()
public fun Float?.toJsonPrimitiveOrNull(): JsonPrimitive? = this?.toJsonPrimitive()

// J primitive wrapper for use in buildJsonObject
public fun j(value: String): JsonPrimitive = value.toJsonPrimitive()
public fun j(value: Int): JsonPrimitive = value.toJsonPrimitive()
public fun j(value: Long): JsonPrimitive = value.toJsonPrimitive()
public fun j(value: Boolean): JsonPrimitive = value.toJsonPrimitive()
public fun j(value: Double): JsonPrimitive = value.toJsonPrimitive()
public fun j(value: Float): JsonPrimitive = value.toJsonPrimitive()
public fun j(value: Any?): JsonPrimitive = value?.toString()?.toJsonPrimitive() ?: JsonPrimitive("")