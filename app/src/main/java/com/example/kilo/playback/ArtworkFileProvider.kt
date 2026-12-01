package com.example.kilo.playback

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.File
import java.io.FileNotFoundException

/**
 * ArtworkFileProvider - ContentProvider for serving artwork to Bluetooth/AVRCP and Android Auto.
 *
 * Features:
 * - Serves cached artwork via content:// URIs for MediaMetadataCompat integration
 * - Supports METADATA_KEY_ALBUM_ART_URI for Bluetooth/AVRCP display
 * - Android Auto CarAppService compatible
 * - Thread-safe caching with atomic write operations
 *
 * Usage:
 *   val uri = ArtworkFileProvider.getArtworkUri(context, videoId)
 *   val metadata = MediaMetadataCompat.Builder()
 *       .setMetadata(MediaMetadataCompat.METADATA_KEY_ALBUM_ART_URI, uri)
 *       .build()
 */
class ArtworkFileProvider : ContentProvider() {

    companion object {
        private const val TAG = "ArtworkFileProvider"
        private const val AUTHORITY = "com.example.kilo.artworkprovider"
        private const val PATH_ARTWORK = "artwork"

        private val uriMatcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(AUTHORITY, PATH_ARTWORK + "/#", 1) // Single artwork by ID
            addURI(AUTHORITY, PATH_ARTWORK + "/*", 2) // Artwork by path pattern
            addURI(AUTHORITY, PATH_ARTWORK + "/url/*", 3) // Artwork from URL
        }

        /**
         * Generate a content:// URI for artwork that can be used with MediaMetadataCompat.
         * @param context Application context
         * @param artworkId Unique identifier for the artwork (e.g., videoId or trackId)
         * @return content:// URI that can be passed to MediaMetadataCompat
         */
        fun getArtworkUri(context: Context, artworkId: String): Uri {
            return Uri.parse("content://$AUTHORITY/$PATH_ARTWORK/$artworkId")
        }

        /**
         * Generate a content:// URI for artwork from a URL (caches locally first).
         * @param context Application context
         * @param artworkUrl HTTP URL of the artwork
         * @return content:// URI that can be passed to MediaMetadataCompat
         */
        fun getArtworkUriForUrl(context: Context, artworkUrl: String): Uri {
            val cacheKey = artworkUrl.hashCode().toString(16)
            return Uri.parse("content://$AUTHORITY/$PATH_ARTWORK/url/$cacheKey")
        }

        /**
         * Check if API level supports MediaMetadata album art URI.
         * Requires API 21+ (Android 5.0) for Bluetooth/AVRCP artwork display.
         */
        fun supportsAlbumArtUri(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP
    }

    private var artworkCacheDir: File? = null

    override fun onCreate(): Boolean {
        artworkCacheDir = File(context?.cacheDir ?: return false, "artwork_cache")
        artworkCacheDir?.mkdirs()
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        val match = uriMatcher.match(uri)
        return when (match) {
            1 -> {
                // Single artwork by ID
                val artworkId = uri.lastPathSegment
                val file = artworkCacheDir?.let { File(it, "$artworkId.jpg") }
                if (file?.exists() == true) {
                    val cursor = MatrixCursor(arrayOf("_id", "_data", "_size", "mime_type"))
                    cursor.addRow(arrayOf(artworkId, file.absolutePath, file.length(), "image/jpeg"))
                    cursor
                } else {
                    null
                }
            }
            2 -> {
                // Artwork by path pattern
                val file = artworkCacheDir?.let { File(it, "${uri.lastPathSegment}.jpg") }
                if (file?.exists() == true) {
                    val cursor = MatrixCursor(arrayOf("_id", "_data", "_size", "mime_type"))
                    cursor.addRow(arrayOf(uri.lastPathSegment, file.absolutePath, file.length(), "image/jpeg"))
                    cursor
                } else null
            }
            3 -> {
                // Artwork from URL
                val pathSegments = uri.pathSegments
                if (pathSegments.size >= 4 && pathSegments[2] == "url") {
                    val cacheKey = pathSegments[3]
                    val file = artworkCacheDir?.let { File(it, "${cacheKey}_url.jpg") }
                    if (file?.exists() == true) {
                        val cursor = MatrixCursor(arrayOf("_id", "_data", "_size", "mime_type"))
                        cursor.addRow(arrayOf(cacheKey, file.absolutePath, file.length(), "image/jpeg"))
                        cursor
                    } else null
                } else null
            }
            else -> null
        }
    }

