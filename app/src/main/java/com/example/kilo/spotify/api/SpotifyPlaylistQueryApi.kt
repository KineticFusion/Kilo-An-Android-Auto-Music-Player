package com.example.kilo.spotify.api

import com.example.kilo.spotify.SpotifyException
import com.example.kilo.spotify.SpotifyGraphqlClient
import com.example.kilo.spotify.arr
import com.example.kilo.spotify.bool
import com.example.kilo.spotify.int
import com.example.kilo.spotify.jsonObject
import com.example.kilo.spotify.mapNotNull
import com.example.kilo.spotify.map
import com.example.kilo.spotify.filter
import com.example.kilo.spotify.firstOrNull
import com.example.kilo.spotify.jsonObject as jsonObjectExt
import com.example.kilo.spotify.models.SpotifyImage
import com.example.kilo.spotify.models.SpotifyPaging
import com.example.kilo.spotify.models.SpotifyPlaylist
import com.example.kilo.spotify.models.SpotifyPlaylistTrack
import com.example.kilo.spotify.net.SpotifyGqlExecutor
import com.example.kilo.spotify.obj
import com.example.kilo.spotify.str
import com.example.kilo.spotify.j
import com.example.kilo.spotify.toJsonPrimitive
import com.example.kilo.spotify.toJsonPrimitiveOrNull
import com.example.kilo.spotify.toOrgJsonObject
import com.example.kilo.spotify.parser.SpotifyParsers
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.putJsonArray
import org.json.JSONObject

class SpotifyPlaylistQueryApi(private val graphqlClient: SpotifyGraphqlClient) {
    suspend fun myPlaylists(
        limit: Int = 50,
        offset: Int = 0,
    ): Result<SpotifyPaging<SpotifyPlaylist>> =
        runCatching {
            val vars =
                buildJsonObject {
                    putJsonArray("filters") { add(j("Playlists")) }
                    put("order", (null as String?)?.toJsonPrimitiveOrNull() ?: JsonNull)
                    put("textFilter", j(""))
                    putJsonArray("features") {
                        add(j("PLAYLISTS"))
                        add(j("LIKED_SONGS"))
                        add(j("YOUR_EPISODES_V2"))
                        add(j("PRERELEASES"))
                        add(j("EVENTS"))
                    }
                    put("limit", j(limit))
                    put("offset", j(offset))
                    put("flatten", j(false))
                    putJsonArray("expandedFolders") {}
                    put("folderUri", (null as String?)?.toJsonPrimitiveOrNull() ?: JsonNull)
                    put("includeFoldersWhenFlattening", j(true))
                }

            val response =
                graphqlClient.graphqlPost(
                    operationName = "libraryV3",
                    variables = vars.toOrgJsonObject(),
                )

            val libraryData =
                response.obj("data")?.obj("me")?.obj("libraryV3")
                    ?: throw SpotifyException(500, "Invalid libraryV3 response for playlists")

            val totalCount = libraryData.int("totalCount") ?: 0
            val pagingInfo = libraryData.obj("pagingInfo")

            val playlists =
                libraryData.arr("items")?.mapNotNull { itemElem ->
                    val wrapper = itemElem.jsonObject()?.obj("item") ?: return@mapNotNull null
                    val typeName = wrapper.str("__typename") ?: ""
                    if (!typeName.contains("Playlist", ignoreCase = true) && !typeName.contains("Folder", ignoreCase = true)) {
                        return@mapNotNull null
                    }
                    val data = wrapper.obj("data") ?: return@mapNotNull null

                    val playlistUri = wrapper.str("_uri") ?: data.str("uri") ?: return@mapNotNull null
                    val playlistId = playlistUri.substringAfterLast(":")
                    val name = data.obj("profile")?.str("name") ?: data.str("name") ?: return@mapNotNull null

                    val images =
                        data
                            .obj("visuals")
                            ?.obj("avatarImage")
                            ?.arr("sources")
                            ?.let { SpotifyParsers.parseGqlImages(it) }
                            ?: emptyList()

                    val ownerData = data.obj("ownerV2") ?: data.obj("owner") ?: return@mapNotNull null
                    val ownerId = ownerData.str("uri")?.substringAfterLast(":") ?: ""
                    val ownerName = ownerData.obj("profile")?.str("name") ?: ownerData.str("name") ?: ""

                    val isFolder = typeName.contains("Folder", ignoreCase = true)
                    val isPublic = data.bool("public") ?: false
                    val collaborative = data.bool("collaborative") ?: false
                    val description = data.str("description") ?: ""
                    val trackCount = data.obj("tracksV2")?.int("totalCount") ?: 0

                    SpotifyPlaylist(
                        id = playlistId,
                        name = name,
                        images = images,
                        uri = playlistUri,
                        ownerId = ownerId,
                        ownerName = ownerName,
                        isPublic = isPublic,
                        isCollaborative = collaborative,
                        description = description,
                        trackCount = trackCount,
                        isFolder = isFolder,
                    )
                } ?: emptyList()

            SpotifyPaging(
                items = playlists,
                total = totalCount,
                limit = pagingInfo?.int("limit") ?: limit,
                offset = pagingInfo?.int("offset") ?: offset,
            )
        }

