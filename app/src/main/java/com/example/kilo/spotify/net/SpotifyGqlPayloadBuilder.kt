package com.example.kilo.spotify.net

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import com.example.kilo.spotify.SpotifyHashProvider

object SpotifyGqlPayloadBuilder {
    private val provider = SpotifyHashProvider()

    fun resolveHashCandidates(operationName: String): List<String> {
        val primaryHash = provider.getHash(operationName).orEmpty()
        return buildList {
            if (primaryHash.isNotBlank()) add(primaryHash)
        }
    }

    fun buildGqlBody(
        operationName: String,
        sha256Hash: String,
        variables: JsonObject,
    ): JsonObject =
        buildJsonObject {
            put("variables", variables)
            put("operationName", operationName)
            putJsonObject("extensions") {
                putJsonObject("persistedQuery") {
                    put("version", 1)
                    put("sha256Hash", sha256Hash)
                }
            }
        }
}