package com.example.kilo.spotify.api

import com.example.kilo.spotify.SpotifyException
import com.example.kilo.spotify.SpotifyGraphqlClient
import com.example.kilo.spotify.parser.SpotifyParsers
import com.example.kilo.spotify.arr
import com.example.kilo.spotify.bool
import com.example.kilo.spotify.int
import com.example.kilo.spotify.jsonObject
import com.example.kilo.spotify.mapNotNull
import com.example.kilo.spotify.map
import com.example.kilo.spotify.filter
import com.example.kilo.spotify.firstOrNull
import com.example.kilo.spotify.jsonObject as jsonObjectExt
import com.example.kilo.spotify.models.*
import com.example.kilo.spotify.net.SpotifyGqlExecutor
import com.example.kilo.spotify.obj
import com.example.kilo.spotify.str
import com.example.kilo.spotify.j
import com.example.kilo.spotify.toJsonPrimitive
import com.example.kilo.spotify.toJsonPrimitiveOrNull
import com.example.kilo.spotify.toOrgJsonObject
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.putJsonArray
import org.json.JSONObject

class SpotifyLibraryQueryApi(private val graphqlClient: SpotifyGraphqlClient) {
    suspend fun me(): Result<SpotifyUser> =
        runCatching {
            try {
                val response = graphqlClient.graphqlPost(
                    operationName = "profileAttributes",
                    variables = org.json.JSONObject(),
                )
                val profile =
                    response.obj("data")?.obj("me")?.obj("profile")
                        ?: throw SpotifyException(500, "Invalid profileAttributes response")
                val uri = profile.str("uri") ?: ""
                SpotifyUser(
                    id = uri.substringAfterLast(":"),
                    displayName = profile.str("name"),
                    email = null,
                    images = SpotifyParsers.parseGqlImages(profile.obj("avatar")?.arr("sources")),
                )
            } catch (e: Exception) {
                SpotifyGraphqlClient.log("W", "GQL me() failed, falling back to REST: ${e.message}")
                SpotifyGqlExecutor.authenticatedGet("me", SpotifyUser.serializer())
            }
        }