    suspend fun myLibraryNode(
        folderUri: String? = null,
        limit: Int = 50,
        offset: Int = 0,
    ): Result<SpotifyPaging<com.example.kilo.spotify.models.SpotifyLibraryItem>> =
        runCatching {
            val vars =
                buildJsonObject {
                    putJsonArray("filters") {}
                    put("order", (null as String?)?.toJsonPrimitiveOrNull() ?: JsonNull)
                    put("textFilter", j(""))
                    putJsonArray("features") {
                        add(j("LIKED_SONGS"))
                        add(j("YOUR_EPISODES_V2"))
                        add(j("PRERELEASES"))
                        add(j("EVENTS"))
                    }
                    put("limit", j(limit))
                    put("offset", j(offset))
                    put("flatten", j(true))
                    putJsonArray("expandedFolders") {}
                    put("folderUri", folderUri?.toJsonPrimitiveOrNull() ?: JsonNull)
                    put("includeFoldersWhenFlattening", j(true))
                }

            val response =
                graphqlClient.graphqlPost(
                    operationName = "libraryV3",
                    variables = vars.toOrgJsonObject(),
                )

            val libraryData =
                response.obj("data")?.obj("me")?.obj("libraryV3")
                    ?: throw SpotifyException(500, "Invalid libraryV3 response")

            val totalCount = libraryData.int("totalCount") ?: 0
            val pagingInfo = libraryData.obj("pagingInfo")

            val items =
                libraryData.arr("items")?.mapNotNull { itemElem ->
                    val wrapper = itemElem.jsonObject()?.obj("item") ?: return@mapNotNull null
                    val typeName = wrapper.str("__typename") ?: ""
                    val data = wrapper.obj("data") ?: return@mapNotNull null
                    val uri = wrapper.str("_uri") ?: wrapper.str("uri") ?: return@mapNotNull null
                    val id = uri.substringAfterLast(":")
                    val name = data.obj("profile")?.str("name") ?: data.str("name") ?: return@mapNotNull null

                    val images =
                        data
                            .obj("visuals")
                            ?.obj("avatarImage")
                            ?.arr("sources")
                            ?.let { SpotifyParsers.parseGqlImages(it) }
                            ?: emptyList()

                    when {
                        typeName.contains("Playlist", ignoreCase = true) -> {
                            val ownerData = data.obj("ownerV2") ?: data.obj("owner") ?: return@mapNotNull null
                            val ownerId = ownerData.str("uri")?.substringAfterLast(":") ?: ""
                            val ownerName = ownerData.obj("profile")?.str("name") ?: ownerData.str("name") ?: ""
                            val isPublic = data.bool("public") ?: false
                            val collaborative = data.bool("collaborative") ?: false
                            val description = data.str("description") ?: ""
                            val trackCount = data.obj("tracksV2")?.int("totalCount") ?: 0
                            com.example.kilo.spotify.models.SpotifyLibraryItem.Playlist(
                                id = id,
                                name = name,
                                images = images,
                                uri = uri,
                                ownerId = ownerId,
                                ownerName = ownerName,
                                isPublic = isPublic,
                                isCollaborative = collaborative,
                                description = description,
                                trackCount = trackCount,
                            )
                        }
                        typeName.contains("Folder", ignoreCase = true) -> {
                            com.example.kilo.spotify.models.SpotifyLibraryItem.Folder(
                                id = id,
                                name = name,
                                uri = uri,
                                childrenCount = data.obj("children")?.arr("items")?.length() ?: 0,
                            )
                        }
                        typeName.contains("Artist", ignoreCase = true) -> {
                            val artistUri = wrapper.str("_uri") ?: data.str("uri") ?: return@mapNotNull null
                            val artistId = artistUri.substringAfterLast(":")
                            com.example.kilo.spotify.models.SpotifyLibraryItem.Artist(
                                id = artistId,
                                name = name,
                                images = images,
                                uri = artistUri,
                            )
                        }
                        typeName.contains("Album", ignoreCase = true) -> {
                            val albumUri = wrapper.str("_uri") ?: data.str("uri") ?: return@mapNotNull null
                            val albumId = albumUri.substringAfterLast(":")
                            com.example.kilo.spotify.models.SpotifyLibraryItem.Album(
                                id = albumId,
                                name = name,
                                images = images,
                                uri = albumUri,
                            )
                        }
                        else -> return@mapNotNull null
                    }
                } ?: emptyList()

            SpotifyPaging(
                items = items,
                total = totalCount,
                limit = pagingInfo?.int("limit") ?: limit,
                offset = pagingInfo?.int("offset") ?: offset,
            )
        }

