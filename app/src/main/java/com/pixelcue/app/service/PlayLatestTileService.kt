package com.pixelcue.app.service

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.pixelcue.app.R
import com.pixelcue.app.data.TrackRepository
import com.pixelcue.app.ui.AmazonPlayTrampolineActivity
import com.pixelcue.app.ui.MainActivity

/**
 * Quick Settings tile that displays the latest detected song and launches it in Amazon Music.
 */
class PlayLatestTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        val latestTrack = TrackRepository.getInstance(applicationContext).getLatestTrack()

        tile.label = "Amazon Play"
        tile.icon = Icon.createWithResource(applicationContext, R.drawable.ic_tile_music)

        if (latestTrack != null) {
            tile.state = Tile.STATE_ACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "${latestTrack.title} • ${latestTrack.artist}".trimEnd(' ', '•')
            }
        } else {
            tile.state = Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "No track yet"
            }
        }

        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val appContext = applicationContext
        val repository = TrackRepository.getInstance(appContext)
        val latestTrack = repository.getLatestTrack()

        if (latestTrack != null) {
            repository.markTrackPlayed(latestTrack.id)
            val playIntent = Intent(appContext, AmazonPlayTrampolineActivity::class.java).apply {
                action = AmazonPlayTrampolineActivity.ACTION_PLAY_TRACK
                putExtra(AmazonPlayTrampolineActivity.EXTRA_TRACK_ID, latestTrack.id)
                putExtra(AmazonPlayTrampolineActivity.EXTRA_TITLE, latestTrack.title)
                putExtra(AmazonPlayTrampolineActivity.EXTRA_ARTIST, latestTrack.artist)
                latestTrack.amazonTrackAsin?.let {
                    putExtra(AmazonPlayTrampolineActivity.EXTRA_TRACK_ASIN, it)
                }
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            launchActivityAndCollapseCompat(playIntent, REQUEST_CODE_PLAY_TILE)
        } else {
            val mainIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            launchActivityAndCollapseCompat(mainIntent, REQUEST_CODE_OPEN_APP)
        }
    }

    private fun launchActivityAndCollapseCompat(intent: Intent, requestCode: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                applicationContext,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        private const val REQUEST_CODE_PLAY_TILE = 2001
        private const val REQUEST_CODE_OPEN_APP = 2002
    }
}
