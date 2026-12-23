package com.pixelcue.app.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.service.quicksettings.TileService
import androidx.core.app.NotificationManagerCompat
import com.pixelcue.app.data.MetadataEnricher
import com.pixelcue.app.data.PreferencesManager
import com.pixelcue.app.data.TrackRepository
import com.pixelcue.app.parser.NowPlayingParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Listens for Pixel Now Playing notifications, records newly detected tracks,
 * refreshes the Quick Settings tile, and posts the silent companion notification.
 */
class NowPlayingListenerService : NotificationListenerService() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(serviceJob + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        val packageName = posted.packageName ?: return
        val notification = posted.notification ?: return
        val extras = notification.extras ?: return

        val channelId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notification.channelId
        } else {
            null
        }

        val titleExtra = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val textExtra = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val subTextExtra = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()

        val parsed = NowPlayingParser.parseNotification(
            packageName = packageName,
            channelId = channelId,
            titleExtra = titleExtra,
            textExtra = textExtra,
            subTextExtra = subTextExtra
        ) ?: return

        serviceScope.launch {
            val appContext = applicationContext
            val repository = TrackRepository.getInstance(appContext)
            val recorded = repository.recordDetectedTrack(
                title = parsed.title,
                artist = parsed.artist,
                sourcePackage = packageName
            ) ?: return@launch

            runCatching {
                TileService.requestListeningState(
                    appContext,
                    ComponentName(appContext, PlayLatestTileService::class.java)
                )
            }

            val settings = PreferencesManager.getInstance(appContext).currentSettings
            if (settings.postActionNotification) {
                val artworkBitmap = if (settings.enrichArtwork && !recorded.artworkUrl.isNullOrBlank()) {
                    runCatching { MetadataEnricher.loadArtworkBitmap(recorded.artworkUrl) }.getOrNull()
                } else {
                    null
                }
                CompanionNotificationHelper.postTrackNotification(
                    context = appContext,
                    track = recorded,
                    artworkBitmap = artworkBitmap
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
    }

    companion object {
        fun isNotificationAccessGranted(context: Context): Boolean {
            if (NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)) {
                return true
            }
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false

            return enabledListeners.split(':').any { flat ->
                ComponentName.unflattenFromString(flat)?.packageName == context.packageName
            }
        }
    }
}
