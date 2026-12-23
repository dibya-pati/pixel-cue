package com.pixelcue.app.data

import android.content.Context
import com.pixelcue.app.model.IdentifiedTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class TrackRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val dbHelper = TrackDatabaseHelper(appContext)
    private val preferencesManager = PreferencesManager.getInstance(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dbLock = Any()

    private val _tracksFlow = MutableStateFlow<List<IdentifiedTrack>>(emptyList())
    val tracksFlow: StateFlow<List<IdentifiedTrack>> = _tracksFlow.asStateFlow()

    init {
        refreshTracksLocked()
    }

    fun getLatestTrack(): IdentifiedTrack? {
        return synchronized(dbLock) {
            dbHelper.getLatestTrack()
        }
    }

    fun getTrackById(trackId: Long): IdentifiedTrack? {
        if (trackId <= 0L) return null
        return synchronized(dbLock) {
            dbHelper.getTrackById(trackId)
        }
    }

    suspend fun recordDetectedTrack(
        title: String,
        artist: String,
        sourcePackage: String
    ): IdentifiedTrack? {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isBlank()) return null

        val settings = preferencesManager.currentSettings
        val now = System.currentTimeMillis()
        val dedupeMinutes = settings.dedupeWindowMinutes

        val insertedTrack: IdentifiedTrack? = synchronized(dbLock) {
            if (dedupeMinutes > 0) {
                val sinceMillis = now - dedupeMinutes * 60_000L
                val isDuplicate = dbHelper.hasMatchingTrackSince(
                    normalizedTitle = cleanTitle.lowercase(),
                    normalizedArtist = cleanArtist.lowercase(),
                    sinceMillis = sinceMillis
                )
                if (isDuplicate) {
                    return@synchronized null
                }
            }

            val candidate = IdentifiedTrack(
                title = cleanTitle,
                artist = cleanArtist,
                sourcePackage = sourcePackage,
                detectedAtMillis = now
            )
            val id = dbHelper.insertTrack(candidate)
            val created = candidate.copy(id = id)
            _tracksFlow.value = dbHelper.getAllTracks()
            created
        }

        var result = insertedTrack ?: return null
        if (settings.enrichArtwork) {
            val enriched = MetadataEnricher.fetchMetadata(cleanTitle, cleanArtist)
            if (enriched != null && (
                    enriched.album != null ||
                    enriched.artworkUrl != null ||
                    enriched.amazonTrackAsin != null ||
                    enriched.amazonAlbumAsin != null
                )
            ) {
                val fillArtist = if (cleanArtist.isBlank() && !enriched.canonicalArtist.isNullOrBlank()) {
                    enriched.canonicalArtist
                } else {
                    null
                }
                val fillTitle = if (fillArtist != null && !enriched.canonicalTitle.isNullOrBlank()) {
                    enriched.canonicalTitle
                } else {
                    null
                }
                synchronized(dbLock) {
                    dbHelper.updateTrackMetadata(
                        id = result.id,
                        album = enriched.album,
                        artworkUrl = enriched.artworkUrl,
                        amazonTrackAsin = enriched.amazonTrackAsin,
                        amazonAlbumAsin = enriched.amazonAlbumAsin,
                        title = fillTitle,
                        artist = fillArtist
                    )
                    _tracksFlow.value = dbHelper.getAllTracks()
                }
                result = result.copy(
                    title = fillTitle ?: result.title,
                    artist = fillArtist ?: result.artist,
                    album = enriched.album ?: result.album,
                    artworkUrl = enriched.artworkUrl ?: result.artworkUrl,
                    amazonTrackAsin = enriched.amazonTrackAsin ?: result.amazonTrackAsin,
                    amazonAlbumAsin = enriched.amazonAlbumAsin ?: result.amazonAlbumAsin
                )
            }
        }
        return result
    }

    fun recordManualOrSharedTrack(
        title: String,
        artist: String,
        sourcePackage: String
    ): IdentifiedTrack {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        val now = System.currentTimeMillis()

        val track = synchronized(dbLock) {
            val latest = dbHelper.getLatestTrack()
            val resolved = if (
                latest != null &&
                latest.title.trim().lowercase() == cleanTitle.lowercase() &&
                latest.artist.trim().lowercase() == cleanArtist.lowercase() &&
                (now - latest.detectedAtMillis) <= MANUAL_DEDUPE_WINDOW_MS
            ) {
                dbHelper.updateDetectedAt(latest.id, now)
                latest.copy(detectedAtMillis = now)
            } else {
                val candidate = IdentifiedTrack(
                    title = cleanTitle,
                    artist = cleanArtist,
                    sourcePackage = sourcePackage,
                    detectedAtMillis = now
                )
                val id = dbHelper.insertTrack(candidate)
                candidate.copy(id = id)
            }
            _tracksFlow.value = dbHelper.getAllTracks()
            resolved
        }

        if (preferencesManager.currentSettings.enrichArtwork &&
            cleanTitle.isNotBlank() &&
            (track.artworkUrl == null || track.album == null || track.amazonTrackAsin == null)
        ) {
            scope.launch {
                val enriched = MetadataEnricher.fetchMetadata(cleanTitle, cleanArtist)
                if (enriched != null && (
                        enriched.album != null ||
                        enriched.artworkUrl != null ||
                        enriched.amazonTrackAsin != null ||
                        enriched.amazonAlbumAsin != null ||
                        (cleanArtist.isBlank() && !enriched.canonicalArtist.isNullOrBlank())
                    )
                ) {
                    val fillArtist = if (cleanArtist.isBlank() && !enriched.canonicalArtist.isNullOrBlank()) {
                        enriched.canonicalArtist
                    } else {
                        null
                    }
                    val fillTitle = if (fillArtist != null && !enriched.canonicalTitle.isNullOrBlank()) {
                        enriched.canonicalTitle
                    } else {
                        null
                    }
                    synchronized(dbLock) {
                        dbHelper.updateTrackMetadata(
                            id = track.id,
                            album = enriched.album ?: track.album,
                            artworkUrl = enriched.artworkUrl ?: track.artworkUrl,
                            amazonTrackAsin = enriched.amazonTrackAsin ?: track.amazonTrackAsin,
                            amazonAlbumAsin = enriched.amazonAlbumAsin ?: track.amazonAlbumAsin,
                            title = fillTitle,
                            artist = fillArtist
                        )
                        _tracksFlow.value = dbHelper.getAllTracks()
                    }
                }
            }
        }

        return track
    }

    fun updateTrackAsins(trackId: Long, trackAsin: String, albumAsin: String?) {
        if (trackId <= 0L || trackAsin.isBlank()) return
        synchronized(dbLock) {
            dbHelper.updateTrackAsins(trackId, trackAsin, albumAsin)
            _tracksFlow.value = dbHelper.getAllTracks()
        }
    }

    fun markTrackPlayed(trackId: Long) {
        synchronized(dbLock) {
            dbHelper.incrementPlayCount(trackId, System.currentTimeMillis())
            _tracksFlow.value = dbHelper.getAllTracks()
        }
    }

    fun toggleFavorite(trackId: Long) {
        synchronized(dbLock) {
            dbHelper.toggleFavorite(trackId)
            _tracksFlow.value = dbHelper.getAllTracks()
        }
    }

    fun deleteTrack(trackId: Long) {
        synchronized(dbLock) {
            dbHelper.deleteTrack(trackId)
            _tracksFlow.value = dbHelper.getAllTracks()
        }
    }

    fun clearAllHistory(keepFavorites: Boolean = true) {
        synchronized(dbLock) {
            dbHelper.clearHistory(keepFavorites)
            _tracksFlow.value = dbHelper.getAllTracks()
        }
    }

    private fun refreshTracksLocked() {
        synchronized(dbLock) {
            _tracksFlow.value = dbHelper.getAllTracks()
        }
    }

    companion object {
        private const val MANUAL_DEDUPE_WINDOW_MS = 60_000L

        @Volatile
        private var instance: TrackRepository? = null

        fun getInstance(context: Context): TrackRepository {
            return instance ?: synchronized(this) {
                instance ?: TrackRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
