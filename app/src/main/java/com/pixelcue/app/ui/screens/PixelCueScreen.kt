package com.pixelcue.app.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixelcue.app.model.AppSettings
import com.pixelcue.app.model.IdentifiedTrack
import com.pixelcue.app.model.PlaybackMode
import com.pixelcue.app.ui.MainUiState
import com.pixelcue.app.ui.MainViewModel
import com.pixelcue.app.ui.TrackFilterTab
import com.pixelcue.app.ui.components.ArtworkThumbnail
import com.pixelcue.app.ui.theme.AmazonCyan
import com.pixelcue.app.ui.theme.PixelCueStatusAmber
import com.pixelcue.app.ui.theme.PixelCueStatusGreen
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PixelCueScreen(viewModel: MainViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var quickPlayQuery by remember { mutableStateOf("") }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshSystemStatus()
        if (!granted) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Notification permission declined — you can still play from the app or tile.")
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.userEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Column {
                        Text(
                            text = "PixelCue",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Now Playing → Amazon Music",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showHelpDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "How It Works"
                        )
                    }
                    IconButton(
                        onClick = {
                            if (uiState.allTracks.isEmpty()) {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("No captured tracks to export yet.")
                                }
                            } else {
                                shareHistoryText(context, viewModel.exportHistoryText())
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share History"
                        )
                    }
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "status_pills") {
                SystemStatusPills(
                    uiState = uiState,
                    onOpenListenerSettings = { openNotificationListenerSettings(context) },
                    onRequestPostPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onOpenPixelHistory = {
                        if (!openPixelNowPlayingHistory(context)) {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Pixel Now Playing History isn't available on this device.")
                            }
                        }
                    }
                )
            }

            if (!uiState.isNotificationListenerEnabled) {
                item(key = "setup_card") {
                    NotificationAccessSetupCard(
                        onEnableClick = { openNotificationListenerSettings(context) }
                    )
                }
            }

            uiState.latestTrack?.let { latest ->
                item(key = "hero_latest") {
                    LatestTrackHeroCard(
                        track = latest,
                        onPlayClick = { viewModel.playTrack(context, latest) },
                        onSearchClick = { viewModel.searchTrack(context, latest) }
                    )
                }
            }

            item(key = "quick_play") {
                QuickPlayCard(
                    query = quickPlayQuery,
                    onQueryChange = { quickPlayQuery = it },
                    onPlayClick = {
                        if (viewModel.quickPlayInput(context, quickPlayQuery)) {
                            quickPlayQuery = ""
                            focusManager.clearFocus()
                        }
                    }
                )
            }

            item(key = "history_controls") {
                HistorySearchAndFilters(
                    searchQuery = uiState.searchQuery,
                    selectedTab = uiState.selectedTab,
                    totalCount = uiState.totalCount,
                    favoritesCount = uiState.favoritesCount,
                    onSearchChange = viewModel::updateSearchQuery,
                    onTabSelect = viewModel::selectTab
                )
            }

            if (uiState.filteredTracks.isEmpty()) {
                item(key = "empty_state") {
                    EmptyHistoryCard(
                        hasAnyTracks = uiState.allTracks.isNotEmpty(),
                        selectedTab = uiState.selectedTab,
                        hasSearchQuery = uiState.searchQuery.isNotBlank(),
                        onResetFilters = {
                            viewModel.updateSearchQuery("")
                            viewModel.selectTab(TrackFilterTab.ALL)
                        }
                    )
                }
            } else {
                items(
                    items = uiState.filteredTracks,
                    key = { it.id }
                ) { track ->
                    TrackHistoryRow(
                        track = track,
                        onPlay = { viewModel.playTrack(context, track) },
                        onSearch = { viewModel.searchTrack(context, track) },
                        onToggleFavorite = { viewModel.toggleFavorite(track.id) },
                        onDelete = { viewModel.deleteTrack(track.id) }
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showSettingsSheet) {
        SettingsModalBottomSheet(
            settings = uiState.settings,
            hasTracks = uiState.allTracks.isNotEmpty(),
            onDismiss = { showSettingsSheet = false },
            onPlaybackModeChange = viewModel::updatePlaybackMode,
            onPostActionNotificationChange = viewModel::updatePostActionNotification,
            onAutoDismissChange = viewModel::updateAutoDismissNotificationOnPlay,
            onEnrichArtworkChange = viewModel::updateEnrichArtwork,
            onDedupeMinutesChange = viewModel::updateDedupeWindowMinutes,
            onRequestClearHistory = { showClearConfirmDialog = true }
        )
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Clear History?") },
            text = {
                Text("This removes non-favorite tracks from your PixelCue history. Your starred favorites will be kept.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearHistory(keepFavorites = true)
                        showClearConfirmDialog = false
                    }
                ) {
                    Text("Clear History")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showHelpDialog) {
        HowItWorksDialog(onDismiss = { showHelpDialog = false })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SystemStatusPills(
    uiState: MainUiState,
    onOpenListenerSettings: () -> Unit,
    onRequestPostPermission: () -> Unit,
    onOpenPixelHistory: () -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StatusPill(
            label = if (uiState.isNotificationListenerEnabled) {
                "Pixel Listener Active"
            } else {
                "Listener Access Needed"
            },
            dotColor = if (uiState.isNotificationListenerEnabled) {
                PixelCueStatusGreen
            } else {
                PixelCueStatusAmber
            },
            onClick = if (uiState.isNotificationListenerEnabled) null else onOpenListenerSettings
        )

        StatusPill(
            label = if (uiState.isAmazonMusicInstalled) {
                "Amazon Music Ready"
            } else {
                "Web Player Fallback"
            },
            dotColor = if (uiState.isAmazonMusicInstalled) {
                PixelCueStatusGreen
            } else {
                AmazonCyan
            },
            onClick = null
        )

        AssistChip(
            onClick = onOpenPixelHistory,
            label = { Text("Pixel History") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            },
            colors = AssistChipDefaults.assistChipColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                labelColor = MaterialTheme.colorScheme.onSurface
            )
        )

        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            uiState.settings.postActionNotification &&
            !uiState.hasPostNotificationPermission
        ) {
            AssistChip(
                onClick = onRequestPostPermission,
                label = { Text("Allow Instant Play Notifications") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Notifications,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    labelColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            )
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    dotColor: Color,
    onClick: (() -> Unit)?
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = if (onClick != null) {
            Modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onClick)
        } else {
            Modifier
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun NotificationAccessSetupCard(onEnableClick: () -> Unit) {
    ElevatedCard(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Catch Pixel Now Playing Automatically",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = "Grant Notification Access so PixelCue can detect songs identified by Pixel's ambient Now Playing in the background and give you one-tap playback on Amazon Music.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
            )
            Button(
                onClick = onEnableClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text("Enable Notification Access")
            }
        }
    }
}

@Composable
private fun LatestTrackHeroCard(
    track: IdentifiedTrack,
    onPlayClick: () -> Unit,
    onSearchClick: () -> Unit
) {
    ElevatedCard(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            AmazonCyan.copy(alpha = 0.12f),
                            Color.Transparent
                        )
                    )
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LATEST NOW PLAYING",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = formatSourceLabel(track.sourcePackage),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = formatRelativeTime(track.detectedAtMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ArtworkThumbnail(
                    artworkUrl = track.artworkUrl,
                    title = track.title,
                    size = 72.dp,
                    cornerRadius = 16.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist.ifBlank { "Unknown Artist" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    track.album?.takeIf { it.isNotBlank() }?.let { albumName ->
                        Text(
                            text = albumName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onPlayClick,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play on Amazon")
                }
                FilledTonalButton(
                    onClick = onSearchClick,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Search")
                }
            }
        }
    }
}

@Composable
private fun QuickPlayCard(
    query: String,
    onQueryChange: (String) -> Unit,
    onPlayClick: () -> Unit
) {
    OutlinedCard(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Quick Play / Test Bridge",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    placeholder = {
                        Text(
                            text = "Test or play any track (e.g. Midnight City by M83)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear input"
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onPlayClick() })
                )
                FilledTonalButton(
                    onClick = onPlayClick,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text("Play")
                }
            }
        }
    }
}

