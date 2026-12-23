package com.pixelcue.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.pixelcue.app.model.IdentifiedTrack

class TrackDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_TRACKS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_TITLE TEXT NOT NULL,
                $COL_ARTIST TEXT NOT NULL,
                $COL_ALBUM TEXT,
                $COL_ARTWORK_URL TEXT,
                $COL_AMAZON_TRACK_ASIN TEXT,
                $COL_AMAZON_ALBUM_ASIN TEXT,
                $COL_SOURCE_PACKAGE TEXT NOT NULL,
                $COL_DETECTED_AT INTEGER NOT NULL,
                $COL_IS_FAVORITE INTEGER NOT NULL DEFAULT 0,
                $COL_PLAY_COUNT INTEGER NOT NULL DEFAULT 0,
                $COL_LAST_PLAYED_AT INTEGER
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX idx_tracks_detected_at ON $TABLE_TRACKS ($COL_DETECTED_AT DESC)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching {
                db.execSQL("ALTER TABLE $TABLE_TRACKS ADD COLUMN $COL_AMAZON_TRACK_ASIN TEXT")
            }
            runCatching {
                db.execSQL("ALTER TABLE $TABLE_TRACKS ADD COLUMN $COL_AMAZON_ALBUM_ASIN TEXT")
            }
        }
    }

    fun insertTrack(track: IdentifiedTrack): Long {
        val values = ContentValues().apply {
            put(COL_TITLE, track.title)
            put(COL_ARTIST, track.artist)
            put(COL_ALBUM, track.album)
            put(COL_ARTWORK_URL, track.artworkUrl)
            put(COL_AMAZON_TRACK_ASIN, track.amazonTrackAsin)
            put(COL_AMAZON_ALBUM_ASIN, track.amazonAlbumAsin)
            put(COL_SOURCE_PACKAGE, track.sourcePackage)
            put(COL_DETECTED_AT, track.detectedAtMillis)
            put(COL_IS_FAVORITE, if (track.isFavorite) 1 else 0)
            put(COL_PLAY_COUNT, track.playCount)
            if (track.lastPlayedAtMillis != null) {
                put(COL_LAST_PLAYED_AT, track.lastPlayedAtMillis)
            } else {
                putNull(COL_LAST_PLAYED_AT)
            }
        }
        return writableDatabase.insert(TABLE_TRACKS, null, values)
    }

    fun updateTrackMetadata(
        id: Long,
        album: String?,
        artworkUrl: String?,
        amazonTrackAsin: String? = null,
        amazonAlbumAsin: String? = null,
        title: String? = null,
        artist: String? = null
    ) {
        val values = ContentValues().apply {
            if (!title.isNullOrBlank()) put(COL_TITLE, title)
            if (!artist.isNullOrBlank()) put(COL_ARTIST, artist)
            if (!album.isNullOrBlank()) put(COL_ALBUM, album)
            if (!artworkUrl.isNullOrBlank()) put(COL_ARTWORK_URL, artworkUrl)
            if (!amazonTrackAsin.isNullOrBlank()) put(COL_AMAZON_TRACK_ASIN, amazonTrackAsin)
            if (!amazonAlbumAsin.isNullOrBlank()) put(COL_AMAZON_ALBUM_ASIN, amazonAlbumAsin)
        }
        if (values.size() == 0) return
        writableDatabase.update(
            TABLE_TRACKS,
            values,
            "$COL_ID = ?",
            arrayOf(id.toString())
        )
    }

    fun updateTrackAsins(id: Long, trackAsin: String, albumAsin: String?) {
        if (trackAsin.isBlank()) return
        val values = ContentValues().apply {
            put(COL_AMAZON_TRACK_ASIN, trackAsin)
            if (!albumAsin.isNullOrBlank()) {
                put(COL_AMAZON_ALBUM_ASIN, albumAsin)
            }
        }
        writableDatabase.update(
            TABLE_TRACKS,
            values,
            "$COL_ID = ?",
            arrayOf(id.toString())
        )
    }

    fun getTrackById(id: Long): IdentifiedTrack? {
        readableDatabase.query(
            TABLE_TRACKS,
            null,
            "$COL_ID = ?",
            arrayOf(id.toString()),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toIdentifiedTrack() else null
        }
    }

    fun updateDetectedAt(id: Long, detectedAtMillis: Long) {
        val values = ContentValues().apply {
            put(COL_DETECTED_AT, detectedAtMillis)
        }
        writableDatabase.update(
            TABLE_TRACKS,
            values,
            "$COL_ID = ?",
            arrayOf(id.toString())
        )
    }

    fun getAllTracks(): List<IdentifiedTrack> {
        val tracks = mutableListOf<IdentifiedTrack>()
        readableDatabase.query(
            TABLE_TRACKS,
            null,
            null,
            null,
            null,
            null,
            "$COL_DETECTED_AT DESC, $COL_ID DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                tracks.add(cursor.toIdentifiedTrack())
            }
        }
        return tracks
    }

    fun getLatestTrack(): IdentifiedTrack? {
        readableDatabase.query(
            TABLE_TRACKS,
            null,
            null,
            null,
            null,
            null,
            "$COL_DETECTED_AT DESC, $COL_ID DESC",
            "1"
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toIdentifiedTrack() else null
        }
    }

    fun hasMatchingTrackSince(
        normalizedTitle: String,
        normalizedArtist: String,
        sinceMillis: Long
    ): Boolean {
        readableDatabase.query(
            TABLE_TRACKS,
            arrayOf(COL_TITLE, COL_ARTIST),
            "$COL_DETECTED_AT >= ?",
            arrayOf(sinceMillis.toString()),
            null,
            null,
            "$COL_DETECTED_AT DESC"
        ).use { cursor ->
            val titleIdx = cursor.getColumnIndexOrThrow(COL_TITLE)
            val artistIdx = cursor.getColumnIndexOrThrow(COL_ARTIST)
            while (cursor.moveToNext()) {
                val existingTitle = cursor.getString(titleIdx).trim().lowercase()
                val existingArtist = cursor.getString(artistIdx).trim().lowercase()
                if (existingTitle == normalizedTitle && existingArtist == normalizedArtist) {
                    return true
                }
            }
        }
        return false
    }

    fun incrementPlayCount(id: Long, playedAtMillis: Long) {
        writableDatabase.execSQL(
            "UPDATE $TABLE_TRACKS SET $COL_PLAY_COUNT = $COL_PLAY_COUNT + 1, $COL_LAST_PLAYED_AT = ? WHERE $COL_ID = ?",
            arrayOf<Any>(playedAtMillis, id)
        )
    }

    fun toggleFavorite(id: Long) {
        writableDatabase.execSQL(
            "UPDATE $TABLE_TRACKS SET $COL_IS_FAVORITE = CASE WHEN $COL_IS_FAVORITE = 0 THEN 1 ELSE 0 END WHERE $COL_ID = ?",
            arrayOf<Any>(id)
        )
    }

    fun deleteTrack(id: Long) {
        writableDatabase.delete(
            TABLE_TRACKS,
            "$COL_ID = ?",
            arrayOf(id.toString())
        )
    }

    fun clearHistory(keepFavorites: Boolean) {
        if (keepFavorites) {
            writableDatabase.delete(TABLE_TRACKS, "$COL_IS_FAVORITE = 0", null)
        } else {
            writableDatabase.delete(TABLE_TRACKS, null, null)
        }
    }

    private fun Cursor.toIdentifiedTrack(): IdentifiedTrack {
        val lastPlayedIdx = getColumnIndexOrThrow(COL_LAST_PLAYED_AT)
        val albumIdx = getColumnIndexOrThrow(COL_ALBUM)
        val artworkIdx = getColumnIndexOrThrow(COL_ARTWORK_URL)
        val trackAsinIdx = getColumnIndex(COL_AMAZON_TRACK_ASIN)
        val albumAsinIdx = getColumnIndex(COL_AMAZON_ALBUM_ASIN)
        return IdentifiedTrack(
            id = getLong(getColumnIndexOrThrow(COL_ID)),
            title = getString(getColumnIndexOrThrow(COL_TITLE)),
            artist = getString(getColumnIndexOrThrow(COL_ARTIST)),
            album = if (isNull(albumIdx)) null else getString(albumIdx),
            artworkUrl = if (isNull(artworkIdx)) null else getString(artworkIdx),
            amazonTrackAsin = if (trackAsinIdx >= 0 && !isNull(trackAsinIdx)) getString(trackAsinIdx) else null,
            amazonAlbumAsin = if (albumAsinIdx >= 0 && !isNull(albumAsinIdx)) getString(albumAsinIdx) else null,
            sourcePackage = getString(getColumnIndexOrThrow(COL_SOURCE_PACKAGE)),
            detectedAtMillis = getLong(getColumnIndexOrThrow(COL_DETECTED_AT)),
            isFavorite = getInt(getColumnIndexOrThrow(COL_IS_FAVORITE)) != 0,
            playCount = getInt(getColumnIndexOrThrow(COL_PLAY_COUNT)),
            lastPlayedAtMillis = if (isNull(lastPlayedIdx)) null else getLong(lastPlayedIdx)
        )
    }

    companion object {
        private const val DATABASE_NAME = "pixelcue_tracks.db"
        private const val DATABASE_VERSION = 2

        private const val TABLE_TRACKS = "tracks"
        private const val COL_ID = "id"
        private const val COL_TITLE = "title"
        private const val COL_ARTIST = "artist"
        private const val COL_ALBUM = "album"
        private const val COL_ARTWORK_URL = "artwork_url"
        private const val COL_AMAZON_TRACK_ASIN = "amazon_track_asin"
        private const val COL_AMAZON_ALBUM_ASIN = "amazon_album_asin"
        private const val COL_SOURCE_PACKAGE = "source_package"
        private const val COL_DETECTED_AT = "detected_at"
        private const val COL_IS_FAVORITE = "is_favorite"
        private const val COL_PLAY_COUNT = "play_count"
        private const val COL_LAST_PLAYED_AT = "last_played_at"
    }
}
