package com.example

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.IntRect
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.StreamUrlHelper
import com.example.ui.player.PlayerViewModel
import com.example.ui.player.PlayerViewModelFactory
import com.example.ui.screens.MainAppScaffold
import com.example.ui.theme.YourViewTheme

class MainActivity : ComponentActivity() {

    private val playerViewModel: PlayerViewModel by viewModels {
        PlayerViewModelFactory(application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            val themeMode by playerViewModel.themeMode.collectAsStateWithLifecycle()
            val player by playerViewModel.playerFlow.collectAsStateWithLifecycle()
            val deviceInfo by playerViewModel.deviceInfoFlow.collectAsStateWithLifecycle()
            val uiState by playerViewModel.uiState.collectAsStateWithLifecycle()
            val isOnline by playerViewModel.isOnline.collectAsStateWithLifecycle()
            val trailerFeed by playerViewModel.trailerFeed.collectAsStateWithLifecycle()
            val subtitleStyle by playerViewModel.subtitleStyle.collectAsStateWithLifecycle()
            val localVideos by playerViewModel.localVideos.collectAsStateWithLifecycle()
            val queue by playerViewModel.queue.collectAsStateWithLifecycle()
            val watchHistory by playerViewModel.watchHistory.collectAsStateWithLifecycle()
            val recentSearches by playerViewModel.recentSearches.collectAsStateWithLifecycle()
            val castDiscoveryState by playerViewModel.castDiscoveryState.collectAsStateWithLifecycle()
            val downloads by playerViewModel.downloads.collectAsStateWithLifecycle()
            val totalCacheBytes by playerViewModel.totalCacheBytes.collectAsStateWithLifecycle()
            val autoPlayNext by playerViewModel.autoPlayNext.collectAsStateWithLifecycle()
            val repeatMode by playerViewModel.repeatMode.collectAsStateWithLifecycle()

            // Zero-permission Photo Picker for local videos (Offline Mode)
            val pickLocalVideoLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickMultipleVisualMedia()
            ) { uris ->
                if (uris.isNotEmpty()) {
                    uris.forEach { uri ->
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        }
                    }
                    playerViewModel.addLocalVideosFromUris(uris, autoPlayIfSingle = true)
                }
            }