@Composable
private fun HistorySearchAndFilters(
    searchQuery: String,
    selectedTab: TrackFilterTab,
    totalCount: Int,
    favoritesCount: Int,
    onSearchChange: (String) -> Unit,
    onTabSelect: (TrackFilterTab) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Captured Tracks",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedTab == TrackFilterTab.ALL,
                    onClick = { onTabSelect(TrackFilterTab.ALL) },
                    label = { Text("All ($totalCount)") }
                )
                FilterChip(
                    selected = selectedTab == TrackFilterTab.FAVORITES,
                    onClick = { onTabSelect(TrackFilterTab.FAVORITES) },
                    label = { Text("Favorites ($favoritesCount)") }
                )
            }
        }

        AnimatedVisibility(visible = totalCount > 0 || searchQuery.isNotEmpty()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                placeholder = { Text("Search song, artist, or album") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackHistoryRow(
    track: IdentifiedTrack,
    onPlay: () -> Unit,
    onSearch: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = onPlay,
                onLongClick = onSearch
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ArtworkThumbnail(
                artworkUrl = track.artworkUrl,
                title = track.title,
                size = 52.dp,
                cornerRadius = 12.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist.ifBlank { "Unknown Artist" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metaText = buildString {
                    append(formatRelativeTime(track.detectedAtMillis))
                    if (track.playCount > 0) {
                        append(" · Played ${track.playCount}×")
                    }
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (track.isFavorite) {
                            Icons.Rounded.Favorite
                        } else {
                            Icons.Rounded.FavoriteBorder
                        },
                        contentDescription = if (track.isFavorite) {
                            "Remove from favorites"
                        } else {
                            "Add to favorites"
                        },
                        tint = if (track.isFavorite) {
                            Color(0xFFFF5C8D)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                FilledTonalIconButton(
                    onClick = onPlay,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play ${track.title}"
                    )
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More options"
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Search in Amazon Music") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onSearch()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete from history") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Delete, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHistoryCard(
    hasAnyTracks: Boolean,
    selectedTab: TrackFilterTab,
    hasSearchQuery: Boolean,
    onResetFilters: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (hasAnyTracks) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (hasSearchQuery) {
                        "No tracks match your search"
                    } else if (selectedTab == TrackFilterTab.FAVORITES) {
                        "No favorite tracks yet"
                    } else {
                        "No tracks found"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (selectedTab == TrackFilterTab.FAVORITES) {
                        "Tap the heart icon on any song to pin it to Favorites."
                    } else {
                        "Try clearing your search query or switching back to All."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = onResetFilters) {
                    Text("Show All Tracks")
                }
            }
        } else {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Ready for Pixel Now Playing",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Songs arrive in PixelCue in 3 effortless ways:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CaptureWayItem(
                    number = "1",
                    title = "Automatic Background Capture",
                    description = "When Pixel's Now Playing hears music nearby, PixelCue saves it and optionally posts an instant Play notification."
                )
                CaptureWayItem(
                    number = "2",
                    title = "Share from Now Playing History",
                    description = "In Pixel's Now Playing History, tap Share → Play on Amazon Music."
                )
                CaptureWayItem(
                    number = "3",
                    title = "Quick Settings \"PixelCue Play\" Tile",
                    description = "Pull down Quick Settings and tap the PixelCue Play tile to jump straight into your latest detected track."
                )
            }
        }
    }
}

@Composable
private fun CaptureWayItem(
    number: String,
    title: String,
    description: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(26.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SettingsModalBottomSheet(
    settings: AppSettings,
    hasTracks: Boolean,
    onDismiss: () -> Unit,
    onPlaybackModeChange: (PlaybackMode) -> Unit,
    onPostActionNotificationChange: (Boolean) -> Unit,
    onAutoDismissChange: (Boolean) -> Unit,
    onEnrichArtworkChange: (Boolean) -> Unit,
    onDedupeMinutesChange: (Int) -> Unit,
    onRequestClearHistory: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dedupeOptions = listOf(1, 5, 15, 30)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "PixelCue Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Amazon Music Playback Mode",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                PlaybackMode.entries.forEach { mode ->
                    val selected = settings.playbackMode == mode
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onPlaybackModeChange(mode) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onPlaybackModeChange(mode) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            SettingsSwitchRow(
                title = "Instant \"Play on Amazon\" Notification",
                subtitle = "Post an actionable notification right when Now Playing hears a track.",
                checked = settings.postActionNotification,
                onCheckedChange = onPostActionNotificationChange
            )

            SettingsSwitchRow(
                title = "Auto-dismiss Notification on Play",
                subtitle = "Dismiss the action notification immediately after tapping Play.",
                checked = settings.autoDismissNotificationOnPlay,
                enabled = settings.postActionNotification,
                onCheckedChange = onAutoDismissChange
            )

            SettingsSwitchRow(
                title = "Auto-fetch Album Artwork",
                subtitle = "Look up cover art and album metadata for captured songs.",
                checked = settings.enrichArtwork,
                onCheckedChange = onEnrichArtworkChange
            )

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Deduplication Cooldown",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Ignore repeated detections of the same song within this window.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    dedupeOptions.forEach { minutes ->
                        FilterChip(
                            selected = settings.dedupeWindowMinutes == minutes,
                            onClick = { onDedupeMinutesChange(minutes) },
                            label = { Text("$minutes min") }
                        )
                    }
                }
            }

            HorizontalDivider()

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onRequestClearHistory()
                },
                enabled = hasTracks,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Clear History (Keep Favorites)")
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                }
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (enabled) 1f else 0.45f
                )
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun HowItWorksDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How PixelCue Works") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "PixelCue bridges Google Pixel's ambient Now Playing directly to Amazon Music.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "• Background Listener: With Notification Access enabled, PixelCue catches Now Playing identifications automatically and logs them here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "• Share Sheet Bridge: In Pixel's Now Playing History, tap Share → Play on Amazon Music to launch immediately.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "• Quick Settings Tile: Add the \"PixelCue Play\" tile to your Quick Settings shade to replay your latest detected song anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "• Playback Modes: Choose Auto Play (hands-free media search & play) or In-App Search in Settings. If Amazon Music isn't installed, PixelCue falls back to the web player.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Got it")
            }
        }
    )
}

