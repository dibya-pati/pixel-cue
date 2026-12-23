package com.pixelcue.app.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.pixelcue.app.amazon.AmazonAsinResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class EnrichedMetadata(
    val canonicalTitle: String?,
    val canonicalArtist: String?,
    val album: String?,
    val artworkUrl: String?,
    val amazonTrackAsin: String? = null,
    val amazonAlbumAsin: String? = null
)

object MetadataEnricher {

    private const val TIMEOUT_MS = 4000

    private val artworkCache = object : LruCache<String, Bitmap>(32) {}

    suspend fun fetchMetadata(title: String, artist: String): EnrichedMetadata? {
        if (title.isBlank() && artist.isBlank()) return null

        val bundle = AmazonAsinResolver.resolveWithMetadata(title, artist)
        val resolved = bundle.resolvedTrack
        val seed = bundle.metadata

        if (resolved != null) {
            return EnrichedMetadata(
                canonicalTitle = resolved.canonicalTitle,
                canonicalArtist = resolved.canonicalArtist,
                album = resolved.album,
                artworkUrl = resolved.artworkUrl,
                amazonTrackAsin = resolved.trackAsin,
                amazonAlbumAsin = resolved.albumAsin
            )
        }

        if (seed != null) {
            return EnrichedMetadata(
                canonicalTitle = seed.canonicalTitle,
                canonicalArtist = seed.canonicalArtist,
                album = seed.album,
                artworkUrl = seed.artworkUrl
            )
        }

        return null
    }

    suspend fun loadArtworkBitmap(url: String): Bitmap? {
        if (url.isBlank()) return null
        artworkCache.get(url)?.let { return it }

        return withContext(Dispatchers.IO) {
            artworkCache.get(url)?.let { return@withContext it }
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                }
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    return@withContext null
                }
                val bitmap = connection.inputStream.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
                if (bitmap != null) {
                    artworkCache.put(url, bitmap)
                }
                bitmap
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } finally {
                connection?.disconnect()
            }
        }
    }
}
