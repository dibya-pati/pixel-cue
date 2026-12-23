package com.pixelcue.app.ui

import android.app.Activity
import android.app.SearchManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.MediaStore
import android.service.quicksettings.TileService
import android.widget.Toast
import com.pixelcue.app.amazon.AmazonMusicLauncher
import com.pixelcue.app.data.PreferencesManager
import com.pixelcue.app.data.TrackRepository
import com.pixelcue.app.parser.NowPlayingParser
import com.pixelcue.app.service.CompanionNotificationHelper
import com.pixelcue.app.service.PlayLatestTileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Lightweight zero-UI trampoline activity that handles notification taps,
 * Quick Settings tile launches, Share Sheet text, and media search intents.
 */
class AmazonPlayTrampolineActivity : Activity() {

    private val activityJob = SupervisorJob()
    private val activityScope = CoroutineScope(activityJob + Dispatchers.Main.immediate)
    private var intentHandled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activityScope.launch {
            try {
                handleIncomingIntent(intent)
            } finally {
                intentHandled = true
                if (!isFinishing && !isDestroyed) {
                    finish()
                    @Suppress("DEPRECATION")
                    overridePendingTransition(0, 0)
                }
            }
        }
    }

    override fun onDestroy() {
        if (intentHandled) {
            activityJob.cancel()
        }
        super.onDestroy()
    }

    private suspend fun handleIncomingIntent(incoming: Intent?) {
        val intent = incoming ?: return
        val appContext = applicationContext
        val settings = PreferencesManager.getInstance(appContext).currentSettings
        val repository = TrackRepository.getInstance(appContext)

        when (intent.action) {
            ACTION_PLAY_TRACK, ACTION_SEARCH_TRACK -> {
                val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
                if (settings.autoDismissNotificationOnPlay && notificationId > 0) {
                    CompanionNotificationHelper.dismissTrackNotification(appContext, notificationId)
                }

                val trackId = intent.getLongExtra(EXTRA_TRACK_ID, 0L)
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().trim()
                val artist = intent.getStringExtra(EXTRA_ARTIST).orEmpty().trim()
                if (title.isBlank() && artist.isBlank()) return

                val extraTrackAsin = intent.getStringExtra(EXTRA_TRACK_ASIN)
                    ?.takeIf { it.isNotBlank() }
                    ?: if (trackId > 0L) repository.getTrackById(trackId)?.amazonTrackAsin else null

                if (trackId > 0L) {
                    repository.markTrackPlayed(trackId)
                }

                if (intent.action == ACTION_SEARCH_TRACK) {
                    AmazonMusicLauncher.openSearchInAmazonMusic(
                        context = this,
                        title = title,
                        artist = artist,
                        fromBackgroundOrTrampoline = true
                    )
                } else {
                    AmazonMusicLauncher.playTrack(
                        context = this,
                        title = title,
                        artist = artist,
                        mode = settings.playbackMode,
                        trackAsin = extraTrackAsin,
                        trackId = trackId,
                        fromBackgroundOrTrampoline = true
                    )
                }
            }

            Intent.ACTION_SEND -> {
                val rawShared = intent.getStringExtra(Intent.EXTRA_TEXT)
                    ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
                val tracks = NowPlayingParser.parseBatchSharedTracks(rawShared)
                if (tracks.isEmpty()) {
                    Toast.makeText(
                        appContext,
                        "Couldn't parse song details from shared text",
                        Toast.LENGTH_SHORT
                    ).show()
                    return
                }

                if (tracks.size == 1) {
                    val parsed = tracks.first()
                    val track = repository.recordManualOrSharedTrack(
                        title = parsed.title,
                        artist = parsed.artist,
                        sourcePackage = "pixel_share"
                    )
                    repository.markTrackPlayed(track.id)
                    refreshQuickSettingsTile()

                    val launchResult = AmazonMusicLauncher.playTrack(
                        context = this,
                        title = track.title,
                        artist = track.artist,
                        mode = settings.playbackMode,
                        trackAsin = track.amazonTrackAsin,
                        trackId = track.id,
                        fromBackgroundOrTrampoline = true
                    )

                    val message = if (launchResult != AmazonMusicLauncher.LaunchResult.FAILED) {
                        "Playing '${track.title}' on Amazon Music"
                    } else {
                        "Couldn't launch Amazon Music"
                    }
                    Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
                } else {
                    tracks.asReversed().forEach { parsed ->
                        repository.recordManualOrSharedTrack(
                            title = parsed.title,
                            artist = parsed.artist,
                            sourcePackage = "pixel_history_import"
                        )
                    }
                    refreshQuickSettingsTile()
                    Toast.makeText(
                        appContext,
                        "Imported ${tracks.size} tracks into PixelCue",
                        Toast.LENGTH_SHORT
                    ).show()
                    startActivity(
                        Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        }
                    )
                }
            }

            Intent.ACTION_WEB_SEARCH -> {
                val rawQuery = intent.getStringExtra(SearchManager.QUERY)?.trim()
                val parsed = NowPlayingParser.parseSharedText(rawQuery) ?: return
                if (parsed.title.isBlank() && parsed.artist.isBlank()) return

                val track = repository.recordManualOrSharedTrack(
                    title = parsed.title,
                    artist = parsed.artist,
                    sourcePackage = "pixel_web_search"
                )
                repository.markTrackPlayed(track.id)
                refreshQuickSettingsTile()

                AmazonMusicLauncher.playTrack(
                    context = this,
                    title = track.title,
                    artist = track.artist,
                    mode = settings.playbackMode,
                    trackAsin = track.amazonTrackAsin,
                    trackId = track.id,
                    fromBackgroundOrTrampoline = true
                )
            }

            MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH,
            MediaStore.INTENT_ACTION_MEDIA_SEARCH -> {
                val mediaTitle = intent.getStringExtra(MediaStore.EXTRA_MEDIA_TITLE)?.trim().orEmpty()
                val mediaArtist = intent.getStringExtra(MediaStore.EXTRA_MEDIA_ARTIST)?.trim().orEmpty()
                val rawQuery = intent.getStringExtra(SearchManager.QUERY)?.trim()

                val (resolvedTitle, resolvedArtist) = if (mediaTitle.isNotBlank()) {
                    mediaTitle to mediaArtist
                } else {
                    val parsed = NowPlayingParser.parseSharedText(rawQuery) ?: return
                    parsed.title to parsed.artist
                }

                if (resolvedTitle.isBlank() && resolvedArtist.isBlank()) return

                val track = repository.recordManualOrSharedTrack(
                    title = resolvedTitle,
                    artist = resolvedArtist,
                    sourcePackage = "media_search"
                )
                repository.markTrackPlayed(track.id)
                refreshQuickSettingsTile()

                AmazonMusicLauncher.playTrack(
                    context = this,
                    title = track.title,
                    artist = track.artist,
                    mode = settings.playbackMode,
                    trackAsin = track.amazonTrackAsin,
                    trackId = track.id,
                    fromBackgroundOrTrampoline = true
                )
            }
        }
    }

    private fun refreshQuickSettingsTile() {
        runCatching {
            TileService.requestListeningState(
                applicationContext,
                ComponentName(applicationContext, PlayLatestTileService::class.java)
            )
        }
    }

    companion object {
        const val ACTION_PLAY_TRACK = "com.pixelcue.app.action.PLAY_TRACK"
        const val ACTION_SEARCH_TRACK = "com.pixelcue.app.action.SEARCH_TRACK"
        const val EXTRA_TRACK_ID = "extra_track_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_ARTIST = "extra_artist"
        const val EXTRA_TRACK_ASIN = "extra_track_asin"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