private fun openNotificationListenerSettings(context: Context) {
    val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        context.startActivity(
            Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }
}

private fun openPixelNowPlayingHistory(context: Context): Boolean {
    val candidateIntents = listOf(
        Intent("com.google.android.apps.pixel.nowplaying.NOW_PLAYING_HISTORY"),
        Intent("com.google.intelligence.sense.NOW_PLAYING_HISTORY"),
        Intent(Intent.ACTION_VIEW, Uri.parse("now-playing://history"))
    )
    for (candidate in candidateIntents) {
        candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = try {
            context.startActivity(candidate)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
        if (launched) return true
    }
    return false
}

private fun shareHistoryText(context: Context, text: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "PixelCue Now Playing History")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share PixelCue History"))
}

private fun formatRelativeTime(timestampMillis: Long): String {
    val diffMillis = (System.currentTimeMillis() - timestampMillis).coerceAtLeast(0L)
    val seconds = diffMillis / 1_000L
    val minutes = seconds / 60L
    val hours = minutes / 60L
    val days = hours / 24L

    return when {
        seconds < 60L -> "Just now"
        minutes < 60L -> "${minutes}m ago"
        hours < 24L -> "${hours}h ago"
        days < 7L -> "${days}d ago"
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestampMillis))
    }
}

private fun formatSourceLabel(sourcePackage: String): String {
    return when {
        sourcePackage.equals("quick_play", ignoreCase = true) -> "Quick Play"
        sourcePackage.equals("manual", ignoreCase = true) -> "Manual"
        sourcePackage.equals("pixel_history_import", ignoreCase = true) -> "History Import"
        sourcePackage.equals("pixel_web_search", ignoreCase = true) -> "Pixel Search"
        sourcePackage.contains("share", ignoreCase = true) -> "Shared"
        sourcePackage.contains("tile", ignoreCase = true) -> "Quick Settings"
        sourcePackage.contains("google.android.as", ignoreCase = true) ||
            sourcePackage.contains("intelligence.sense", ignoreCase = true) ||
            sourcePackage.contains("now_playing", ignoreCase = true) ||
            sourcePackage.contains("ambient", ignoreCase = true) -> "Pixel Now Playing"
        else -> "Pixel Now Playing"
    }
}
