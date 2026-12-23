package com.pixelcue.app.model

data class AppSettings(
    val playbackMode: PlaybackMode = PlaybackMode.AUTO_PLAY,
    val postActionNotification: Boolean = true,
    val enrichArtwork: Boolean = true,
    val dedupeWindowMinutes: Int = 5,
    val autoDismissNotificationOnPlay: Boolean = true
)