    override fun getType(uri: Uri): String? {
        return when (uriMatcher.match(uri)) {
            1, 2, 3 -> "image/jpeg"
            else -> null
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val match = uriMatcher.match(uri)
        val file = when (match) {
            1 -> {
                val artworkId = uri.lastPathSegment
                artworkCacheDir?.let { File(it, "$artworkId.jpg") }
            }
            2 -> {
                artworkCacheDir?.let { File(it, "${uri.lastPathSegment}.jpg") }
            }
            3 -> {
                val pathSegments = uri.pathSegments
                if (pathSegments.size >= 4 && pathSegments[2] == "url") {
                    val cacheKey = pathSegments[3]
                    artworkCacheDir?.let { File(it, "${cacheKey}_url.jpg") }
                } else null
            }
            else -> null
        }

        return file?.let {
            if (it.exists()) {
                ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_ONLY)
            } else {
                throw FileNotFoundException("Artwork not cached: ${uri.toString()}")
            }
        } ?: throw FileNotFoundException("Artwork not found: ${uri.toString()}")
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        return null
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        return 0
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
        return 0
    }

    /**
     * Cache artwork from a URL for serving via content:// URI
     * Call this when artwork is downloaded/fetched
     */
    fun cacheArtwork(artworkId: String, bitmap: android.graphics.Bitmap): Boolean {
        val file = artworkCacheDir?.let { File(it, "$artworkId.jpg") } ?: return false
        val tmpFile = File(file.parentFile, "${file.name}.part-${System.nanoTime()}")
        return try {
            val outputStream = java.io.FileOutputStream(tmpFile)
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, outputStream)
            outputStream.flush()
            outputStream.close()
            // Atomic rename
            if (tmpFile.renameTo(file)) true else false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to cache artwork $artworkId", e)
            runCatching { tmpFile.delete() }
            false
        }
    }

    /**
     * Cache artwork from a URL for serving via content:// URI
     */
    fun cacheArtworkFromUrl(artworkUrl: String, bitmap: android.graphics.Bitmap): Boolean {
        val cacheKey = artworkUrl.hashCode().toString(16)
        val file = artworkCacheDir?.let { File(it, "${cacheKey}_url.jpg") } ?: return false
        val tmpFile = File(file.parentFile, "${file.name}.part-${System.nanoTime()}")
        return try {
            val outputStream = java.io.FileOutputStream(tmpFile)
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, outputStream)
            outputStream.flush()
            outputStream.close()
            // Atomic rename
            if (tmpFile.renameTo(file)) true else false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to cache artwork from URL $artworkUrl", e)
            runCatching { tmpFile.delete() }
            false
        }
    }

    /**
     * Check if artwork is cached
     */
    fun isArtworkCached(artworkId: String): Boolean {
        return artworkCacheDir?.let { File(it, "$artworkId.jpg").exists() } == true
    }

    /**
     * Check if artwork from URL is cached
     */
    fun isArtworkCachedFromUrl(artworkUrl: String): Boolean {
        val cacheKey = artworkUrl.hashCode().toString(16)
        return artworkCacheDir?.let { File(it, "${cacheKey}_url.jpg").exists() } == true
    }

    /**
     * Get cached artwork file
     */
    fun getCachedArtworkFile(artworkId: String): File? {
        val file = artworkCacheDir?.let { File(it, "$artworkId.jpg") }
        return file.takeIf { it?.exists() == true }
    }

    /**
     * Get cached artwork file from URL
     */
    fun getCachedArtworkFileFromUrl(artworkUrl: String): File? {
        val cacheKey = artworkUrl.hashCode().toString(16)
        val file = artworkCacheDir?.let { File(it, "${cacheKey}_url.jpg") }
        return file.takeIf { it?.exists() == true }
    }
}