    suspend fun playlist(playlistId: String): Result<SpotifyPlaylist> =
        runCatching {
            val vars =
                buildJsonObject {
                    put("uri", j("spotify:playlist:$playlistId"))
                }

            val response =
                graphqlClient.graphqlPost(
                    operationName = "fetchPlaylist",
                    variables = vars.toOrgJsonObject(),
                )

            val playlistData =
                response.obj("data")?.obj("playlistV2")
                    ?: throw SpotifyException(500, "Invalid fetchPlaylist response")

            val data = playlistData.obj("data") ?: throw SpotifyException(500, "Invalid playlist data")
            val uri = playlistData.str("uri") ?: "spotify:playlist:$playlistId"
            val name = data.obj("profile")?.str("name") ?: data.str("name") ?: ""
            val description = data.str("description") ?: ""
            val isPublic = data.bool("public") ?: false
            val collaborative = data.bool("collaborative") ?: false
            val trackCount = data.obj("tracksV2")?.int("totalCount") ?: 0

            val images = data
                    .obj("visuals")
                    ?.obj("avatarImage")
                    ?.arr("sources")
                    ?.let { SpotifyParsers.parseGqlImages(it) }
                ?: emptyList<SpotifyImage>()

            val ownerData = data.obj("ownerV2") ?: data.obj("owner")
            val ownerId = ownerData?.str("uri")?.substringAfterLast(":") ?: ""
            val ownerName = ownerData?.obj("profile")?.str("name") ?: ownerData?.str("name") ?: ""

            SpotifyPlaylist(
                id = playlistId,
                name = name,
                images = images,
                uri = uri,
                ownerId = ownerId,
                ownerName = ownerName,
                isPublic = isPublic,
                isCollaborative = collaborative,
                description = description,
                trackCount = trackCount,
                isFolder = false,
            )
        }

    suspend fun playlistTracks(
        playlistId: String,
        limit: Int = 100,
        offset: Int = 0,
    ): Result<SpotifyPaging<SpotifyPlaylistTrack>> =
        runCatching {
            val vars =
                buildJsonObject {
                    put("uri", j("spotify:playlist:$playlistId"))
                    put("offset", j(offset))
                    put("limit", j(limit))
                }

            val response =
                graphqlClient.graphqlPost(
                    operationName = "fetchPlaylist",
                    variables = vars.toOrgJsonObject(),
                )

            val playlistData =
                response.obj("data")?.obj("playlistV2")
                    ?: throw SpotifyException(500, "Invalid fetchPlaylist response")

            val tracksData = playlistData.obj("data")?.obj("tracksV2")
                ?: throw SpotifyException(500, "Invalid tracks data")

            val pagingInfo = tracksData.obj("pagingInfo")
            val total = tracksData.int("totalCount") ?: 0

            val playlistTracks =
                tracksData.arr("items")?.mapNotNull { itemElem ->
                    val wrapper = itemElem.jsonObject()?.obj("track") ?: return@mapNotNull null
                    val trackData = wrapper.obj("data") ?: return@mapNotNull null
                    val wrapperUri = wrapper.str("_uri") ?: wrapper.str("uri")
                    val track = SpotifyParsers.parseGqlTrack(trackData, uriOverride = wrapperUri)
                    if (track.id.isBlank() || track.name.isBlank()) return@mapNotNull null
                    val addedAt = wrapper.str("addedAt") ?: ""
                    val addedByData = wrapper.obj("addedBy")
                    val addedBy = addedByData?.obj("profile")?.str("name") ?: addedByData?.str("name") ?: ""
                    val uid = itemElem.jsonObject()?.str("uid") ?: ""
                    SpotifyPlaylistTrack(
                        track = track,
                        addedAt = addedAt,
                        addedBy = addedBy,
                        uid = uid,
                    )
                } ?: emptyList()

            SpotifyPaging(
                items = playlistTracks,
                total = total,
                limit = pagingInfo?.int("limit") ?: limit,
                offset = pagingInfo?.int("offset") ?: offset,
            )
        }

    suspend fun getUserPlaylists(userUri: String, limit: Int = 50, offset: Int = 0): Result<SpotifyPaging<SpotifyPlaylist>> =
        runCatching {
            // Use REST API for user playlists as GraphQL may not support this directly
            SpotifyGqlExecutor.authenticatedGet(
                "users/${userUri.substringAfterLast(":")}/playlists?limit=$limit&offset=$offset",
                SpotifyPaging.serializer(SpotifyPlaylist.serializer()),
            )
        }

    suspend fun searchPlaylists(query: String, limit: Int = 20, offset: Int = 0): Result<SpotifyPaging<SpotifyPlaylist>> =
        runCatching {
            val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
            SpotifyGqlExecutor.authenticatedGet(
                "search?q=$encodedQuery&type=playlist&limit=$limit&offset=$offset",
                SpotifyPaging.serializer(SpotifyPlaylist.serializer()),
            )
        }
}