package com.pixelcue.app.amazon

import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class ResolvedAmazonTrack(
    val trackAsin: String,
    val albumAsin: String?,
    val canonicalTitle: String?,
    val canonicalArtist: String?,
    val album: String?,
    val artworkUrl: String?
)

data class SeedTrackMetadata(
    val seedTrackUrl: String?,
    val canonicalTitle: String?,
    val canonicalArtist: String?,
    val album: String?,
    val artworkUrl: String?
)

data class AmazonResolutionBundle(
    val metadata: SeedTrackMetadata?,
    val resolvedTrack: ResolvedAmazonTrack?
)

/**
 * Resolves a track's Amazon Music trackAsin and albumAsin via Deezer Search (with iTunes fallback)
 * chained into song.link HTML parsing, with an in-memory LRU cache.
 */
object AmazonAsinResolver {

    private const val CONNECT_TIMEOUT_MS = 2500
    private const val READ_TIMEOUT_MS = 2500
    private const val DEEZER_SEARCH_BASE = "https://api.deezer.com/search"
    private const val ITUNES_SEARCH_BASE = "https://itunes.apple.com/search"
    private const val SONG_LINK_BASE = "https://song.link/"

    private val ALBUM_TRACK_ASIN_REGEX = Regex(
        """https?://music\.amazon\.[a-z.]+/albums/([A-Z0-9]{10})\?[^"'<>\s]*trackAsin=([A-Z0-9]{10})"""
    )
    private val TRACK_ASIN_REGEX = Regex(
        """https?://music\.amazon\.[a-z.]+/tracks/([A-Z0-9]{10})"""
    )

    private val cache = object : LruCache<String, ResolvedAmazonTrack>(100) {}