            // Storage Access Framework document picker for Downloads / SD card video files
            val browseDeviceFilesLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty()) {
                    uris.forEach { uri ->
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        }
                    }
                    playerViewModel.addLocalVideosFromUris(uris, autoPlayIfSingle = true)
                }
            }

            val addQueueVideoLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    playerViewModel.addLocalVideoToQueue(uri)
                }
            }

            // Storage Access Framework for .srt / .vtt subtitle files
            val pickSubtitleLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    playerViewModel.loadExternalSubtitleUri(uri)
                }
            }

            // Request POST_NOTIFICATIONS on Android 13+ for download/media notifications
            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { _ -> }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            // Resync playback & Cast TV timestamps cleanly upon unlocking / returning to app
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                playerViewModel.syncOnAppResume()
            }

            // Configure PiP auto-enter on Android 12+ when actively watching
            LaunchedEffect(uiState.isPlayerExpanded, uiState.isPlaying, uiState.videoWidth, uiState.videoHeight) {
                updatePipParams(
                    autoEnter = uiState.isPlayerExpanded && uiState.isPlaying,
                    width = uiState.videoWidth,
                    height = uiState.videoHeight,
                    sourceRect = null
                )
            }

            val systemDark = isSystemInDarkTheme()
            val useDarkBars = when (themeMode) {
                com.example.data.model.ThemeMode.DARK -> true
                com.example.data.model.ThemeMode.LIGHT -> false
                com.example.data.model.ThemeMode.SYSTEM -> systemDark
            }
            LaunchedEffect(useDarkBars) {
                val barStyle = if (useDarkBars) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            YourViewTheme(themeMode = themeMode) {
                MainAppScaffold(
                    player = player,
                    youtubeController = playerViewModel.youtubeController,
                    youtubeStartMs = playerViewModel.getPendingYouTubeStartMs(),
                    deviceInfo = deviceInfo,
                    uiState = uiState,
                    isOnline = isOnline,
                    trailerFeed = trailerFeed,
                    themeMode = themeMode,
                    subtitleStyle = subtitleStyle,
                    localVideos = localVideos,
                    queue = queue,
                    watchHistory = watchHistory,
                    recentSearches = recentSearches,
                    castDiscoveryState = castDiscoveryState,
                    downloads = downloads,
                    totalCacheBytes = totalCacheBytes,
                    autoPlayNext = autoPlayNext,
                    repeatMode = repeatMode,
                    onSelectTrailerCategory = { playerViewModel.selectTrailerCategory(it) },
                    onSelectSearchScope = { playerViewModel.selectSearchScope(it) },
                    onTrailerSearchQueryChange = { playerViewModel.updateTrailerSearchQuery(it) },
                    onTrailerSearchSubmit = { playerViewModel.searchYouTubeTrailers() },
                    onSelectSuggestionOrRecent = { playerViewModel.applySearchSuggestion(it) },
                    onRemoveRecentSearch = { playerViewModel.removeRecentSearch(it) },
                    onClearRecentSearches = { playerViewModel.clearRecentSearches() },
                    onRefreshTrailers = { playerViewModel.refreshTrailers() },
                    onOpenExternalUrl = { url ->
                        runCatching {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                    onPlayFallbackVideo = {
                        playerViewModel.openTvRemotePreview()
                    },
                    onStartCastDiscovery = { playerViewModel.startCastDiscovery() },
                    onStopCastDiscovery = { playerViewModel.stopCastDiscovery() },
                    onConnectCastRoute = { playerViewModel.connectCastRoute(it) },
                    onDisconnectCastRoute = { playerViewModel.disconnectCastRoute() },
                    onOpenSystemCastSettings = { playerViewModel.openSystemCastSettings() },
                    onPlayVideo = { video, resumeMs ->
                        playerViewModel.playVideo(video, expandPlayer = true, autoResumeMs = resumeMs)
                    },
                    onOpenCustomUrl = { url, title ->
                        playerViewModel.openCustomUrl(url, title)
                    },
                    onPickLocalVideo = {
                        pickLocalVideoLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    onBrowseDeviceFiles = {
                        browseDeviceFilesLauncher.launch(arrayOf("video/*"))
                    },
                    onPlayLocalVideo = { entity, resumeMs ->
                        playerViewModel.playLocalVideoEntity(entity, autoResumeMs = resumeMs)
                    },
                    onAddLocalEntityToQueue = { entity ->
                        playerViewModel.addLocalEntityToQueue(entity)
                    },
                    onRemoveLocalVideo = { url ->
                        playerViewModel.removeLocalVideo(url)
                    },
                    onClearLocalVideos = {
                        playerViewModel.clearLocalVideos()
                    },
                    onAddLocalToQueue = {
                        addQueueVideoLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    onLoadSubtitleFile = {
                        pickSubtitleLauncher.launch(arrayOf("*/*"))
                    },
                    onClearExternalSubtitle = { playerViewModel.clearExternalSubtitles() },
                    onSelectTrack = { playerViewModel.selectEmbeddedTrack(it) },
                    onDisableEmbeddedText = { playerViewModel.disableEmbeddedTextTracks() },
                    onUpdateSubtitleStyle = { playerViewModel.updateSubtitleStyle(it) },
                    onSelectSpeed = { playerViewModel.setPlaybackSpeed(it) },
                    onSelectSleepTimer = { playerViewModel.setSleepTimer(it) },
                    onAddToQueue = { playerViewModel.addToQueue(it) },
                    onRemoveFromQueue = { playerViewModel.removeFromQueue(it) },
                    onClearQueue = { playerViewModel.clearQueue() },
                    onToggleAutoPlayNext = { playerViewModel.setAutoPlayNext(it) },
                    onCycleRepeatMode = { playerViewModel.cycleRepeatMode() },
                    onDeleteHistoryItem = { playerViewModel.deleteHistoryItem(it) },
                    onClearHistory = { playerViewModel.clearWatchHistory() },
                    onRemoveCache = { playerViewModel.removeOfflineCache(it) },
                    onClearAllCache = { playerViewModel.clearAllOfflineCache() },
                    onSelectThemeMode = { playerViewModel.setThemeMode(it) },
                    onCollapsePlayer = { playerViewModel.setPlayerExpanded(false) },
                    onExpandPlayer = { playerViewModel.setPlayerExpanded(true) },
                    onCloseMiniPlayer = { playerViewModel.closeMiniPlayer() },
                    onTogglePlayPause = { playerViewModel.togglePlayPause() },
                    onSeekBy = { playerViewModel.seekBy(it) },
                    onSeekTo = { playerViewModel.seekTo(it) },
                    onStartTemp2x = { playerViewModel.startTemp2xSpeed() },
                    onStopTemp2x = { playerViewModel.stopTemp2xSpeed() },
                    onCycleAspectRatio = { playerViewModel.cycleAspectRatio() },
                    onToggleLock = { playerViewModel.toggleScreenLock() },
                    onToggleLandscape = {
                        playerViewModel.toggleLandscapeFullscreen()
                    },
                    onEnterPip = { bounds ->
                        enterPipNow(uiState.videoWidth, uiState.videoHeight, bounds)
                    },
                    onAdjustBrightness = { playerViewModel.adjustBrightness(it) },
                    onAdjustVolume = { playerViewModel.adjustVolume(it) },
                    onSetVolumeExact = { playerViewModel.setVolumeExact(it) },
                    onToggleCastPreview = { playerViewModel.toggleCastPreviewMode(it) },
                    onPlayNext = { playerViewModel.playNextInQueue() },
                    onPlayPrev = { playerViewModel.playPreviousInQueue() },
                    onRetry = { playerViewModel.retryCurrentVideo() },
                    onAcceptResume = { playerViewModel.acceptResumePrompt() },
                    onDismissResume = { playerViewModel.dismissResumePrompt() },
                    onYouTubeReady = { playerViewModel.onYouTubeReady() },
                    onYouTubeStateChanged = { isPlaying, isBuffering, isEnded ->
                        playerViewModel.onYouTubeStateChanged(isPlaying, isBuffering, isEnded)
                    },
                    onYouTubeProgress = { pos, dur ->
                        playerViewModel.onYouTubeProgress(pos, dur)
                    },
                    onYouTubeError = { msg ->
                        playerViewModel.onYouTubeError(msg)
                    },
                    onContactSupport = { email ->
                        runCatching {
                            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email"))
                                .putExtra(Intent.EXTRA_SUBJECT, "Video Player-YV Support")
                            startActivity(intent)
                        }
                    }
                )
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = playerViewModel.uiState.value
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S) {
            if (state.isPlayerExpanded && state.isPlaying) {
                enterPipNow(state.videoWidth, state.videoHeight, null)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val dataUri = intent.data ?: return
                val scheme = dataUri.scheme?.lowercase().orEmpty()
                if (scheme == "http" || scheme == "https" || scheme == "rtsp") {
                    playerViewModel.openCustomUrl(dataUri.toString(), "")
                } else {
                    playerViewModel.openLocalVideoUri(dataUri)
                }
            }
            Intent.ACTION_SEND -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
                if (StreamUrlHelper.isLikelyPlayableUrl(sharedText)) {
                    playerViewModel.openCustomUrl(sharedText, subject)
                }
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        playerViewModel.setInPipMode(isInPictureInPictureMode)
    }

    private fun enterPipNow(width: Int, height: Int, bounds: IntRect?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            runCatching {
                val params = buildPipParams(autoEnter = false, width = width, height = height, sourceRect = bounds)
                enterPictureInPictureMode(params)
            }
        }
    }

    private fun updatePipParams(autoEnter: Boolean, width: Int, height: Int, sourceRect: IntRect?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            runCatching {
                setPictureInPictureParams(buildPipParams(autoEnter, width, height, sourceRect))
            }
        }
    }

    private fun buildPipParams(
        autoEnter: Boolean,
        width: Int,
        height: Int,
        sourceRect: IntRect?
    ): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
        if (width > 0 && height > 0) {
            val ratio = (width.toFloat() / height.toFloat()).coerceIn(1f / 2.38f, 2.38f)
            val safeW = (ratio * 1000f).toInt().coerceAtLeast(100)
            builder.setAspectRatio(Rational(safeW, 1000))
        }
        if (sourceRect != null) {
            builder.setSourceRectHint(
                android.graphics.Rect(sourceRect.left, sourceRect.top, sourceRect.right, sourceRect.bottom)
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
        }
        return builder.build()
    }
}