    suspend fun myArtists(
        limit: Int = 50,
        offset: Int = 0,
    ): Result<SpotifyPaging<SpotifyArtist>> =
        runCatching {
            val vars =
                buildJsonObject {
                    putJsonArray("filters") { add(j("Artists")) }
                    put("order", (null as String?)?.toJsonPrimitiveOrNull() ?: JsonNull)
                    put("textFilter", j(""))
                    putJsonArray("features") {
                        add(j("FOLLOWED_ARTISTS"))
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
                    ?: throw SpotifyException(500, "Invalid libraryV3 response")

            val totalCount = libraryData.int("totalCount") ?: 0
            val pagingInfo = libraryData.obj("pagingInfo")

            val artists =
                libraryData.arr("items")?.mapNotNull { itemElem ->
                    val wrapper = itemElem.jsonObject()?.obj("item") ?: return@mapNotNull null
                    val typeName = wrapper.str("__typename") ?: ""
                    if (!typeName.contains("Artist", ignoreCase = true)) return@mapNotNull null
                    val data = wrapper.obj("data") ?: return@mapNotNull null

                    val artistUri = wrapper.str("_uri") ?: data.str("uri") ?: return@mapNotNull null
                    val artistId = artistUri.substringAfterLast(":")
                    val name =
                        data.obj("profile")?.str("name")
                            ?: data.str("name")
                            ?: return@mapNotNull null

                    val images =
                        data
                            .obj("visuals")
                            ?.obj("avatarImage")
                            ?.arr("sources")
                            ?.let { SpotifyParsers.parseGqlImages(it) }
                            ?: emptyList()

                    SpotifyArtist(
                        id = artistId,
                        name = name,
                        images = images,
                        uri = artistUri,
                    )
                } ?: emptyList()

            SpotifyPaging(
                items = artists,
                total = totalCount,
                limit = pagingInfo?.int("limit") ?: limit,
                offset = pagingInfo?.int("offset") ?: offset,
            )
        }

    suspend fun likedSongs(
        limit: Int = 50,
        offset: Int = 0,
    ): Result<SpotifyPaging<SpotifySavedTrack>> =
        runCatching {
            val vars =
                buildJsonObject {
                    put("offset", j(offset))
                    put("limit", j(limit))
                }

            val response =
                graphqlClient.graphqlPost(
                    operationName = "fetchLibraryTracks",
                    variables = vars.toOrgJsonObject(),
                )

            val tracksData =
                response
                    .obj("data")
                    ?.obj("me")
                    ?.obj("library")
                    ?.obj("tracks")
                    ?: throw SpotifyException(500, "Invalid fetchLibraryTracks response")

            val pagingInfo = tracksData.obj("pagingInfo")

            val savedTracks =
                tracksData.arr("items")?.mapNotNull { elem ->
                    val trackWrapper = elem.jsonObject()?.obj("track") ?: return@mapNotNull null
                    val trackData = trackWrapper.obj("data") ?: return@mapNotNull null
                    val wrapperUri = trackWrapper.str("_uri") ?: trackWrapper.str("uri")
                    val track = SpotifyParsers.parseGqlTrack(trackData, uriOverride = wrapperUri)
                    if (track.id.isBlank() || track.name.isBlank()) return@mapNotNull null
                    // Extract addedAt from the wrapper element
                    val addedAt = trackWrapper.str("addedAt") ?: elem.jsonObject()?.str("addedAt") ?: ""
                    SpotifySavedTrack(addedAt = addedAt, track = track)
                } ?: emptyList()

            val total = tracksData.int("totalCount") ?: 0
            SpotifyGraphqlClient.log("D", "likedSongs GQL: received ${savedTracks.size} tracks, total: $total")

            SpotifyPaging(
                items = savedTracks,
                total = total,
                limit = pagingInfo?.int("limit") ?: limit,
                offset = pagingInfo?.int("offset") ?: offset,
            )
        }

    suspend fun addToLibrary(uris: List<String>): Result<Unit> =
        runCatching {
            val vars =
                buildJsonObject {
                    putJsonArray("libraryItemUris") {
                        uris.forEach { add(j(it)) }
                    }
                }
            graphqlClient.graphqlPost(
                operationName = "addToLibrary",
                variables = vars.toOrgJsonObject(),
            )
            SpotifyGraphqlClient.log("D", "addToLibrary: added ${uris.size} items")
        }

    suspend fun removeFromLibrary(uris: List<String>): Result<Unit> =
        runCatching {
            val vars =
                buildJsonObject {
                    putJsonArray("libraryItemUris") {
                        uris.forEach { add(j(it)) }
                    }
                }
            graphqlClient.graphqlPost(
                operationName = "removeFromLibrary",
                variables = vars.toOrgJsonObject(),
            )
            SpotifyGraphqlClient.log("D", "removeFromLibrary: removed ${uris.size} items")
        }

    suspend fun recentlyPlayed(limit: Int = 20): Result<SpotifyRecentlyPlayed> =
        runCatching {
            SpotifyGqlExecutor.authenticatedGet(
                "me/player/recently-played?limit=$limit",
                SpotifyRecentlyPlayed.serializer(),
                failFastOn429 = true,
            )
        }

    suspend fun topTracks(
        timeRange: String = "medium_term",
        limit: Int = 50,
        offset: Int = 0,
    ): Result<SpotifyPaging<SpotifyTrack>> =
        runCatching {
            SpotifyGqlExecutor.authenticatedGet(
                "me/top/tracks?time_range=$timeRange&limit=$limit&offset=$offset",
                SpotifyPaging.serializer(SpotifyTrack.serializer()),
                failFastOn429 = true,
            )
        }

    suspend fun topArtists(
        timeRange: String = "medium_term",
        limit: Int = 50,
        offset: Int = 0,
    ): Result<SpotifyPaging<SpotifyArtist>> =
        runCatching {
            SpotifyGqlExecutor.authenticatedGet(
                "me/top/artists?time_range=$timeRange&limit=$limit&offset=$offset",
                SpotifyPaging.serializer(SpotifyArtist.serializer()),
                failFastOn429 = true,
            )
        }

    suspend fun savedAlbums(
        limit: Int = 50,
        offset: Int = 0,
    ): Result<SpotifyPaging<SpotifySavedAlbum>> =
        runCatching {
            val vars =
                buildJsonObject {
                    putJsonArray("filters") { add(j("Albums")) }
                    put("order", (null as String?)?.toJsonPrimitiveOrNull() ?: JsonNull)
                    put("textFilter", j(""))
                    putJsonArray("features") {}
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
                    ?: throw SpotifyException(500, "Invalid libraryV3 response")

            val totalCount = libraryData.int("totalCount") ?: 0
            val pagingInfo = libraryData.obj("pagingInfo")

            val albums =
                libraryData.arr("items")?.mapNotNull { itemElem ->
                    val wrapper = itemElem.jsonObject()?.obj("item") ?: return@mapNotNull null
                    val typeName = wrapper.str("__typename") ?: ""
                    if (!typeName.contains("Album", ignoreCase = true)) return@mapNotNull null
                    val data = wrapper.obj("data") ?: return@mapNotNull null

                    val albumUri = wrapper.str("_uri") ?: data.str("uri") ?: return@mapNotNull null
                    val albumId = albumUri.substringAfterLast(":")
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

                    val artists =
                        data.obj("artists")?.arr("items")?.mapNotNull { artistElem ->
                            val artistData = artistElem.jsonObject()?.obj("profile") ?: return@mapNotNull null
                            val artistUri = artistElem.jsonObject()?.str("uri") ?: return@mapNotNull null
                            val artistId = artistUri.substringAfterLast(":")
                            val artistName = artistData.str("name") ?: ""
                            val artistImages = artistData
                                .obj("visuals")
                                ?.obj("avatarImage")
                                ?.arr("sources")
                                ?.let { SpotifyParsers.parseGqlImages(it) }
                                ?: emptyList()
                            SpotifyArtist(
                                id = artistId,
                                uri = artistUri,
                                name = artistName,
                                images = artistImages,
                            )
                        } ?: emptyList()

                    val isPublic = data.bool("public") ?: false
                    val description = data.str("description") ?: ""
                    val releaseDate = data.str("releaseDate") ?: ""
                    val releaseDatePrecision = data.str("releaseDatePrecision") ?: "day"
                    val totalTracks = data.int("totalTracks") ?: 0
                    val albumType = data.str("albumType") ?: "album"

                    SpotifySavedAlbum(
                        addedAt = "",
                        album = SpotifyAlbum(
                            id = albumId,
                            uri = albumUri,
                            name = name,
                            artists = artists,
                            images = images,
                            externalUrls = emptyMap(),
                            releaseDate = releaseDate,
                            releaseDatePrecision = releaseDatePrecision,
                            totalTracks = totalTracks,
                            albumType = albumType,
                        )
                    )
                } ?: emptyList()

            SpotifyPaging(
                items = albums,
                total = totalCount,
                limit = pagingInfo?.int("limit") ?: limit,
                offset = pagingInfo?.int("offset") ?: offset,
            )
        }
}