    suspend fun resolve(
        title: String,
        artist: String,
        timeoutMs: Long = 3500L
    ): ResolvedAmazonTrack? {
        if (title.isBlank() && artist.isBlank()) return null
        val key = buildCacheKey(title, artist)
        cache.get(key)?.let { return it }

        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(timeoutMs) {
                resolveInternal(title, artist).resolvedTrack
            }
        }
    }

    suspend fun resolveWithMetadata(
        title: String,
        artist: String,
        timeoutMs: Long = 4500L
    ): AmazonResolutionBundle {
        if (title.isBlank() && artist.isBlank()) {
            return AmazonResolutionBundle(metadata = null, resolvedTrack = null)
        }
        val key = buildCacheKey(title, artist)
        cache.get(key)?.let { cached ->
            return AmazonResolutionBundle(
                metadata = SeedTrackMetadata(
                    seedTrackUrl = null,
                    canonicalTitle = cached.canonicalTitle,
                    canonicalArtist = cached.canonicalArtist,
                    album = cached.album,
                    artworkUrl = cached.artworkUrl
                ),
                resolvedTrack = cached
            )
        }

        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(timeoutMs) {
                resolveInternal(title, artist)
            } ?: AmazonResolutionBundle(metadata = null, resolvedTrack = null)
        }
    }

    private fun resolveInternal(title: String, artist: String): AmazonResolutionBundle {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        val query = if (cleanArtist.isBlank()) cleanTitle else "$cleanTitle $cleanArtist"
        if (query.isBlank()) return AmazonResolutionBundle(null, null)

        val deezerSeed = queryDeezer(query)
        val seed = if (deezerSeed != null && !deezerSeed.seedTrackUrl.isNullOrBlank()) {
            deezerSeed
        } else {
            queryItunes(query) ?: deezerSeed
        }

        if (seed == null) {
            return AmazonResolutionBundle(metadata = null, resolvedTrack = null)
        }

        val seedUrl = seed.seedTrackUrl
        if (seedUrl.isNullOrBlank()) {
            return AmazonResolutionBundle(metadata = seed, resolvedTrack = null)
        }

        val songLinkHtml = fetchUrlText(
            endpoint = "$SONG_LINK_BASE$seedUrl",
            userAgent = "Mozilla/5.0",
            accept = "text/html,application/xhtml+xml"
        ) ?: return AmazonResolutionBundle(metadata = seed, resolvedTrack = null)

        val asins = extractAmazonAsinsFromHtml(songLinkHtml)
            ?: return AmazonResolutionBundle(metadata = seed, resolvedTrack = null)

        val resolved = ResolvedAmazonTrack(
            trackAsin = asins.first,
            albumAsin = asins.second,
            canonicalTitle = seed.canonicalTitle,
            canonicalArtist = seed.canonicalArtist,
            album = seed.album,
            artworkUrl = seed.artworkUrl
        )
        cache.put(buildCacheKey(cleanTitle, cleanArtist), resolved)
        return AmazonResolutionBundle(metadata = seed, resolvedTrack = resolved)
    }

    private fun queryDeezer(query: String): SeedTrackMetadata? {
        return try {
            val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
            val body = fetchUrlText(
                endpoint = "$DEEZER_SEARCH_BASE?q=$encoded&limit=1",
                userAgent = "PixelCue/1.0",
                accept = "application/json"
            ) ?: return null

            val data = JSONObject(body).optJSONArray("data") ?: return null
            if (data.length() == 0) return null

            val item = data.getJSONObject(0)
            val canonicalTitle = item.optString("title").takeIf { it.isNotBlank() }
            val canonicalArtist = item.optJSONObject("artist")
                ?.optString("name")
                ?.takeIf { it.isNotBlank() }
            val albumObj = item.optJSONObject("album")
            val albumTitle = albumObj?.optString("title")?.takeIf { it.isNotBlank() }
            val artworkUrl = albumObj?.optString("cover_big")?.takeIf { it.isNotBlank() }
                ?: albumObj?.optString("cover_medium")?.takeIf { it.isNotBlank() }
            val link = item.optString("link").takeIf { it.isNotBlank() }

            SeedTrackMetadata(
                seedTrackUrl = link,
                canonicalTitle = canonicalTitle,
                canonicalArtist = canonicalArtist,
                album = albumTitle,
                artworkUrl = artworkUrl
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun queryItunes(query: String): SeedTrackMetadata? {
        return try {
            val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
            val body = fetchUrlText(
                endpoint = "$ITUNES_SEARCH_BASE?term=$encoded&entity=song&limit=1",
                userAgent = "PixelCue/1.0",
                accept = "application/json"
            ) ?: return null

            val results = JSONObject(body).optJSONArray("results") ?: return null
            if (results.length() == 0) return null

            val item = results.getJSONObject(0)
            val canonicalTitle = item.optString("trackName").takeIf { it.isNotBlank() }
            val canonicalArtist = item.optString("artistName").takeIf { it.isNotBlank() }
            val albumTitle = item.optString("collectionName").takeIf { it.isNotBlank() }
            val rawArtwork = item.optString("artworkUrl100").takeIf { it.isNotBlank() }
            val artworkUrl = rawArtwork
                ?.replace("100x100bb", "300x300bb")
                ?.replace("100x100", "300x300")
            val trackViewUrl = item.optString("trackViewUrl").takeIf { it.isNotBlank() }

            SeedTrackMetadata(
                seedTrackUrl = trackViewUrl,
                canonicalTitle = canonicalTitle,
                canonicalArtist = canonicalArtist,
                album = albumTitle,
                artworkUrl = artworkUrl
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchUrlText(
        endpoint: String,
        userAgent: String,
        accept: String
    ): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", accept)
            }
            if (connection.responseCode !in 200..299) {
                return null
            }
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    internal fun extractAmazonAsinsFromHtml(html: String): Pair<String, String?>? {
        if (html.isBlank()) return null
        val candidates = listOf(
            html,
            html.replace("\\/", "/").replace("\\u0026", "&").replace("&amp;", "&")
        )
        for (text in candidates) {
            ALBUM_TRACK_ASIN_REGEX.find(text)?.let { match ->
                val albumAsin = match.groupValues[1]
                val trackAsin = match.groupValues[2]
                return trackAsin to albumAsin
            }
        }
        for (text in candidates) {
            TRACK_ASIN_REGEX.find(text)?.let { match ->
                val trackAsin = match.groupValues[1]
                return trackAsin to null
            }
        }
        return null
    }

    private fun buildCacheKey(title: String, artist: String): String {
        return "${title.trim()}|${artist.trim()}".lowercase(Locale.ROOT)
    }
}
