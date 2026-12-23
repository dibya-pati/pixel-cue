package com.pixelcue.app.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.pixelcue.app.R
import com.pixelcue.app.model.IdentifiedTrack
import com.pixelcue.app.ui.AmazonPlayTrampolineActivity

/**
 * Posts silent companion notifications with direct Activity PendingIntents
 * compliant with Android 12–15 notification trampoline restrictions.
 */
object CompanionNotificationHelper {

    const val CHANNEL_ID = "pixelcue_detected_tracks"
    const val NOTIFICATION_ID = 1001

    private const val REQUEST_CODE_PLAY = 1001
    private const val REQUEST_CODE_SEARCH = 1002

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "Detected Tracks",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Quick action notification to play newly detected songs in Amazon Music"
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun postTrackNotification(
        context: Context,
        track: IdentifiedTrack,
        artworkBitmap: Bitmap? = null
    ) {
        if (!hasNotificationPermission(context)) return

        ensureChannel(context)

        val playIntent = Intent(context, AmazonPlayTrampolineActivity::class.java).apply {
            action = AmazonPlayTrampolineActivity.ACTION_PLAY_TRACK
            putExtra(AmazonPlayTrampolineActivity.EXTRA_TRACK_ID, track.id)
            putExtra(AmazonPlayTrampolineActivity.EXTRA_TITLE, track.title)
            putExtra(AmazonPlayTrampolineActivity.EXTRA_ARTIST, track.artist)
            track.amazonTrackAsin?.let {
                putExtra(AmazonPlayTrampolineActivity.EXTRA_TRACK_ASIN, it)
            }
            putExtra(AmazonPlayTrampolineActivity.EXTRA_NOTIFICATION_ID, NOTIFICATION_ID)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val searchIntent = Intent(context, AmazonPlayTrampolineActivity::class.java).apply {
            action = AmazonPlayTrampolineActivity.ACTION_SEARCH_TRACK
            putExtra(AmazonPlayTrampolineActivity.EXTRA_TRACK_ID, track.id)
            putExtra(AmazonPlayTrampolineActivity.EXTRA_TITLE, track.title)
            putExtra(AmazonPlayTrampolineActivity.EXTRA_ARTIST, track.artist)
            putExtra(AmazonPlayTrampolineActivity.EXTRA_NOTIFICATION_ID, NOTIFICATION_ID)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val playPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_PLAY,
            playIntent,
            pendingFlags
        )
        val searchPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_SEARCH,
            searchIntent,
            pendingFlags
        )

        val contentTitle = track.title.ifBlank { "Play in Amazon Music" }
        val contentText = if (track.artist.isNotBlank()) {
            "${track.artist} • Tap to play on Amazon Music"
        } else {
            "Tap to play on Amazon Music"
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_play)
            .setContentTitle(contentTitle)
            .setContentText(contentText)
            .setContentIntent(playPendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .addAction(R.drawable.ic_notification_play, "▶ Play Now", playPendingIntent)
            .addAction(R.drawable.ic_notification_play, "🔍 Search", searchPendingIntent)

        if (artworkBitmap != null) {
            builder.setLargeIcon(artworkBitmap)
        }

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
            // Permission may have been revoked concurrently
        }
    }

    fun dismissTrackNotification(context: Context, notificationId: Int = NOTIFICATION_ID) {
        if (notificationId <= 0) return
        NotificationManagerCompat.from(context).cancel(notificationId)
    }
}
