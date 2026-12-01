package com.example.kilo.spotify.api

import com.example.kilo.spotify.SpotifyException
import com.example.kilo.spotify.SpotifyGraphqlClient
import com.example.kilo.spotify.parser.SpotifyParsers
import com.example.kilo.spotify.arr
import com.example.kilo.spotify.bool
import com.example.kilo.spotify.int
import com.example.kilo.spotify.j
import com.example.kilo.spotify.jsonObject
import com.example.kilo.spotify.mapNotNull
import com.example.kilo.spotify.map
import com.example.kilo.spotify.models.*
import com.example.kilo.spotify.net.CategoriesResponse
import com.example.kilo.spotify.net.FeaturedPlaylistsResponse
import com.example.kilo.spotify.net.NewReleasesResponse
import com.example.kilo.spotify.net.SpotifyGqlExecutor
import com.example.kilo.spotify.obj
import com.example.kilo.spotify.str
import com.example.kilo.spotify.toKotlinxJsonObject
import com.example.kilo.spotify.toOrgJsonObject
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.json.JSONObject

class SpotifyFeedApi(private val graphqlClient: SpotifyGraphqlClient) {
    suspend fun home(
        sectionItemsLimit: Int = 10,
        timeZone: String = java.util.TimeZone.getDefault().id,
    ): Result<SpotifyHomeFeed> =
        runCatching {
            val vars =
                buildJsonObject {
                    put("sectionItemsLimit", j(sectionItemsLimit))
                    put("timeZone", j(timeZone))
                    putJsonObject("homeEndUserIntegration") {
                        put("type", j("WEB_PLAYER"))
                    }
                }

            val response =
                graphqlClient.graphqlPost(
                    operationName = "home",
                    variables = vars.toOrgJsonObject(),
                )

            parseHomeFeed(response)
        }

    private fun parseHomeFeed(response: JSONObject): SpotifyHomeFeed {
        val homeData = response.obj("data")?.obj("homeV3")
            ?: throw SpotifyException(500, "Invalid home response")

        val sections = homeData.arr("sections")?.mapNotNull { sectionElem ->
            val sectionData = sectionElem.jsonObject()?.obj("data") ?: return@mapNotNull null
            val sectionType = sectionData.str("__typename") ?: ""
            val title = sectionData.obj("title")?.str("text") ?: sectionData.str("title") ?: ""
            val itemsData = sectionData.obj("items") ?: return@mapNotNull null
            val items = itemsData.arr("items")?.mapNotNull { itemElem ->
                val itemData = itemElem.jsonObject()?.obj("data") ?: return@mapNotNull null
                val itemType = itemData.str("__typename") ?: ""
                parseHomeItem(itemType, itemData.toKotlinxJsonObject())
            } ?: emptyList()
            if (items.isEmpty()) return@mapNotNull null
            SpotifyHomeFeed.Section(
                type = sectionType,
                title = title,
                items = items,
            )
        } ?: emptyList()

        return SpotifyHomeFeed(sections = sections)
    }

