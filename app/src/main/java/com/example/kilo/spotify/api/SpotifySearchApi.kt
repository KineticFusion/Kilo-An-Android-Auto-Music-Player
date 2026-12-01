package com.example.kilo.spotify.api

import com.example.kilo.spotify.SpotifyException
import com.example.kilo.spotify.SpotifyGraphqlClient
import com.example.kilo.spotify.parser.SpotifyParsers
import com.example.kilo.spotify.arr
import com.example.kilo.spotify.bool
import com.example.kilo.spotify.int
import com.example.kilo.spotify.jsonArray
import com.example.kilo.spotify.jsonObject
import com.example.kilo.spotify.mapNotNull
import com.example.kilo.spotify.map
import com.example.kilo.spotify.filter
import com.example.kilo.spotify.firstOrNull
import com.example.kilo.spotify.jsonObject as jsonObjectExt
import com.example.kilo.spotify.models.*
import com.example.kilo.spotify.obj
import com.example.kilo.spotify.str
import com.example.kilo.spotify.net.SpotifyGqlExecutor
import kotlinx.serialization.KSerializer
import org.json.JSONObject

class SpotifySearchApi(private val graphqlClient: SpotifyGraphqlClient) {
    suspend fun search(
        query: String,
        types: List<String> = listOf("track"),
        limit: Int = 20,
        offset: Int = 0,
    ): Result<SpotifySearchResult> =
        runCatching {
            // Use GraphQL search if available, otherwise fall back to REST
            try {
                val vars = org.json.JSONObject().apply {
                    put("searchTerm", query)
                    put("limit", limit)
                    put("offset", offset)
                    // types mapping: track, artist, album, playlist
                }

                val response =
                    graphqlClient.graphqlPost(
                        operationName = "searchDesktop",
                        variables = vars,
                    )

                // Parse GraphQL search response
                parseGqlSearchResponse(response)
            } catch (e: Exception) {
                SpotifyGraphqlClient.log("W", "GQL search failed, falling back to REST: ${e.message}")
                // Fallback to REST API
                val encodedQuery = query.replace(" ", "%20")
                val typeParam = types.joinToString(",")
                SpotifyGqlExecutor.authenticatedGet(
                    "search?q=$encodedQuery&type=$typeParam&limit=$limit&offset=$offset",
                    SpotifySearchResult.serializer(),
                )
            }
        }

    private fun parseGqlSearchResponse(response: JSONObject): SpotifySearchResult {
        val searchData = response.obj("data")?.obj("searchV2")
            ?: throw SpotifyException(500, "Invalid search response")

        val tracksData = searchData.obj("tracks")?.obj("items") ?: return SpotifySearchResult()
        val artistsData = searchData.obj("artists")?.obj("items")
        val albumsData = searchData.obj("albums")?.obj("items")
        val playlistsData = searchData.obj("playlists")?.obj("items")

        val tracks = tracksData.arr("items")?.mapNotNull { item ->
            val wrapper = item.jsonObject()?.obj("item") ?: return@mapNotNull null
            val data = wrapper.obj("data") ?: return@mapNotNull null
            val typeName = wrapper.str("__typename") ?: ""
            if (!typeName.contains("Track", ignoreCase = true)) return@mapNotNull null
            val wrapperUri = wrapper.str("_uri") ?: wrapper.str("uri")
            val track = SpotifyParsers.parseGqlTrack(data, uriOverride = wrapperUri)
            if (track.id.isBlank() || track.name.isBlank()) return@mapNotNull null
            track
        } ?: emptyList()

        val artists = artistsData?.arr("items")?.mapNotNull { item ->
            val wrapper = item.jsonObject()?.obj("item") ?: return@mapNotNull null
            val data = wrapper.obj("data") ?: return@mapNotNull null
            val typeName = wrapper.str("__typename") ?: ""
            if (!typeName.contains("Artist", ignoreCase = true)) return@mapNotNull null
            val artistUri = wrapper.str("_uri") ?: data.str("uri") ?: return@mapNotNull null
            val artistId = artistUri.substringAfterLast(":")
            val name = data.obj("profile")?.str("name") ?: data.str("name") ?: return@mapNotNull null
            val images = data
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

        val albums = albumsData?.arr("items")?.mapNotNull { item ->
            val wrapper = item.jsonObject()?.obj("item") ?: return@mapNotNull null
            val data = wrapper.obj("data") ?: return@mapNotNull null
            val typeName = wrapper.str("__typename") ?: ""
            if (!typeName.contains("Album", ignoreCase = true)) return@mapNotNull null
            val albumUri = wrapper.str("_uri") ?: data.str("uri") ?: return@mapNotNull null
            val albumId = albumUri.substringAfterLast(":")
            val name = data.obj("profile")?.str("name") ?: data.str("name") ?: return@mapNotNull null
            val images = data
                .obj("visuals")
                ?.obj("avatarImage")
                ?.arr("sources")
                ?.let { SpotifyParsers.parseGqlImages(it) }
                ?: emptyList()
            val artistData = data.obj("artists")?.arr("items")?.firstOrNull()?.jsonObject()
            val artistName = artistData?.obj("profile")?.str("name") ?: artistData?.str("name") ?: ""
            val artistId = artistData?.str("uri")?.substringAfterLast(":") ?: ""
            SpotifyAlbum(
                id = albumId,
                name = name,
                images = images,
                uri = albumUri,
                artists = if (artistId.isNotBlank()) listOf(SpotifyArtist(id = artistId, uri = "spotify:artist:$artistId", name = artistName, images = emptyList())) else emptyList(),
            )
        } ?: emptyList()

        val playlists = playlistsData?.arr("items")?.mapNotNull { item ->
            val wrapper = item.jsonObject()?.obj("item") ?: return@mapNotNull null
            val data = wrapper.obj("data") ?: return@mapNotNull null
            val typeName = wrapper.str("__typename") ?: ""
            if (!typeName.contains("Playlist", ignoreCase = true)) return@mapNotNull null
            val playlistUri = wrapper.str("_uri") ?: data.str("uri") ?: return@mapNotNull null
            val playlistId = playlistUri.substringAfterLast(":")
            val name = data.obj("profile")?.str("name") ?: data.str("name") ?: return@mapNotNull null
            val images = data
                .obj("visuals")
                ?.obj("avatarImage")
                ?.arr("sources")
                ?.let { SpotifyParsers.parseGqlImages(it) }
                ?: emptyList()
            val ownerData = data.obj("ownerV2") ?: data.obj("owner") ?: return@mapNotNull null
            val ownerId = ownerData.str("uri")?.substringAfterLast(":") ?: ""
            val ownerName = ownerData.obj("profile")?.str("name") ?: ownerData.str("name") ?: ""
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
                isFolder = false,
            )
        } ?: emptyList()

        return SpotifySearchResult(
            tracks = tracks,
            artists = artists,
            albums = albums,
            playlists = playlists,
        )
    }
}