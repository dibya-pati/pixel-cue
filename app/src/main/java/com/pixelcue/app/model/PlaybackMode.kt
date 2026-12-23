package com.pixelcue.app.model

enum class PlaybackMode(val label: String, val description: String) {
    AUTO_PLAY(
        label = "Instant Auto-Play",
        description = "Starts playback directly via Amazon Music's MediaSession or resolved track ASIN deep link, falling back to search."
    ),
    IN_APP_SEARCH(
        label = "Amazon Music Search",
        description = "Opens exact track search results inside the Amazon Music app."
    )
}