    private fun parseHomeItem(itemType: String, data: JsonObject): SpotifyHomeFeed.Item? {
        // Use explicit extension calls to disambiguate between JsonObject and JSONObject extensions
        val dataObj = data
        return when {
            itemType.contains("Track", ignoreCase = true) -> {
                val track = SpotifyParsers.parseGqlTrack(dataObj)
                if (track.id.isBlank() || track.name.isBlank()) null
                else SpotifyHomeFeed.Item.Track(track)
            }
            itemType.contains("Album", ignoreCase = true) -> {
                val albumUri = dataObj.str("uri") ?: return null
                val albumId = albumUri.substringAfterLast(":")
                val name = dataObj.obj("profile")?.str("name") ?: dataObj.str("name") ?: return null
                val images = dataObj
                    .obj("visuals")
                    ?.obj("avatarImage")
                    ?.arr("sources")
                    ?.let { SpotifyParsers.parseGqlImages(it) }
                    ?: emptyList<SpotifyImage>()
                val artistsArray = dataObj.obj("artists")?.arr("items")
                val artistData = artistsArray?.firstOrNull()?.jsonObject()
                val artistName = artistData?.obj("profile")?.str("name") ?: artistData?.str("name") ?: ""
                val artistId = artistData?.str("uri")?.substringAfterLast(":") ?: ""
                val releaseDate = dataObj.str("date") ?: ""
                val artists = if (artistId.isNotBlank()) listOf(SpotifyArtist(id = artistId, uri = "spotify:artist:$artistId", name = artistName, images = emptyList())) else emptyList()
                SpotifyHomeFeed.Item.Album(
                    SpotifyAlbum(
                        id = albumId,
                        name = name,
                        images = images,
                        uri = albumUri,
                        artists = artists,
                        releaseDate = releaseDate,
                    )
                )
            }
            itemType.contains("Artist", ignoreCase = true) -> {
                val artistUri = dataObj.str("uri") ?: return null
                val artistId = artistUri.substringAfterLast(":")
                val name = dataObj.obj("profile")?.str("name") ?: dataObj.str("name") ?: return null
                val images = dataObj
                    .obj("visuals")
                    ?.obj("avatarImage")
                    ?.arr("sources")
                    ?.let { SpotifyParsers.parseGqlImages(it) }
                    ?: emptyList<SpotifyImage>()
                SpotifyHomeFeed.Item.Artist(
                    SpotifyArtist(
                        id = artistId,
                        name = name,
                        images = images,
                        uri = artistUri,
                    )
                )
            }
            itemType.contains("Playlist", ignoreCase = true) -> {
                val playlistUri = dataObj.str("uri") ?: return null
                val playlistId = playlistUri.substringAfterLast(":")
                val name = dataObj.obj("profile")?.str("name") ?: dataObj.str("name") ?: return null
                val images = dataObj
                    .obj("visuals")
                    ?.obj("avatarImage")
                    ?.arr("sources")
                    ?.let { SpotifyParsers.parseGqlImages(it) }
                    ?: emptyList<SpotifyImage>()
                val ownerData = dataObj.obj("ownerV2") ?: dataObj.obj("owner") ?: return null
                val ownerId = ownerData.str("uri")?.substringAfterLast(":") ?: ""
                val ownerName = ownerData.obj("profile")?.str("name") ?: ownerData.str("name") ?: ""
                val isPublic = dataObj.bool("public") ?: false
                val collaborative = dataObj.bool("collaborative") ?: false
                val description = dataObj.str("description") ?: ""
                val trackCount = dataObj.obj("tracksV2")?.int("totalCount") ?: 0
                SpotifyHomeFeed.Item.Playlist(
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
                        isFolder = false,
                    )
                )
            }
            else -> null
        }
    }

    suspend fun recommendations(
        seedTrackIds: List<String> = emptyList(),
        seedArtistIds: List<String> = emptyList(),
        seedGenres: List<String> = emptyList(),
        limit: Int = 50,
    ): Result<SpotifyRecommendations> =
        runCatching {
            var queryParams = "limit=$limit"
            if (seedTrackIds.isNotEmpty()) queryParams += "&seed_tracks=${seedTrackIds.joinToString(",")}"
            if (seedArtistIds.isNotEmpty()) queryParams += "&seed_artists=${seedArtistIds.joinToString(",")}"
            if (seedGenres.isNotEmpty()) queryParams += "&seed_genres=${seedGenres.joinToString(",")}"
            SpotifyGqlExecutor.authenticatedGet(
                "recommendations?$queryParams",
                SpotifyRecommendations.serializer(),
            )
        }

    suspend fun newReleases(
        limit: Int = 20,
        offset: Int = 0,
    ): Result<NewReleasesResponse> =
        runCatching {
            SpotifyGqlExecutor.authenticatedGet(
                "browse/new-releases?limit=$limit&offset=$offset",
                NewReleasesResponse.serializer(),
            )
        }

    suspend fun featuredPlaylists(
        limit: Int = 20,
        offset: Int = 0,
    ): Result<FeaturedPlaylistsResponse> =
        runCatching {
            SpotifyGqlExecutor.authenticatedGet(
                "browse/featured-playlists?limit=$limit&offset=$offset",
                FeaturedPlaylistsResponse.serializer(),
            )
        }

    suspend fun categories(
        limit: Int = 20,
        offset: Int = 0,
    ): Result<CategoriesResponse> =
        runCatching {
            SpotifyGqlExecutor.authenticatedGet(
                "browse/categories?limit=$limit&offset=$offset",
                CategoriesResponse.serializer(),
            )
        }
}