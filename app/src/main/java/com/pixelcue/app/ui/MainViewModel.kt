package com.pixelcue.app.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pixelcue.app.amazon.AmazonMusicLauncher
import com.pixelcue.app.data.PreferencesManager
import com.pixelcue.app.data.TrackRepository
import com.pixelcue.app.model.AppSettings
import com.pixelcue.app.model.IdentifiedTrack
import com.pixelcue.app.model.PlaybackMode
import com.pixelcue.app.parser.NowPlayingParser
import com.pixelcue.app.service.NowPlayingListenerService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class TrackFilterTab(val label: String) {
    ALL("All"),
    FAVORITES("Favorites")
}

data class SystemStatus(
    val isNotificationListenerEnabled: Boolean,
    val isAmazonMusicInstalled: Boolean,
    val hasPostNotificationPermission: Boolean
)

data class MainUiState(
    val allTracks: List<IdentifiedTrack> = emptyList(),
    val filteredTracks: List<IdentifiedTrack> = emptyList(),
    val latestTrack: IdentifiedTrack? = null,
    val totalCount: Int = 0,
    val favoritesCount: Int = 0,
    val searchQuery: String = "",
    val selectedTab: TrackFilterTab = TrackFilterTab.ALL,
    val settings: AppSettings,
    val isNotificationListenerEnabled: Boolean = false,
    val isAmazonMusicInstalled: Boolean = false,
    val hasPostNotificationPermission: Boolean = true
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val trackRepository = TrackRepository.getInstance(application)
    private val preferencesManager = PreferencesManager.getInstance(application)

    private val searchQueryFlow = MutableStateFlow("")
    private val selectedTabFlow = MutableStateFlow(TrackFilterTab.ALL)
    private val systemStatusFlow = MutableStateFlow(readSystemStatus())

    private val _userEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val userEvents: SharedFlow<String> = _userEvents.asSharedFlow()

    val uiState: StateFlow<MainUiState> = combine(
        trackRepository.tracksFlow,
        preferencesManager.settingsFlow,
        searchQueryFlow,
        selectedTabFlow,
        systemStatusFlow
    ) { tracks, settings, query, tab, systemStatus ->
        buildUiState(tracks, settings, query, tab, systemStatus)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = buildUiState(
            tracks = trackRepository.tracksFlow.value,
            settings = preferencesManager.currentSettings,
            query = searchQueryFlow.value,
            tab = selectedTabFlow.value,
            systemStatus = systemStatusFlow.value
        )
    )

    fun refreshSystemStatus() {
        systemStatusFlow.value = readSystemStatus()
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun selectTab(tab: TrackFilterTab) {
        selectedTabFlow.value = tab
    }

    fun playTrack(context: Context, track: IdentifiedTrack) {
        trackRepository.markTrackPlayed(track.id)
        viewModelScope.launch {
            val result = AmazonMusicLauncher.playTrack(
                context = context,
                title = track.title,
                artist = track.artist,
                mode = preferencesManager.currentSettings.playbackMode,
                trackAsin = track.amazonTrackAsin,
                trackId = track.id,
                fromBackgroundOrTrampoline = false
            )
            emitLaunchFeedback(result, track.title)
        }
    }

    fun searchTrack(context: Context, track: IdentifiedTrack) {
        trackRepository.markTrackPlayed(track.id)
        val result = AmazonMusicLauncher.openSearchInAmazonMusic(
            context = context,
            title = track.title,
            artist = track.artist,
            fromBackgroundOrTrampoline = false
        )
        emitLaunchFeedback(result, track.title)
    }

    fun quickPlayInput(context: Context, rawQuery: String): Boolean {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            emitEvent("Enter a song or \"Song by Artist\" to play")
            return false
        }

        val parsed = NowPlayingParser.parseSharedText(trimmed)
        val title = parsed?.title?.takeIf { it.isNotBlank() } ?: trimmed
        val artist = parsed?.artist.orEmpty()

        val savedTrack = trackRepository.recordManualOrSharedTrack(
            title = title,
            artist = artist,
            sourcePackage = "quick_play"
        )
        trackRepository.markTrackPlayed(savedTrack.id)

        viewModelScope.launch {
            val result = AmazonMusicLauncher.playTrack(
                context = context,
                title = savedTrack.title,
                artist = savedTrack.artist,
                mode = preferencesManager.currentSettings.playbackMode,
                trackAsin = savedTrack.amazonTrackAsin,
                trackId = savedTrack.id,
                fromBackgroundOrTrampoline = false
            )
            emitLaunchFeedback(result, savedTrack.title)
        }
        return true
    }

    fun toggleFavorite(trackId: Long) {
        trackRepository.toggleFavorite(trackId)
    }

    fun deleteTrack(trackId: Long) {
        trackRepository.deleteTrack(trackId)
        emitEvent("Removed track from history")
    }

    fun clearHistory(keepFavorites: Boolean = true) {
        trackRepository.clearAllHistory(keepFavorites)
        emitEvent(
            if (keepFavorites) "Cleared history (favorites kept)" else "Cleared all history"
        )
    }

    fun exportHistoryText(): String {
        val tracks = uiState.value.allTracks
        if (tracks.isEmpty()) {
            return "No PixelCue tracks captured yet."
        }
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        return buildString {
            appendLine("PixelCue — Now Playing History (${tracks.size} tracks)")
            appendLine("----------------------------------------")
            tracks.forEachIndexed { index, track ->
                val star = if (track.isFavorite) "★ " else ""
                val artistPart = if (track.artist.isNotBlank()) " — ${track.artist}" else ""
                val albumPart = track.album?.takeIf { it.isNotBlank() }?.let { " [$it]" } ?: ""
                val playedPart = if (track.playCount > 0) " • Played ${track.playCount}x" else ""
                val timestamp = dateFormat.format(Date(track.detectedAtMillis))
                appendLine("${index + 1}. $star${track.title}$artistPart$albumPart ($timestamp$playedPart)")
            }
        }.trimEnd()
    }

    fun updatePlaybackMode(mode: PlaybackMode) {
        preferencesManager.updatePlaybackMode(mode)
    }

    fun updatePostActionNotification(enabled: Boolean) {
        preferencesManager.updatePostActionNotification(enabled)
    }

    fun updateEnrichArtwork(enabled: Boolean) {
        preferencesManager.updateEnrichArtwork(enabled)
    }

    fun updateDedupeWindowMinutes(minutes: Int) {
        preferencesManager.updateDedupeWindowMinutes(minutes)
    }

    fun updateAutoDismissNotificationOnPlay(enabled: Boolean) {
        preferencesManager.updateAutoDismissNotificationOnPlay(enabled)
    }

    private fun buildUiState(
        tracks: List<IdentifiedTrack>,
        settings: AppSettings,
        query: String,
        tab: TrackFilterTab,
        systemStatus: SystemStatus
    ): MainUiState {
        val normalizedQuery = query.trim().lowercase(Locale.getDefault())
        val tabFiltered = when (tab) {
            TrackFilterTab.ALL -> tracks
            TrackFilterTab.FAVORITES -> tracks.filter { it.isFavorite }
        }
        val filtered = if (normalizedQuery.isEmpty()) {
            tabFiltered
        } else {
            tabFiltered.filter { track ->
                track.title.lowercase(Locale.getDefault()).contains(normalizedQuery) ||
                    track.artist.lowercase(Locale.getDefault()).contains(normalizedQuery) ||
                    (track.album?.lowercase(Locale.getDefault())?.contains(normalizedQuery) == true)
            }
        }

        return MainUiState(
            allTracks = tracks,
            filteredTracks = filtered,
            latestTrack = tracks.firstOrNull(),
            totalCount = tracks.size,
            favoritesCount = tracks.count { it.isFavorite },
            searchQuery = query,
            selectedTab = tab,
            settings = settings,
            isNotificationListenerEnabled = systemStatus.isNotificationListenerEnabled,
            isAmazonMusicInstalled = systemStatus.isAmazonMusicInstalled,
            hasPostNotificationPermission = systemStatus.hasPostNotificationPermission
        )
    }

    private fun readSystemStatus(): SystemStatus {
        val appContext = getApplication<Application>()
        val hasPostPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        return SystemStatus(
            isNotificationListenerEnabled = NowPlayingListenerService.isNotificationAccessGranted(appContext),
            isAmazonMusicInstalled = AmazonMusicLauncher.isAmazonMusicInstalled(appContext),
            hasPostNotificationPermission = hasPostPermission
        )
    }

    private fun emitLaunchFeedback(result: AmazonMusicLauncher.LaunchResult, title: String) {
        when (result) {
            AmazonMusicLauncher.LaunchResult.LAUNCHED_MEDIA_SESSION_PLAY -> Unit
            AmazonMusicLauncher.LaunchResult.LAUNCHED_ASIN_DEEPLINK_PLAY -> Unit
            AmazonMusicLauncher.LaunchResult.LAUNCHED_APP_SEARCH -> Unit
            AmazonMusicLauncher.LaunchResult.LAUNCHED_WEB_FALLBACK -> {
                emitEvent("Amazon Music app not found — opened web player for \"$title\"")
            }
            AmazonMusicLauncher.LaunchResult.FAILED -> {
                emitEvent("Could not launch Amazon Music for \"$title\"")
            }
        }
    }

    private fun emitEvent(message: String) {
        viewModelScope.launch {
            _userEvents.emit(message)
        }
    }
}
