package com.pixelcue.app.model

data class IdentifiedTrack(
    val id: Long = 0L,
    val title: String,
    val artist: String,
    val album: String? = null,
    val artworkUrl: String? = null,
    val amazonTrackAsin: String? = null,
    val amazonAlbumAsin: String? = null,
    val sourcePackage: String = "manual",
    val detectedAtMillis: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAtMillis: Long? = null
) {
    val searchQuery: String
        get() = if (artist.isBlank()) title.trim() else "${title.trim()} ${artist.trim()}"
}
