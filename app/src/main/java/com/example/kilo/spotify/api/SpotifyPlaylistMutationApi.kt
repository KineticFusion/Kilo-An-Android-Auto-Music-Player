package com.example.kilo.spotify.api

import com.example.kilo.spotify.SpotifyException
import com.example.kilo.spotify.SpotifyGraphqlClient
import com.example.kilo.spotify.parser.SpotifyParsers
import com.example.kilo.spotify.arr
import com.example.kilo.spotify.int
import com.example.kilo.spotify.models.PlaylistItemRef
import com.example.kilo.spotify.models.*
import com.example.kilo.spotify.obj
import com.example.kilo.spotify.str
import com.example.kilo.spotify.j
import com.example.kilo.spotify.toJsonPrimitive
import com.example.kilo.spotify.toJsonPrimitiveOrNull
import com.example.kilo.spotify.toOrgJsonObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.putJsonArray

class SpotifyPlaylistMutationApi(private val graphqlClient: SpotifyGraphqlClient) {
    suspend fun addTracksToPlaylist(
        playlistId: String,
        trackUris: List<String>,
    ): Result<Unit> =
        runCatching {
            val vars =
                buildJsonObject {
                    put("playlistUri", j("spotify:playlist:$playlistId"))
                    putJsonArray("uris") {
                        trackUris.forEach { add(j(it)) }
                    }
                }

            graphqlClient.graphqlPost(
                operationName = "addToPlaylist",
                variables = vars.toOrgJsonObject(),
            )
            SpotifyGraphqlClient.log("D", "addToPlaylist: added ${trackUris.size} tracks to $playlistId")
        }

    suspend fun removeTracksFromPlaylist(
        playlistId: String,
        items: List<PlaylistItemRef>,
    ): Result<Unit> =
        runCatching {
            val vars =
                buildJsonObject {
                    put("playlistUri", j("spotify:playlist:$playlistId"))
                    putJsonArray("items") {
                        items.forEach { item ->
                            add(buildJsonObject {
                                put("uri", j(item.uri))
                                put("uid", j(item.uid))
                            })
                        }
                    }
                }

            graphqlClient.graphqlPost(
                operationName = "removeFromPlaylist",
                variables = vars.toOrgJsonObject(),
            )
            SpotifyGraphqlClient.log("D", "removeFromPlaylist: removed ${items.size} tracks from $playlistId")
        }

    suspend fun moveItemsInPlaylist(
        playlistId: String,
        uids: List<String>,
        beforeUid: String?,
    ): Result<Unit> =
        runCatching {
            val vars =
                buildJsonObject {
                    put("playlistUri", j("spotify:playlist:$playlistId"))
                    putJsonArray("uids") {
                        uids.forEach { add(j(it)) }
                    }
                    put("beforeUid", beforeUid?.toJsonPrimitiveOrNull() ?: JsonNull)
                }

            graphqlClient.graphqlPost(
                operationName = "moveItemsInPlaylist",
                variables = vars.toOrgJsonObject(),
            )
            SpotifyGraphqlClient.log("D", "moveItemsInPlaylist: moved ${uids.size} items in $playlistId")
        }

    suspend fun editPlaylistAttributes(
        playlistId: String,
        newName: String? = null,
        newDescription: String? = null,
    ): Result<Unit> =
        runCatching {
            val vars =
                buildJsonObject {
                    put("playlistUri", j("spotify:playlist:$playlistId"))
                    put("name", newName?.toJsonPrimitiveOrNull() ?: JsonNull)
                    put("description", newDescription?.toJsonPrimitiveOrNull() ?: JsonNull)
                }

            graphqlClient.graphqlPost(
                operationName = "editPlaylistAttributes",
                variables = vars.toOrgJsonObject(),
            )
            SpotifyGraphqlClient.log("D", "editPlaylistAttributes: updated $playlistId (name=$newName, desc=${newDescription != null})")
        }

    suspend fun createPlaylist(
        name: String,
        isPublic: Boolean = false,
        isCollaborative: Boolean = false,
        description: String = "",
    ): Result<SpotifyPlaylist> =
        runCatching {
            val vars =
                buildJsonObject {
                    put("name", j(name))
                    put("public", j(isPublic))
                    put("collaborative", j(isCollaborative))
                    put("description", j(description))
                }

            val response =
                graphqlClient.graphqlPost(
                    operationName = "createPlaylist",
                    variables = vars.toOrgJsonObject(),
                )

            val playlistData =
                response.obj("data")?.obj("createPlaylist")
                    ?: throw SpotifyException(500, "Invalid createPlaylist response")

            val uri = playlistData.str("uri") ?: ""
            val playlistId = uri.substringAfterLast(":")

            // Fetch the full playlist to return - need queryApi reference
            // For now, return the basic playlist info
            throw UnsupportedOperationException("Need queryApi reference")
        }

    suspend fun deletePlaylist(playlistId: String): Result<Boolean> =
        runCatching {
            val vars =
                buildJsonObject {
                    put("playlistUri", j("spotify:playlist:$playlistId"))
                }

            graphqlClient.graphqlPost(
                operationName = "deletePlaylist",
                variables = vars.toOrgJsonObject(),
            )
            SpotifyGraphqlClient.log("D", "deletePlaylist: deleted $playlistId")
            true
        }

    suspend fun followPlaylist(playlistId: String, isPublic: Boolean = false): Result<Boolean> =
        runCatching {
            val vars =
                buildJsonObject {
                    put("playlistUri", j("spotify:playlist:$playlistId"))
                    put("public", j(isPublic))
                }

            graphqlClient.graphqlPost(
                operationName = "followPlaylist",
                variables = vars.toOrgJsonObject(),
            )
            SpotifyGraphqlClient.log("D", "followPlaylist: followed $playlistId")
            true
        }

    suspend fun unfollowPlaylist(playlistId: String): Result<Boolean> =
        runCatching {
            val vars =
                buildJsonObject {
                    put("playlistUri", j("spotify:playlist:$playlistId"))
                }

            graphqlClient.graphqlPost(
                operationName = "unfollowPlaylist",
                variables = vars.toOrgJsonObject(),
            )
            SpotifyGraphqlClient.log("D", "unfollowPlaylist: unfollowed $playlistId")
            true
        }
}