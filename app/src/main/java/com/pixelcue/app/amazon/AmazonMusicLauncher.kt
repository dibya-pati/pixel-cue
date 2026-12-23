package com.pixelcue.app.amazon

import android.app.Activity
import android.app.ActivityOptions
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import com.pixelcue.app.data.TrackRepository
import com.pixelcue.app.model.PlaybackMode
import com.pixelcue.app.service.NowPlayingListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Resolves and launches Amazon Music playback or search intents with graceful fallbacks.
 */
object AmazonMusicLauncher {

    const val AMAZON_MUSIC_PACKAGE = "com.amazon.mp3"
    private const val COLD_START_POLL_INTERVAL_MS = 250L
    private const val COLD_START_POLL_TIMEOUT_MS = 6000L

    private val launcherScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var coldStartPollJob: Job? = null

    enum class LaunchResult {
        LAUNCHED_MEDIA_SESSION_PLAY,
        LAUNCHED_ASIN_DEEPLINK_PLAY,
        LAUNCHED_APP_SEARCH,
        LAUNCHED_WEB_FALLBACK,
        FAILED
    }

    fun isAmazonMusicInstalled(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                AMAZON_MUSIC_PACKAGE,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(AMAZON_MUSIC_PACKAGE, 0)
        }
    }.isSuccess

    internal fun buildVoiceSearchExtras(title: String, artist: String): Pair<String, Bundle> {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        return if (cleanArtist.isNotBlank()) {
            val query = "$cleanTitle $cleanArtist".trim()
            val extras = Bundle().apply {
                putString(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/audio")
                putString(MediaStore.EXTRA_MEDIA_TITLE, cleanTitle)
                putString(MediaStore.EXTRA_MEDIA_ARTIST, cleanArtist)
                putString(SearchManager.QUERY, query)
            }
            query to extras
        } else {
            cleanTitle to Bundle()
        }
    }

    suspend fun playTrack(
        context: Context,
        title: String,
        artist: String,
        mode: PlaybackMode,
        trackAsin: String? = null,
        trackId: Long = 0L,
        fromBackgroundOrTrampoline: Boolean = false
    ): LaunchResult {
        val rawTitle = title.trim()
        val rawArtist = artist.trim()
        if (rawTitle.isBlank() && rawArtist.isBlank()) return LaunchResult.FAILED

        val cleanTitle = rawTitle.ifBlank { rawArtist }
        val cleanArtist = if (rawTitle.isBlank()) "" else rawArtist

        if (mode == PlaybackMode.IN_APP_SEARCH) {
            return openSearchInAmazonMusic(
                context = context,
                title = cleanTitle,
                artist = cleanArtist,
                fromBackgroundOrTrampoline = fromBackgroundOrTrampoline
            )
        }

        if (mode == PlaybackMode.AUTO_PLAY && isAmazonMusicInstalled(context)) {
            // Path 1: MediaController.playFromSearch via NotificationListener privilege
            if (NowPlayingListenerService.isNotificationAccessGranted(context)) {
                val mediaSessionManager = context.getSystemService(MediaSessionManager::class.java)
                val listenerComponent = ComponentName(context, NowPlayingListenerService::class.java)
                val sessionsResult = runCatching {
                    mediaSessionManager?.getActiveSessions(listenerComponent)
                }

                if (mediaSessionManager != null && sessionsResult.isSuccess) {
                    val controller = sessionsResult.getOrNull()?.firstOrNull {
                        it.packageName == AMAZON_MUSIC_PACKAGE
                    }
                    val (voiceQuery, voiceExtras) = buildVoiceSearchExtras(cleanTitle, cleanArtist)

                    if (controller != null) {
                        coldStartPollJob?.cancel()
                        controller.transportControls.playFromSearch(voiceQuery, voiceExtras)
                        openAmazonMusicForeground(context, controller, fromBackgroundOrTrampoline)
                        return LaunchResult.LAUNCHED_MEDIA_SESSION_PLAY
                    }

                    val launchIntent = context.packageManager
                        .getLaunchIntentForPackage(AMAZON_MUSIC_PACKAGE)
                        ?.apply { applyLaunchFlags(context, fromBackgroundOrTrampoline) }
                    if (launchIntent != null) {
                        val started = runCatching { context.startActivity(launchIntent) }.isSuccess
                        if (started) {
                            startColdStartSessionPolling(
                                mediaSessionManager = mediaSessionManager,
                                listenerComponent = listenerComponent,
                                voiceQuery = voiceQuery,
                                voiceExtras = voiceExtras
                            )
                            return LaunchResult.LAUNCHED_MEDIA_SESSION_PLAY
                        }
                    }
                }
            }

            // Path 2: Exact Track ASIN ?do=playfull deep link
            val preResolvedAsin = trackAsin?.takeIf { it.isNotBlank() }
            val resolved = if (preResolvedAsin == null) {
                AmazonAsinResolver.resolve(cleanTitle, cleanArtist, timeoutMs = 3500L)
            } else {
                null
            }
            if (resolved != null && trackId > 0L) {
                TrackRepository.getInstance(context).updateTrackAsins(
                    trackId = trackId,
                    trackAsin = resolved.trackAsin,
                    albumAsin = resolved.albumAsin
                )
            }

            val finalTrackAsin = preResolvedAsin ?: resolved?.trackAsin
            if (!finalTrackAsin.isNullOrBlank()) {
                val deepLinkUri = Uri.parse(
                    "https://music.amazon.com/tracks/$finalTrackAsin?do=playfull"
                )
                val deepLinkIntent = Intent(Intent.ACTION_VIEW, deepLinkUri).apply {
                    setPackage(AMAZON_MUSIC_PACKAGE)
                    applyLaunchFlags(context, fromBackgroundOrTrampoline)
                }
                val started = runCatching { context.startActivity(deepLinkIntent) }.isSuccess
                if (started) {
                    return LaunchResult.LAUNCHED_ASIN_DEEPLINK_PLAY
                }
            }
        }

        // Path 3: Fallback to Amazon Music in-app search (or web fallback)
        return openSearchInAmazonMusic(
            context = context,
            title = cleanTitle,
            artist = cleanArtist,
            fromBackgroundOrTrampoline = fromBackgroundOrTrampoline
        )
    }

    private fun startColdStartSessionPolling(
        mediaSessionManager: MediaSessionManager,
        listenerComponent: ComponentName,
        voiceQuery: String,
        voiceExtras: Bundle
    ) {
        coldStartPollJob?.cancel()
        coldStartPollJob = launcherScope.launch {
            val deadline = SystemClock.elapsedRealtime() + COLD_START_POLL_TIMEOUT_MS
            while (SystemClock.elapsedRealtime() < deadline) {
                delay(COLD_START_POLL_INTERVAL_MS)
                val activeControllers = runCatching {
                    mediaSessionManager.getActiveSessions(listenerComponent)
                }.getOrNull()
                val amazonController = activeControllers?.firstOrNull {
                    it.packageName == AMAZON_MUSIC_PACKAGE
                }
                if (amazonController != null) {
                    amazonController.transportControls.playFromSearch(voiceQuery, voiceExtras)
                    return@launch
                }
            }
        }
    }

    private fun openAmazonMusicForeground(
        context: Context,
        controller: MediaController,
        fromBackgroundOrTrampoline: Boolean
    ) {
        val sent = runCatching {
            val sessionActivity = controller.sessionActivity ?: return@runCatching false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val options = ActivityOptions.makeBasic().apply {
                    setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                }
                sessionActivity.send(context, 0, null, null, null, null, options.toBundle())
            } else {
                sessionActivity.send()
            }
            true
        }.getOrDefault(false)

        if (!sent) {
            val launchIntent = context.packageManager
                .getLaunchIntentForPackage(AMAZON_MUSIC_PACKAGE)
                ?.apply { applyLaunchFlags(context, fromBackgroundOrTrampoline) }
            if (launchIntent != null) {
                runCatching { context.startActivity(launchIntent) }
            }
        }
    }

    fun openSearchInAmazonMusic(
        context: Context,
        title: String,
        artist: String,
        fromBackgroundOrTrampoline: Boolean = false
    ): LaunchResult {
        val query = "${title.trim()} ${artist.trim()}".trim()
        if (query.isBlank()) return LaunchResult.FAILED

        val uri = Uri.parse("https://music.amazon.com/search/${Uri.encode(query)}")

        if (isAmazonMusicInstalled(context)) {
            val appSearchIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(AMAZON_MUSIC_PACKAGE)
                applyLaunchFlags(context, fromBackgroundOrTrampoline)
            }
            try {
                context.startActivity(appSearchIntent)
                return LaunchResult.LAUNCHED_APP_SEARCH
            } catch (_: ActivityNotFoundException) {
                // Fall through to browser web player
            } catch (_: SecurityException) {
                // Fall through to browser web player
            }
        }

        val webIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            applyLaunchFlags(context, fromBackgroundOrTrampoline)
        }
        return try {
            context.startActivity(webIntent)
            LaunchResult.LAUNCHED_WEB_FALLBACK
        } catch (_: ActivityNotFoundException) {
            LaunchResult.FAILED
        } catch (_: SecurityException) {
            LaunchResult.FAILED
        }
    }

    private fun Intent.applyLaunchFlags(
        context: Context,
        fromBackgroundOrTrampoline: Boolean
    ) {
        if (fromBackgroundOrTrampoline || context !is Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        } else {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
    }
}
