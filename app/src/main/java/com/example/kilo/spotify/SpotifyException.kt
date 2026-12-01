package com.example.kilo.spotify

/**
 * Spotify-specific exception with status code and retry information
 */
class SpotifyException(
    val status: Int,
    override val message: String,
    val retryAfterSec: Long = 0
) : Exception(message)