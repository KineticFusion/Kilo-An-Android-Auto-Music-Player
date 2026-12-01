package com.example.kilo.spotify.parser

import com.example.kilo.spotify.arr
import com.example.kilo.spotify.bool
import com.example.kilo.spotify.int
import com.example.kilo.spotify.jsonArray
import com.example.kilo.spotify.jsonObject
import com.example.kilo.spotify.mapNotNull
import com.example.kilo.spotify.models.SpotifyAlbum
import com.example.kilo.spotify.models.SpotifyArtist
import com.example.kilo.spotify.models.SpotifyImage
import com.example.kilo.spotify.models.SpotifyTrack
import com.example.kilo.spotify.obj
import com.example.kilo.spotify.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.json.JSONArray
import org.json.JSONObject
import com.example.kilo.spotify.toKotlinxJsonObject

object SpotifyParsers {
    fun parseGqlImages(sources: JsonArray?): List<SpotifyImage> =
        sources?.mapNotNull { src ->
            val url = src.jsonObject().str("url") ?: return@mapNotNull null
            val width = src.jsonObject().int("width") ?: 0
            val height = src.jsonObject().int("height") ?: 0
            SpotifyImage(url = url, width = width, height = height)
        } ?: emptyList()

    // Overload for org.json.JSONArray
    fun parseGqlImages(sources: JSONArray?): List<SpotifyImage> =
        sources?.mapNotNull { src ->
            val jsonObj = src.jsonObject() ?: return@mapNotNull null
            val url = jsonObj.str("url") ?: return@mapNotNull null
            val width = jsonObj.int("width") ?: 0
            val height = jsonObj.int("height") ?: 0
            SpotifyImage(url = url, width = width, height = height)
        } ?: emptyList()

    // Overload for org.json.JSONObject - convert and delegate
    fun parseGqlTrack(data: JSONObject, uriOverride: String? = null): SpotifyTrack =
        parseGqlTrack(data.toKotlinxJsonObject(), uriOverride)

    fun parseGqlTrack(
        data: JsonObject,
        uriOverride: String? = null,
    ): SpotifyTrack {
        val uri = uriOverride ?: data.str("uri") ?: ""
        val id = data.str("id") ?: uri.substringAfterLast(":")
        val name = data.obj("profile")?.str("name") ?: data.str("name") ?: ""

        // Parse duration from GraphQL - check all Pathfinder paths in order
        val durationMs = parseGqlDuration(data)

        val explicit = data.bool("explicit") ?: false
        val popularity = data.int("popularity") ?: 0
        val trackNumber = data.int("trackNumber") ?: 0
        val discNumber = data.int("discNumber") ?: 0
        val isPlayable = data.bool("playable") ?: true

        val artistData = data.obj("artists")?.arr("items")?.firstOrNull()
        val artist = artistData?.let {
            val artistUri = it.jsonObject().str("uri") ?: ""
            val artistId = it.jsonObject().str("id") ?: artistUri.substringAfterLast(":")
            val artistName = it.jsonObject().obj("profile")?.str("name") ?: it.jsonObject().str("name") ?: ""
            val artistImages = it.jsonObject()
                .obj("visuals")
                ?.obj("avatarImage")
                ?.arr("sources")
                ?.let { parseGqlImages(it) }
                ?: emptyList()
            SpotifyArtist(
                id = artistId,
                uri = artistUri,
                name = artistName,
                images = artistImages,
            )
        }

        val albumData = data.obj("albumOfTrack") ?: data.obj("album")
        val album = albumData?.let {
            val albumUri = it.str("uri") ?: ""
            val albumId = it.str("id") ?: albumUri.substringAfterLast(":")
            val albumName = it.obj("profile")?.str("name") ?: it.str("name") ?: ""
            // Parse cover art from album - check all Pathfinder paths in order
            val albumImages = parseGqlAlbumCoverArt(it)
            val albumArtistData = it.obj("artists")?.arr("items")?.firstOrNull()
            val albumArtist = albumArtistData?.let {
                val aUri = it.jsonObject().str("uri") ?: ""
                val aId = it.jsonObject().str("id") ?: aUri.substringAfterLast(":")
                val aName = it.jsonObject().obj("profile")?.str("name") ?: it.jsonObject().str("name") ?: ""
                val aImages = it.jsonObject()
                    .obj("visuals")
                    ?.obj("avatarImage")
                    ?.arr("sources")
                    ?.let { parseGqlImages(it) }
                    ?: emptyList()
                SpotifyArtist(
                    id = aId,
                    uri = aUri,
                    name = aName,
                    images = aImages,
                )
            }
            SpotifyAlbum(
                id = albumId,
                uri = albumUri,
                name = albumName,
                artists = albumArtist?.let { listOf(it) } ?: emptyList(),
                images = albumImages,
            )
        }

        // Parse track-level images as fallback
        val images = data
            .obj("visuals")
            ?.obj("avatarImage")
            ?.arr("sources")
            ?.let { parseGqlImages(it) }
            ?: emptyList()

        return SpotifyTrack(
            id = id,
            uri = uri,
            name = name,
            artists = artist?.let { listOf(it) } ?: emptyList(),
            album = album,
            durationMs = durationMs,
            explicit = explicit,
            popularity = popularity,
            images = images,
            isPlayable = isPlayable,
            trackNumber = trackNumber,
            discNumber = discNumber,
        )
    }

    /**
     * Parse duration from GraphQL track data.
     * Checks all Pathfinder paths in order:
     * 1. duration.totalMilliseconds
     * 2. trackDuration.totalMilliseconds
     * 3. duration_ms / durationMs (fallback)
     */
    private fun parseGqlDuration(data: JsonObject): Long {
        // 1. duration.totalMilliseconds
        data.obj("duration")?.let {
            val ms = it.int("totalMilliseconds")
            if (ms != null && ms > 0) return ms.toLong()
        }
        // 2. trackDuration.totalMilliseconds
        data.obj("trackDuration")?.let {
            val ms = it.int("totalMilliseconds")
            if (ms != null && ms > 0) return ms.toLong()
        }
        // 3. duration_ms / durationMs (fallback - REST style)
        return data.int("durationMs")?.toLong()
            ?: data.int("duration_ms")?.toLong()
            ?: data.int("duration")?.let { it * 1000L }
            ?: 0L
    }

    /**
     * Parse album cover art from GraphQL album data.
     * Checks all Pathfinder paths in order:
     * 1. coverArt.sources (pick 300x300 or largest url)
     * 2. visuals.avatarImage.sources (fallback)
     * 3. images (REST fallback)
     */
    private fun parseGqlAlbumCoverArt(albumData: JsonObject): List<SpotifyImage> {
        // 1. albumOfTrack.coverArt.sources / album.coverArt.sources
        val coverArtSources = albumData.obj("coverArt")?.arr("sources")
            ?: albumData.obj("visuals")?.obj("avatarImage")?.arr("sources")

        if (coverArtSources != null) {
            val images = parseGqlImages(coverArtSources)
            if (images.isNotEmpty()) {
                // Prefer 300x300, otherwise return largest
                val preferred = images.firstOrNull { it.width == 300 && it.height == 300 }
                    ?: images.maxByOrNull { it.width * it.height }
                return if (preferred != null) listOf(preferred) else images
            }
        }

        // 3. album.images (REST fallback)
        return albumData.arr("images")?.let { parseGqlImages(it) } ?: emptyList()
    }
}