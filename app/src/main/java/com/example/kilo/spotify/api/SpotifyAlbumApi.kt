package com.example.kilo.spotify.api

import com.example.kilo.spotify.SpotifyException
import com.example.kilo.spotify.SpotifyGraphqlClient
import com.example.kilo.spotify.parser.SpotifyParsers
import com.example.kilo.spotify.arr
import com.example.kilo.spotify.bool
import com.example.kilo.spotify.int
import com.example.kilo.spotify.jsonObject
import com.example.kilo.spotify.models.*
import com.example.kilo.spotify.obj
import com.example.kilo.spotify.str
import com.example.kilo.spotify.j
import com.example.kilo.spotify.toJsonPrimitive
import com.example.kilo.spotify.toKotlinxJsonObject
import com.example.kilo.spotify.toOrgJsonObject
import kotlinx.serialization.json.buildJsonObject
import org.json.JSONObject

class SpotifyAlbumApi(private val graphqlClient: SpotifyGraphqlClient) {
    suspend fun album(albumId: String): Result<SpotifyAlbum> =
        runCatching {
            val vars =
                buildJsonObject {
                    put("uri", j("spotify:album:$albumId"))
                }

            val response =
                graphqlClient.graphqlPost(
                    operationName = "getAlbum",
                    variables = vars.toOrgJsonObject(),
                )

            parseAlbum(response.toKotlinxJsonObject(), albumId)
        }

    private fun parseAlbum(response: kotlinx.serialization.json.JsonObject, albumId: String): SpotifyAlbum {
        val albumData = response.obj("data")?.obj("albumUnion")
            ?: throw SpotifyException(500, "Invalid getAlbum response")

        val data = albumData.obj("data") ?: throw SpotifyException(500, "Invalid album data")
        val uri = albumData.str("uri") ?: "spotify:album:$albumId"
        val name = data.obj("profile")?.str("name") ?: data.str("name") ?: ""
        val releaseDate = data.str("date") ?: ""
        val totalTracks = data.obj("tracksV2")?.int("totalCount") ?: 0

        val images =
            data
                .obj("visuals")
                ?.obj("avatarImage")
                ?.arr("sources")
                ?.let { SpotifyParsers.parseGqlImages(it) }
                ?: emptyList()

        val artistData = data.obj("artists")?.arr("items")?.firstOrNull()?.jsonObject()
        val artistName = artistData?.obj("profile")?.str("name") ?: artistData?.str("name") ?: ""
        val artistId = artistData?.str("uri")?.substringAfterLast(":") ?: ""
        val artists = if (artistId.isNotBlank()) listOf(SpotifyArtist(id = artistId, uri = "spotify:artist:$artistId", name = artistName, images = emptyList())) else emptyList()

        val tracks =
            data.obj("tracksV2")?.obj("items")?.arr("items")?.mapNotNull { item ->
                val trackWrapper = item.jsonObject().obj("track") ?: return@mapNotNull null
                val trackData = trackWrapper.obj("data") ?: return@mapNotNull null
                val wrapperUri = trackWrapper.str("_uri") ?: trackWrapper.str("uri")
                val track = SpotifyParsers.parseGqlTrack(trackData, uriOverride = wrapperUri)
                if (track.id.isBlank() || track.name.isBlank()) return@mapNotNull null
                val discNumber = trackWrapper.int("discNumber") ?: 1
                val trackNumber = trackWrapper.int("trackNumber") ?: 0
                track.copy(discNumber = discNumber, trackNumber = trackNumber)
            } ?: emptyList()

        return SpotifyAlbum(
            id = albumId,
            name = name,
            images = images,
            uri = uri,
            artists = artists,
            releaseDate = releaseDate,
            totalTracks = totalTracks,
            tracks = tracks,
        )
    }
}