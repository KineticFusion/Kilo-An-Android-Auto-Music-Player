package com.example.kilo.spotify.api

import com.example.kilo.spotify.SpotifyException
import com.example.kilo.spotify.SpotifyGraphqlClient
import com.example.kilo.spotify.SpotifyAlbum as SpotifyAlbumEntity
import com.example.kilo.spotify.SpotifyArtist as SpotifyArtistEntity
import com.example.kilo.spotify.models.SpotifyAlbum
import com.example.kilo.spotify.models.SpotifyArtist
import com.example.kilo.spotify.parser.SpotifyParsers
import com.example.kilo.spotify.parser.SpotifyJsonParser
import com.example.kilo.spotify.arr
import com.example.kilo.spotify.bool
import com.example.kilo.spotify.int
import com.example.kilo.spotify.jsonObject
import com.example.kilo.spotify.net.RelatedArtistsResponse
import com.example.kilo.spotify.net.SpotifyGqlExecutor
import com.example.kilo.spotify.SpotifyTopTracksResponse
import com.example.kilo.spotify.models.SpotifyPaging
import com.example.kilo.spotify.SpotifyAlbumDto
import com.example.kilo.spotify.obj
import com.example.kilo.spotify.str
import com.example.kilo.spotify.j
import com.example.kilo.spotify.toJsonPrimitive
import com.example.kilo.spotify.toKotlinxJsonObject
import com.example.kilo.spotify.toOrgJsonObject
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.buildJsonObject
import org.json.JSONObject

class SpotifyArtistApi(private val graphqlClient: SpotifyGraphqlClient) {
    suspend fun artist(artistId: String): Result<SpotifyArtist> =
        runCatching {
            val vars =
                buildJsonObject {
                    put("uri", j("spotify:artist:$artistId"))
                }

            val response =
                graphqlClient.graphqlPost(
                    operationName = "queryArtistOverview",
                    variables = vars.toOrgJsonObject(),
                )

            parseArtist(response.toKotlinxJsonObject(), artistId)
        }

    private fun parseArtist(response: kotlinx.serialization.json.JsonObject, artistId: String): SpotifyArtist {
        val artistData = response.obj("data")?.obj("artistProfile")
            ?: throw SpotifyException(500, "Invalid queryArtistOverview response")

        val data: kotlinx.serialization.json.JsonObject = artistData.obj("data") ?: throw SpotifyException(500, "Invalid artist data")
        val uri = artistData.str("uri") ?: "spotify:artist:$artistId"
        val name = data.obj("profile")?.str("name") ?: data.str("name") ?: ""

        val images: List<com.example.kilo.spotify.models.SpotifyImage> =
            data
                .obj("visuals")
                ?.obj("avatarImage")
                ?.arr("sources")
                ?.let { (it as kotlinx.serialization.json.JsonArray?)?.let { SpotifyParsers.parseGqlImages(it) } }
                ?: emptyList()

        val monthlyListeners = data.int("monthlyListeners") ?: 0
        val isVerified = data.bool("verified") ?: false

        return SpotifyArtist(
            id = artistId,
            name = name,
            images = images,
            uri = uri,
            monthlyListeners = monthlyListeners,
            isVerified = isVerified,
        )
    }

    suspend fun artistDiscography(
        artistId: String,
        limit: Int = 50,
        offset: Int = 0,
    ): Result<List<SpotifyAlbum>> =
        runCatching {
            val paging: SpotifyPaging<SpotifyAlbumDto> = SpotifyGqlExecutor.authenticatedGet(
                "artists/$artistId/albums?limit=$limit&offset=$offset&include_groups=album,single,appears_on,compilation",
                SpotifyPaging.serializer(SpotifyAlbumDto.serializer()),
            )
            paging.items?.mapNotNull { dto ->
                dto?.let { SpotifyJsonParser.parseAlbumDto(it) }?.toModel()
            } ?: emptyList()
        }

    private fun SpotifyAlbumEntity.toModel(): SpotifyAlbum = SpotifyAlbum(
        id = id,
        uri = uri,
        name = name,
        artists = artists.map { it.toModel() },
        images = images.map { it.toModel() },
        externalUrls = externalUrls,
        releaseDate = releaseDate,
        releaseDatePrecision = releaseDatePrecision,
        totalTracks = totalTracks,
        albumType = albumType,
    )

    private fun SpotifyArtistEntity.toModel(): SpotifyArtist = SpotifyArtist(
        id = id,
        uri = uri,
        name = name,
        images = images.map { it.toModel() },
        externalUrls = externalUrls,
        followers = followers,
        genres = genres,
        popularity = popularity,
    )

    private fun com.example.kilo.spotify.SpotifyImage.toModel(): com.example.kilo.spotify.models.SpotifyImage =
        com.example.kilo.spotify.models.SpotifyImage(url = url, width = width, height = height)

    suspend fun artistTopTracks(
        artistId: String,
        market: String = "from_token",
    ): Result<SpotifyTopTracksResponse> =
        runCatching {
            SpotifyGqlExecutor.authenticatedGet(
                "artists/$artistId/top-tracks?market=$market",
                SpotifyTopTracksResponse.serializer(),
            )
        }

    suspend fun artistRelatedArtists(artistId: String): Result<List<SpotifyArtist>> =
        runCatching {
            val response: RelatedArtistsResponse = SpotifyGqlExecutor.authenticatedGet(
                "artists/$artistId/related-artists",
                RelatedArtistsResponse.serializer(),
            )
            response.data?.artist?.artist?.relatedArtists?.items?.mapNotNull { dto ->
                dto?.let { SpotifyJsonParser.parseArtistDto(it) }?.toModel()
            } ?: emptyList()
        }

    suspend fun relatedArtists(artistId: String): Result<RelatedArtistsResponse> =
        runCatching {
            SpotifyGqlExecutor.authenticatedGet(
                "artists/$artistId/related-artists",
                RelatedArtistsResponse.serializer(),
            )
        }
}