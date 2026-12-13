package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.media3.common.DeviceInfo
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.example.R
import com.example.media.CastDiscoveryState
import com.example.media.SafeCastRouteButton
import com.example.cache.DownloadSnapshot
import com.example.data.local.LocalVideoEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.RepeatModeOption
import com.example.data.model.SearchScope
import com.example.data.model.SleepTimerOption
import com.example.data.model.SubtitleStyleConfig
import com.example.data.model.ThemeMode
import com.example.data.model.TrailerCategory
import com.example.data.model.VideoItem
import com.example.ui.player.CastDeviceSheet
import com.example.ui.player.HowToConnectTvDialog
import com.example.ui.player.OpenStreamUrlDialog
import com.example.ui.player.PlayerUiState
import com.example.ui.player.SpeedAndSleepSheet
import com.example.ui.player.SubtitleSettingsSheet
import com.example.ui.player.TrailerFeedState
import com.example.ui.player.VideoPlayerScreen
import com.example.ui.player.YouTubePlayerController
import com.example.ui.player.formatDurationMs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScaffold(
    player: Player?,
    youtubeController: YouTubePlayerController,
    youtubeStartMs: Long,
    deviceInfo: DeviceInfo?,
    uiState: PlayerUiState,
    isOnline: Boolean,
    trailerFeed: TrailerFeedState,
    themeMode: ThemeMode,
    subtitleStyle: SubtitleStyleConfig,
    localVideos: List<LocalVideoEntity>,
    queue: List<VideoItem>,
    watchHistory: List<WatchHistoryEntity>,
    recentSearches: List<String>,
    castDiscoveryState: CastDiscoveryState,
    downloads: Map<String, DownloadSnapshot>,
    totalCacheBytes: Long,
    autoPlayNext: Boolean,
    repeatMode: RepeatModeOption,
    onSelectTrailerCategory: (TrailerCategory) -> Unit,
    onSelectSearchScope: (SearchScope) -> Unit,
    onTrailerSearchQueryChange: (String) -> Unit,
    onTrailerSearchSubmit: () -> Unit,
    onSelectSuggestionOrRecent: (String) -> Unit,
    onRemoveRecentSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onRefreshTrailers: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onPlayFallbackVideo: () -> Unit,
    onStartCastDiscovery: () -> Unit,
    onStopCastDiscovery: () -> Unit,
    onConnectCastRoute: (String) -> Unit,
    onDisconnectCastRoute: () -> Unit,
    onOpenSystemCastSettings: () -> Unit,
    onPlayVideo: (VideoItem, Long?) -> Unit,
    onOpenCustomUrl: (String, String) -> Unit,
    onPickLocalVideo: () -> Unit,
    onBrowseDeviceFiles: () -> Unit,
    onPlayLocalVideo: (LocalVideoEntity, Long?) -> Unit,
    onAddLocalEntityToQueue: (LocalVideoEntity) -> Unit,
    onRemoveLocalVideo: (String) -> Unit,
    onClearLocalVideos: () -> Unit,
    onAddLocalToQueue: () -> Unit,
    onLoadSubtitleFile: () -> Unit,
    onClearExternalSubtitle: () -> Unit,
    onSelectTrack: (com.example.ui.player.TrackOptionUi) -> Unit,
    onDisableEmbeddedText: () -> Unit,
    onUpdateSubtitleStyle: (SubtitleStyleConfig) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onAddToQueue: (VideoItem) -> Unit,
    onRemoveFromQueue: (String) -> Unit,
    onClearQueue: () -> Unit,
    onToggleAutoPlayNext: (Boolean) -> Unit,
    onCycleRepeatMode: () -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    onRemoveCache: (String) -> Unit,
    onClearAllCache: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onCollapsePlayer: () -> Unit,
    onExpandPlayer: () -> Unit,
    onCloseMiniPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onStartTemp2x: () -> Unit,
    onStopTemp2x: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleLandscape: () -> Unit,
    onEnterPip: (IntRect?) -> Unit,
    onAdjustBrightness: (Float) -> Unit,
    onAdjustVolume: (Float) -> Unit,
    onSetVolumeExact: (Float) -> Unit,
    onToggleCastPreview: (Boolean) -> Unit,
    onPlayNext: () -> Unit,
    onPlayPrev: () -> Unit,
    onRetry: () -> Unit,
    onAcceptResume: () -> Unit,
    onDismissResume: () -> Unit,
    onYouTubeReady: () -> Unit,
    onYouTubeStateChanged: (Boolean, Boolean, Boolean) -> Unit,
    onYouTubeProgress: (Long, Long) -> Unit,
    onYouTubeError: (String) -> Unit,
    onContactSupport: (String) -> Unit
) {
    var showWelcome by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    var activeInfoDoc by remember { mutableStateOf<InfoDocType?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showOpenUrlDialog by remember { mutableStateOf(false) }
    var showTvGuideDialog by remember { mutableStateOf(false) }
    var showCastDeviceSheet by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showSpeedSleepSheet by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(uiState.isPlayerExpanded) {
        if (uiState.isPlayerExpanded && showWelcome) {
            showWelcome = false
        }
    }

    androidx.activity.compose.BackHandler(
        enabled = !showWelcome && selectedTab != 0 && !uiState.isPlayerExpanded && !uiState.isInPipMode && activeInfoDoc == null
    ) {
        selectedTab = 0
    }

    val navItems = listOf(
        Triple("Online", Icons.Rounded.Public, "nav_online"),
        Triple("Offline", Icons.Rounded.OfflinePin, "nav_offline"),
        Triple("Queue", Icons.AutoMirrored.Rounded.QueueMusic, "nav_queue"),
        Triple("Settings", Icons.Rounded.Settings, "nav_settings")
    )

    if (showWelcome) {
        WelcomeScreen(
            themeMode = themeMode,
            pauseAutoAdvance = activeInfoDoc != null,
            onToggleTheme = {
                val next = if (themeMode == ThemeMode.LIGHT) ThemeMode.DARK else ThemeMode.LIGHT
                onSelectThemeMode(next)
            },
            onOpenDoc = { activeInfoDoc = it },
            onContinue = { showWelcome = false }
        )
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!uiState.isInPipMode) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavRail = maxWidth >= 600.dp

                    Row(modifier = Modifier.fillMaxSize()) {
                        if (useNavRail) {
                            NavigationRail(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .statusBarsPadding()
                                    .navigationBarsPadding(),
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                Spacer(Modifier.height(12.dp))
                                navItems.forEachIndexed { idx, (label, icon, tag) ->
                                    NavigationRailItem(
                                        selected = selectedTab == idx,
                                        onClick = { selectedTab = idx },
                                        icon = { Icon(icon, contentDescription = label) },
                                        label = { Text(label) },
                                        modifier = Modifier.testTag(tag)
                                    )
                                }
                            }
                        }

                        Scaffold(
                            modifier = Modifier.weight(1f),
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            topBar = {
                                TopAppBar(
                                    title = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Image(
                                                painter = painterResource(id = R.drawable.yv_brand_logo),
                                                contentDescription = "Video Player-YV",
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(RoundedCornerShape(9.dp))
                                            )
                                            Column {
                                                Text(
                                                    "Video Player-YV",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    "Online & Offline Player",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    },
                                    actions = {
                                        SafeCastRouteButton(
                                            isCasting = uiState.isCastingRemote,
                                            onFallbackClick = { showCastDeviceSheet = true },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("topbar_cast_button")
                                        )
                                        IconButton(
                                            onClick = { showTvGuideDialog = true },
                                            modifier = Modifier.testTag("topbar_tv_help_button")
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.HelpOutline,
                                                contentDescription = "How to connect TV"
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val next = if (themeMode == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
                                                onSelectThemeMode(next)
                                            },
                                            modifier = Modifier.testTag("topbar_theme_toggle")
                                        ) {
                                            Icon(
                                                imageVector = if (themeMode == ThemeMode.DARK) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                                contentDescription = "Toggle theme"
                                            )
                                        }
                                    },
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    )
                                )
                            },
                            bottomBar = {
                                Column {
                                    // Persistent Mini-Player when video is active & minimized
                                    AnimatedVisibility(
                                        visible = uiState.currentVideo != null && !uiState.isPlayerExpanded,
                                        enter = slideInVertically { it },
                                        exit = slideOutVertically { it }
                                    ) {
                                        MiniPlayerBar(
                                            uiState = uiState,
                                            onExpand = onExpandPlayer,
                                            onTogglePlayPause = onTogglePlayPause,
                                            onClose = onCloseMiniPlayer
                                        )
                                    }

                                    if (!useNavRail) {
                                        NavigationBar(
                                            containerColor = MaterialTheme.colorScheme.surface
                                        ) {
                                            navItems.forEachIndexed { idx, (label, icon, tag) ->
                                                NavigationBarItem(
                                                    selected = selectedTab == idx,
                                                    onClick = { selectedTab = idx },
                                                    icon = { Icon(icon, contentDescription = label) },
                                                    label = { Text(label) },
                                                    modifier = Modifier.testTag(tag)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                when (selectedTab) {
                                    0 -> LibraryScreen(
                                        isOnline = isOnline,
                                        trailerFeed = trailerFeed,
                                        watchHistory = watchHistory,
                                        recentSearches = recentSearches,
                                        currentPlayingUrl = uiState.currentVideo?.url,
                                        onSelectCategory = onSelectTrailerCategory,
                                        onSelectSearchScope = onSelectSearchScope,
                                        onSearchQueryChange = onTrailerSearchQueryChange,
                                        onSearchSubmit = onTrailerSearchSubmit,
                                        onSelectSuggestionOrRecent = onSelectSuggestionOrRecent,
                                        onRemoveRecentSearch = onRemoveRecentSearch,
                                        onClearRecentSearches = onClearRecentSearches,
                                        onRefreshTrailers = onRefreshTrailers,
                                        onPlayVideo = onPlayVideo,
                                        onPlayUrl = { url -> onOpenCustomUrl(url, "") },
                                        onAddToQueue = onAddToQueue,
                                        onOpenExternalUrl = onOpenExternalUrl,
                                        onOpenUrlDialog = { showOpenUrlDialog = true },
                                        onOpenTvGuide = { showTvGuideDialog = true },
                                        onSwitchToOfflineTab = { selectedTab = 1 }
                                    )
                                    1 -> OfflineScreen(
                                        localVideos = localVideos,
                                        watchHistory = watchHistory,
                                        downloads = downloads,
                                        totalCacheBytes = totalCacheBytes,
                                        currentPlayingUrl = uiState.currentVideo?.url,
                                        onPickLocalVideo = onPickLocalVideo,
                                        onBrowseDeviceFiles = onBrowseDeviceFiles,
                                        onPlayLocalVideo = onPlayLocalVideo,
                                        onAddLocalEntityToQueue = onAddLocalEntityToQueue,
                                        onRemoveLocalVideo = onRemoveLocalVideo,
                                        onClearLocalVideos = onClearLocalVideos,
                                        onPlayVideo = onPlayVideo,
                                        onRemoveOfflineCache = onRemoveCache,
                                        onClearAllOfflineCache = onClearAllCache
                                    )
                                    2 -> QueueAndOfflineScreen(
                                        queue = queue,
                                        watchHistory = watchHistory,
                                        currentPlayingUrl = uiState.currentVideo?.url,
                                        autoPlayNext = autoPlayNext,
                                        repeatMode = repeatMode,
                                        onToggleAutoPlayNext = onToggleAutoPlayNext,
                                        onCycleRepeatMode = onCycleRepeatMode,
                                        onPlayVideo = onPlayVideo,
                                        onRemoveFromQueue = onRemoveFromQueue,
                                        onClearQueue = onClearQueue,
                                        onAddLocalToQueue = onAddLocalToQueue,
                                        onDeleteHistoryItem = onDeleteHistoryItem,
                                        onClearHistory = onClearHistory
                                    )
                                    else -> SettingsScreen(
                                        themeMode = themeMode,
                                        subtitleStyle = subtitleStyle,
                                        totalCacheBytes = totalCacheBytes,
                                        onSelectThemeMode = onSelectThemeMode,
                                        onOpenSubtitleSettings = { showSubtitleSheet = true },
                                        onOpenTvGuide = { showTvGuideDialog = true },
                                        onOpenInfoDoc = { activeInfoDoc = it },
                                        onClearOfflineCache = onClearAllCache
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Full-Screen / PiP Video Player Overlay
            if (uiState.isPlayerExpanded || uiState.isInPipMode) {
                VideoPlayerScreen(
                    player = player,
                    youtubeController = youtubeController,
                    youtubeStartMs = youtubeStartMs,
                    uiState = uiState,
                    subtitleStyle = subtitleStyle,
                    onCollapse = onCollapsePlayer,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekBy = onSeekBy,
                    onSeekTo = onSeekTo,
                    onStartTemp2x = onStartTemp2x,
                    onStopTemp2x = onStopTemp2x,
                    onCycleAspectRatio = onCycleAspectRatio,
                    onToggleLock = onToggleLock,
                    onToggleLandscape = onToggleLandscape,
                    onEnterPip = onEnterPip,
                    onAdjustBrightness = onAdjustBrightness,
                    onAdjustVolume = onAdjustVolume,
                    onSetVolumeExact = onSetVolumeExact,
                    onOpenSubtitles = { showSubtitleSheet = true },
                    onOpenSpeedSleep = { showSpeedSleepSheet = true },
                    onOpenCastSheet = { showCastDeviceSheet = true },
                    onOpenCastHelp = { showTvGuideDialog = true },
                    onToggleCastPreview = onToggleCastPreview,
                    onPlayNext = onPlayNext,
                    onPlayPrev = onPlayPrev,
                    onRetry = onRetry,
                    onAcceptResume = onAcceptResume,
                    onDismissResume = onDismissResume,
                    onToggleSubtitlesEnabled = {
                        onUpdateSubtitleStyle(subtitleStyle.copy(enabled = !subtitleStyle.enabled))
                    },
                    onYouTubeReady = onYouTubeReady,
                    onYouTubeStateChanged = onYouTubeStateChanged,
                    onYouTubeProgress = onYouTubeProgress,
                    onYouTubeError = onYouTubeError
                )
            }
        }
    }

    // Dialogs & Bottom Sheets
    activeInfoDoc?.let { doc ->
        LegalAndHelpSheet(
            initialDoc = doc,
            onOpenTvGuide = {
                showWelcome = false
                showTvGuideDialog = true
            },
            onContactSupport = onContactSupport,
            onDismiss = { activeInfoDoc = null }
        )
    }

    if (showOpenUrlDialog) {
        OpenStreamUrlDialog(
            onPlayUrl = onOpenCustomUrl,
            onDismiss = { showOpenUrlDialog = false }
        )
    }

    if (showTvGuideDialog) {
        HowToConnectTvDialog(
            onOpenRemotePreview = {
                onPlayFallbackVideo()
            },
            onDismiss = { showTvGuideDialog = false }
        )
    }

    if (showSubtitleSheet) {
        SubtitleSettingsSheet(
            subtitleStyle = subtitleStyle,
            externalSubtitleName = uiState.externalSubtitleName,
            externalSubtitleCount = uiState.externalSubtitleCount,
            embeddedTextTracks = uiState.embeddedTextTracks,
            embeddedAudioTracks = uiState.embeddedAudioTracks,
            onLoadSubtitleFile = onLoadSubtitleFile,
            onClearExternalSubtitle = onClearExternalSubtitle,
            onSelectTrack = onSelectTrack,
            onDisableEmbeddedText = onDisableEmbeddedText,
            onUpdateStyle = onUpdateSubtitleStyle,
            onDismiss = { showSubtitleSheet = false }
        )
    }

    if (showSpeedSleepSheet) {
        SpeedAndSleepSheet(
            currentSpeed = uiState.playbackSpeed,
            sleepTimerOption = uiState.sleepTimerOption,
            sleepRemainingSeconds = uiState.sleepRemainingSeconds,
            onSelectSpeed = onSelectSpeed,
            onSelectSleepTimer = onSelectSleepTimer,
            onDismiss = { showSpeedSleepSheet = false }
        )
    }

    if (showCastDeviceSheet) {
        CastDeviceSheet(
            discoveryState = castDiscoveryState,
            currentVideo = uiState.currentVideo,
            isCastingRemote = uiState.isCastingRemote,
            activeCastName = uiState.castDeviceName,
            onStartDiscovery = onStartCastDiscovery,
            onStopDiscovery = onStopCastDiscovery,
            onConnectRoute = onConnectCastRoute,
            onDisconnect = onDisconnectCastRoute,
            onOpenRemotePreview = onPlayFallbackVideo,
            onOpenSystemCastSettings = onOpenSystemCastSettings,
            onOpenExternalUrl = onOpenExternalUrl,
            onOpenSetupGuide = { showTvGuideDialog = true },
            onDismiss = { showCastDeviceSheet = false }
        )
    }
}

@Composable
private fun MiniPlayerBar(
    uiState: PlayerUiState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onClose: () -> Unit
) {
    val video = uiState.currentVideo ?: return
    val progress = if (uiState.durationMs > 0L) {
        (uiState.currentPositionMs.toFloat() / uiState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onExpand)
            .testTag("mini_player_bar")
    ) {
        Column {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(2.5.dp),
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 56.dp, height = 36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    if (video.artworkUrl.isNotBlank()) {
                        AsyncImage(
                            model = video.artworkUrl,
                            contentDescription = video.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatDurationMs(uiState.currentPositionMs)} • ${if (uiState.isCastingRemote) "Casting to TV" else video.category}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.testTag("mini_player_play_pause")
                ) {
                    Icon(
                        imageVector = if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (uiState.isPlaying) "Pause" else "Play"
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("mini_player_close")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close mini player")
                }
            }
        }
    }
}
