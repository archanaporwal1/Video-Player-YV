package com.example.ui.player

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.cache.CacheHolder
import com.example.cache.DownloadSnapshot
import com.example.data.local.AppDatabase
import com.example.data.local.LocalVideoEntity
import com.example.data.local.MediaRepository
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.AspectRatioMode
import com.example.data.model.DirectStreamPresets
import com.example.data.model.RepeatModeOption
import com.example.data.model.SearchScope
import com.example.data.model.SleepTimerOption
import com.example.data.model.StreamUrlHelper
import com.example.data.model.SubtitleCue
import com.example.data.model.SubtitleStyleConfig
import com.example.data.model.ThemeMode
import com.example.data.model.TrailerCategory
import com.example.data.model.VideoItem
import com.example.data.model.extractYouTubeVideoId
import com.example.data.remote.YouTubeTrailerRepository
import com.example.media.CastDiscoveryState
import com.example.media.CastSupport
import com.example.media.PlaybackService
import com.example.media.SubtitleParser
import androidx.mediarouter.media.MediaRouter
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

data class TrailerFeedState(
    val trailers: List<VideoItem> = emptyList(),
    val selectedCategory: TrailerCategory = TrailerCategory.TRENDING,
    val searchQuery: String = "",
    val searchScope: SearchScope = SearchScope.ALL_VIDEOS,
    val suggestions: List<String> = emptyList(),
    val isLoadingSuggestions: Boolean = false,
    val isLoading: Boolean = true,
    val isSearchMode: Boolean = false,
    val errorMessage: String? = null
)

data class TrackOptionUi(
    val id: String,
    val label: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val isSelected: Boolean,
    val isTextTrack: Boolean
)

data class PlayerUiState(
    val currentVideo: VideoItem? = null,
    val isPlayerExpanded: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val videoWidth: Int = 16,
    val videoHeight: Int = 9,
    val playbackSpeed: Float = 1.0f,
    val isTemp2xActive: Boolean = false,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    val isScreenLocked: Boolean = false,
    val isLandscapeFullscreen: Boolean = false,
    val isInPipMode: Boolean = false,
    val isCastingRemote: Boolean = false,
    val castDeviceName: String = "Smart TV",
    val playbackError: String? = null,
    val resumePromptPositionMs: Long? = null,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepRemainingSeconds: Int? = null,
    val brightnessLevel: Float = 1.0f,
    val volumeLevel: Float = 0.65f,
    val externalSubtitleName: String? = null,
    val externalSubtitleCount: Int = 0,
    val activeSubtitleText: String? = null,
    val embeddedAudioTracks: List<TrackOptionUi> = emptyList(),
    val embeddedTextTracks: List<TrackOptionUi> = emptyList()
)

@OptIn(UnstableApi::class)
class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val database = AppDatabase.getInstance(appContext)
    private val repository = MediaRepository(database.mediaDao())
    private val prefsRepo = UserPreferencesRepository(appContext)
    private val trailerRepository = YouTubeTrailerRepository()

    val youtubeController = YouTubePlayerController()

    private val _trailerFeed = MutableStateFlow(TrailerFeedState())
    val trailerFeed: StateFlow<TrailerFeedState> = _trailerFeed.asStateFlow()

    private val _uiState = MutableStateFlow(
        PlayerUiState(volumeLevel = readSystemVolumeFraction())
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _playerFlow = MutableStateFlow<Player?>(null)
    val playerFlow: StateFlow<Player?> = _playerFlow.asStateFlow()

    private val _deviceInfoFlow = MutableStateFlow<DeviceInfo?>(null)
    val deviceInfoFlow: StateFlow<DeviceInfo?> = _deviceInfoFlow.asStateFlow()

    private val _themeMode = MutableStateFlow(ThemeMode.DARK)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    init {
        viewModelScope.launch {
            prefsRepo.themeMode.collect { persisted ->
                _themeMode.value = persisted
            }
        }
    }
    val autoPlayNext: StateFlow<Boolean> = prefsRepo.autoPlayNext.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )
    val repeatMode: StateFlow<RepeatModeOption> = prefsRepo.repeatMode.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), RepeatModeOption.OFF
    )
    val subtitleStyle: StateFlow<SubtitleStyleConfig> = prefsRepo.subtitleStyle.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), SubtitleStyleConfig()
    )
    val queue: StateFlow<List<VideoItem>> = repository.queue.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val watchHistory: StateFlow<List<WatchHistoryEntity>> = repository.watchHistory.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val _isOnline = MutableStateFlow(checkNetworkOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    val localVideos: StateFlow<List<LocalVideoEntity>> = repository.localVideos.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val recentSearches: StateFlow<List<String>> = prefsRepo.recentSearches.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val castDiscoveryState: StateFlow<CastDiscoveryState> = CastSupport.discoveryState
    val downloads: StateFlow<Map<String, DownloadSnapshot>> = CacheHolder.downloads
    val totalCacheBytes: StateFlow<Long> = CacheHolder.totalCacheBytes

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val wasOffline = !_isOnline.value
            _isOnline.value = true
            if (wasOffline && _trailerFeed.value.trailers.isEmpty()) {
                refreshTrailers()
            }
        }

        override fun onLost(network: Network) {
            _isOnline.value = checkNetworkOnline()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _isOnline.value = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }

    private data class PendingPlayRequest(
        val video: VideoItem,
        val expandPlayer: Boolean,
        val autoResumeMs: Long?,
        val preserveCastRemote: Boolean
    )

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var activeController: MediaController? = null
    private var externalSubtitleCues: List<SubtitleCue> = emptyList()
    private var embeddedCueText: String? = null
    private var speedBeforeTemp2x: Float = 1.0f
    private var sleepTimerJob: Job? = null
    private var positionTickerJob: Job? = null
    private var playJob: Job? = null
    private var trailerFetchJob: Job? = null
    private var searchDebounceJob: Job? = null
    private var suggestionDebounceJob: Job? = null
    private var lastHistorySaveMs: Long = 0L
    private var optimisticSeekUntilElapsedMs: Long = 0L
    private var pendingPlayRequest: PendingPlayRequest? = null
    private var activeYouTubeStartMs: Long = 0L
    private var manualCastPreview: Boolean = false

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying) saveCurrentProgressNow()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _uiState.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    playbackError = if (playbackState == Player.STATE_READY) null else it.playbackError
                )
            }
            if (playbackState == Player.STATE_READY) {
                syncPlayerSnapshot()
            } else if (playbackState == Player.STATE_ENDED) {
                handleVideoEnded()
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _uiState.update {
                    it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
                }
            }
        }

        override fun onDeviceInfoChanged(deviceInfo: DeviceInfo) {
            _deviceInfoFlow.value = deviceInfo
            val remote = (deviceInfo.playbackType == DeviceInfo.PLAYBACK_TYPE_REMOTE) || manualCastPreview
            val routeName = if (deviceInfo.playbackType == DeviceInfo.PLAYBACK_TYPE_REMOTE) resolveActiveCastDeviceName() else null
            _uiState.update {
                it.copy(
                    isCastingRemote = remote,
                    castDeviceName = routeName ?: if (remote) "Connected TV (Wi-Fi Cast)" else it.castDeviceName
                )
            }
        }

        override fun onCues(cueGroup: CueGroup) {
            val joined = cueGroup.cues
                .mapNotNull { it.text?.toString()?.trim() }
                .filter { it.isNotBlank() }
                .joinToString("\n")
                .ifBlank { null }
            embeddedCueText = joined
            refreshActiveSubtitleText()
        }

        override fun onTracksChanged(tracks: Tracks) {
            val audioList = mutableListOf<TrackOptionUi>()
            val textList = mutableListOf<TrackOptionUi>()
            tracks.groups.forEachIndexed { groupIdx, group ->
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> {
                        for (i in 0 until group.length) {
                            val fmt = group.getTrackFormat(i)
                            val lang = fmt.language ?: "Track ${audioList.size + 1}"
                            val label = listOfNotNull(fmt.label, lang.uppercase()).distinct().joinToString(" • ")
                            audioList.add(
                                TrackOptionUi(
                                    id = "a_${groupIdx}_$i",
                                    label = label,
                                    groupIndex = groupIdx,
                                    trackIndex = i,
                                    isSelected = group.isTrackSelected(i),
                                    isTextTrack = false
                                )
                            )
                        }
                    }
                    C.TRACK_TYPE_TEXT -> {
                        for (i in 0 until group.length) {
                            val fmt = group.getTrackFormat(i)
                            val lang = fmt.language ?: "CC ${textList.size + 1}"
                            val label = listOfNotNull(fmt.label, lang.uppercase()).distinct().joinToString(" • ")
                            textList.add(
                                TrackOptionUi(
                                    id = "t_${groupIdx}_$i",
                                    label = label,
                                    groupIndex = groupIdx,
                                    trackIndex = i,
                                    isSelected = group.isTrackSelected(i),
                                    isTextTrack = true
                                )
                            )
                        }
                    }
                }
            }
            _uiState.update {
                it.copy(embeddedAudioTracks = audioList, embeddedTextTracks = textList)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    playbackError = formatExoPlaybackError(error)
                )
            }
        }
    }

    init {
        registerConnectivityObserver()
        connectToService()
        startPositionTicker()
        loadTrailersForCategory(TrailerCategory.TRENDING)
        cleanLegacySeededEntries()
    }

    private fun cleanLegacySeededEntries() {
        viewModelScope.launch {
            repository.watchHistory.first()
                .filter { it.url.contains("commondatastorage.googleapis.com/gtv-videos-bucket/sample") }
                .forEach { repository.deleteHistory(it.url) }
        }
    }

    fun selectTrailerCategory(category: TrailerCategory) {
        searchDebounceJob?.cancel()
        suggestionDebounceJob?.cancel()
        _trailerFeed.update {
            it.copy(
                selectedCategory = category,
                searchQuery = "",
                suggestions = emptyList(),
                isLoadingSuggestions = false,
                isSearchMode = false
            )
        }
        loadTrailersForCategory(category, forceRefresh = false)
    }

    fun updateTrailerSearchQuery(query: String) {
        _trailerFeed.update { it.copy(searchQuery = query) }
        suggestionDebounceJob?.cancel()
        searchDebounceJob?.cancel()

        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            if (_trailerFeed.value.isSearchMode) {
                selectTrailerCategory(_trailerFeed.value.selectedCategory)
            } else {
                _trailerFeed.update { it.copy(suggestions = emptyList(), isLoadingSuggestions = false) }
            }
            return
        }

        if (StreamUrlHelper.isLikelyPlayableUrl(trimmed)) {
            _trailerFeed.update { it.copy(suggestions = emptyList(), isLoadingSuggestions = false) }
            return
        }

        if (trimmed.length < 2) {
            _trailerFeed.update { it.copy(suggestions = emptyList(), isLoadingSuggestions = false) }
            return
        }

        suggestionDebounceJob = viewModelScope.launch {
            delay(180L)
            _trailerFeed.update { it.copy(isLoadingSuggestions = true) }
            val suggestions = trailerRepository.fetchAutocompleteSuggestions(trimmed)
            _trailerFeed.update {
                it.copy(
                    suggestions = suggestions,
                    isLoadingSuggestions = false
                )
            }
        }

        searchDebounceJob = viewModelScope.launch {
            delay(380L)
            executeYouTubeSearch(trimmed, saveToRecent = false)
        }
    }

    fun selectSearchScope(scope: SearchScope) {
        if (_trailerFeed.value.searchScope == scope) return
        _trailerFeed.update { it.copy(searchScope = scope) }
        val clean = _trailerFeed.value.searchQuery.trim()
        if (clean.isNotBlank() && !StreamUrlHelper.isLikelyPlayableUrl(clean)) {
            searchDebounceJob?.cancel()
            executeYouTubeSearch(clean, saveToRecent = false)
        }
    }

    fun applySearchSuggestion(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        _trailerFeed.update {
            it.copy(
                searchQuery = clean,
                suggestions = emptyList(),
                isLoadingSuggestions = false
            )
        }
        searchYouTubeTrailers(clean)
    }

    fun removeRecentSearch(query: String) {
        viewModelScope.launch { prefsRepo.removeRecentSearch(query) }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { prefsRepo.clearRecentSearches() }
    }

    fun searchYouTubeTrailers(queryInput: String = _trailerFeed.value.searchQuery) {
        searchDebounceJob?.cancel()
        suggestionDebounceJob?.cancel()
        val clean = queryInput.trim()
        if (clean.isBlank()) {
            selectTrailerCategory(_trailerFeed.value.selectedCategory)
            return
        }
        if (StreamUrlHelper.isLikelyPlayableUrl(clean)) {
            _trailerFeed.update { it.copy(suggestions = emptyList(), isLoadingSuggestions = false) }
            openCustomUrl(clean, "")
            return
        }
        _trailerFeed.update { it.copy(suggestions = emptyList(), isLoadingSuggestions = false) }
        executeYouTubeSearch(clean, saveToRecent = true)
    }

    private fun executeYouTubeSearch(clean: String, saveToRecent: Boolean) {
        trailerFetchJob?.cancel()
        trailerFetchJob = viewModelScope.launch {
            _trailerFeed.update {
                it.copy(
                    searchQuery = clean,
                    isSearchMode = true,
                    isLoading = true,
                    errorMessage = null
                )
            }
            if (saveToRecent) {
                prefsRepo.addRecentSearch(clean)
            }
            val result = trailerRepository.searchTrailers(clean, _trailerFeed.value.searchScope)
            result.onSuccess { items ->
                _trailerFeed.update {
                    it.copy(
                        trailers = items,
                        isLoading = false,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                _trailerFeed.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: "Failed to search YouTube videos."
                    )
                }
            }
        }
    }

    fun refreshTrailers() {
        val state = _trailerFeed.value
        if (state.isSearchMode && state.searchQuery.isNotBlank()) {
            searchYouTubeTrailers(state.searchQuery)
        } else {
            loadTrailersForCategory(state.selectedCategory, forceRefresh = true)
        }
    }

    private fun loadTrailersForCategory(category: TrailerCategory, forceRefresh: Boolean = false) {
        trailerFetchJob?.cancel()
        trailerFetchJob = viewModelScope.launch {
            _trailerFeed.update { it.copy(isLoading = true, errorMessage = null) }
            val result = trailerRepository.getTrailersForCategory(category, forceRefresh)
            result.onSuccess { items ->
                _trailerFeed.update {
                    it.copy(
                        trailers = items,
                        isLoading = false,
                        errorMessage = null
                    )
                }
                seedQueueWithTrailersIfNeeded(items)
            }.onFailure { err ->
                _trailerFeed.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: "Unable to fetch YouTube trailers."
                    )
                }
            }
        }
    }

    private suspend fun seedQueueWithTrailersIfNeeded(trailers: List<VideoItem>) {
        if (trailers.isEmpty()) return
        val currentQueue = repository.queue.first()
        val alreadySeeded = prefsRepo.hasSeededQueue.first()
        val legacyUrls = setOf(
            "https://download.blender.org/durian/trailer/sintel_trailer-720p.mp4",
            "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            "https://storage.googleapis.com/exoplayer-test-media-0/BigBuckBunny_320x180.mp4"
        )
        val isOnlyLegacyDefault = currentQueue.isNotEmpty() && currentQueue.all { it.url in legacyUrls }
        if ((!alreadySeeded && currentQueue.isEmpty()) || isOnlyLegacyDefault) {
            repository.replaceQueue(trailers.take(3))
            prefsRepo.setHasSeededQueue(true)
        } else if (!alreadySeeded && currentQueue.isNotEmpty()) {
            prefsRepo.setHasSeededQueue(true)
        }
    }

    fun connectToService() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val controller = future.get()
                    activeController = controller
                    controller.addListener(playerListener)
                    _playerFlow.value = controller
                    _deviceInfoFlow.value = controller.deviceInfo
                    syncPlayerSnapshot()
                    pendingPlayRequest?.let { req ->
                        pendingPlayRequest = null
                        playVideo(
                            video = req.video,
                            expandPlayer = req.expandPlayer,
                            autoResumeMs = req.autoResumeMs,
                            preserveCastRemote = req.preserveCastRemote
                        )
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to connect MediaController", e)
                    controllerFuture = null
                    val failedPending = pendingPlayRequest
                    pendingPlayRequest = null
                    if (failedPending != null || _uiState.value.currentVideo?.isYouTube == false) {
                        _uiState.update {
                            it.copy(
                                isBuffering = false,
                                isPlaying = false,
                                playbackError = "Unable to connect to playback engine. Tap Retry."
                            )
                        }
                    }
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = viewModelScope.launch {
            while (isActive) {
                val activeVideo = _uiState.value.currentVideo
                if (activeVideo != null && !activeVideo.isYouTube) {
                    val player = activeController
                    if (player != null) {
                        val pos = player.currentPosition.coerceAtLeast(0L)
                        val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
                        val buf = player.bufferedPosition.coerceAtLeast(0L)
                        val allowPosUpdate = SystemClock.elapsedRealtime() >= optimisticSeekUntilElapsedMs
                        _uiState.update {
                            it.copy(
                                currentPositionMs = if (allowPosUpdate) pos else it.currentPositionMs,
                                durationMs = dur,
                                bufferedPositionMs = buf,
                                isPlaying = player.isPlaying
                            )
                        }
                        refreshActiveSubtitleText()
                        val now = System.currentTimeMillis()
                        if (player.isPlaying && now - lastHistorySaveMs > 4_000L) {
                            lastHistorySaveMs = now
                            saveCurrentProgressNow()
                        }
                    }
                } else if (activeVideo != null && activeVideo.isYouTube) {
                    refreshActiveSubtitleText()
                    val now = System.currentTimeMillis()
                    if (_uiState.value.isPlaying && now - lastHistorySaveMs > 4_000L) {
                        lastHistorySaveMs = now
                        saveCurrentProgressNow()
                    }
                }
                delay(250L)
            }
        }
    }

    fun playVideo(
        video: VideoItem,
        expandPlayer: Boolean = true,
        autoResumeMs: Long? = null,
        preserveCastRemote: Boolean = false
    ) {
        playJob?.cancel()
        val ytId = video.youtubeVideoId ?: extractYouTubeVideoId(video.url)
        if (!video.isLocalFile && !ytId.isNullOrBlank()) {
            playYouTubeTrailer(
                video = video.copy(youtubeVideoId = ytId),
                videoId = ytId,
                expandPlayer = expandPlayer,
                autoResumeMs = autoResumeMs,
                preserveCastRemote = preserveCastRemote,
                forceReloadWebView = false
            )
            return
        }

        // Switching to ExoPlayer: stop any pending/playing YouTube WebView
        youtubeController.stopAndClear()

        val initialPos = (autoResumeMs ?: 0L).coerceAtLeast(0L)
        val player = activeController ?: run {
            pendingPlayRequest = PendingPlayRequest(video, expandPlayer, autoResumeMs, preserveCastRemote)
            _uiState.update {
                it.copy(
                    currentVideo = video,
                    isPlayerExpanded = expandPlayer,
                    isPlaying = false,
                    isBuffering = true,
                    currentPositionMs = initialPos,
                    durationMs = 0L,
                    bufferedPositionMs = 0L,
                    playbackError = null,
                    isScreenLocked = false,
                    isCastingRemote = preserveCastRemote || manualCastPreview || it.isCastingRemote,
                    embeddedAudioTracks = emptyList(),
                    embeddedTextTracks = emptyList()
                )
            }
            connectToService()
            return
        }

        _uiState.update {
            it.copy(
                currentVideo = video,
                isPlayerExpanded = expandPlayer,
                isPlaying = false,
                isBuffering = true,
                currentPositionMs = initialPos,
                durationMs = 0L,
                bufferedPositionMs = 0L,
                playbackError = null,
                externalSubtitleName = null,
                externalSubtitleCount = 0,
                activeSubtitleText = null,
                isScreenLocked = false,
                isTemp2xActive = false,
                isCastingRemote = preserveCastRemote || manualCastPreview || it.isCastingRemote,
                embeddedAudioTracks = emptyList(),
                embeddedTextTracks = emptyList()
            )
        }

        playJob = viewModelScope.launch {
            val saved = repository.getSavedPosition(video.url)
            val promptPos = if (autoResumeMs != null) {
                null
            } else if (saved != null && saved.positionMs > 5_000L &&
                (saved.durationMs <= 0L || saved.positionMs < saved.durationMs - 10_000L)
            ) {
                saved.positionMs
            } else null

            externalSubtitleCues = emptyList()
            embeddedCueText = null

            val inferredMime = StreamUrlHelper.inferMimeType(video.url, video.mimeType)
            val mediaItem = MediaItem.Builder()
                .setMediaId(video.id)
                .setUri(Uri.parse(video.url))
                .apply {
                    if (inferredMime != null) setMimeType(inferredMime)
                }
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(video.title)
                        .setSubtitle(video.category)
                        .apply {
                            if (video.artworkUrl.isNotBlank()) {
                                setArtworkUri(Uri.parse(video.artworkUrl))
                            }
                        }
                        .build()
                )
                .build()

            val startPos = autoResumeMs?.takeIf { it > 0L } ?: C.TIME_UNSET
            player.setMediaItem(mediaItem, startPos)
            val normalSpeed = speedBeforeTemp2x
            player.playbackParameters = PlaybackParameters(normalSpeed)
            player.playWhenReady = true
            player.prepare()
            player.play()

            _uiState.update {
                it.copy(
                    currentVideo = video,
                    isPlayerExpanded = expandPlayer,
                    playbackError = null,
                    resumePromptPositionMs = promptPos,
                    externalSubtitleName = null,
                    externalSubtitleCount = 0,
                    activeSubtitleText = null,
                    isScreenLocked = false,
                    isTemp2xActive = false,
                    playbackSpeed = normalSpeed
                )
            }
            repository.savePlaybackProgress(video, initialPos, 0L)
        }
    }

    private fun playYouTubeTrailer(
        video: VideoItem,
        videoId: String,
        expandPlayer: Boolean,
        autoResumeMs: Long?,
        preserveCastRemote: Boolean = false,
        forceReloadWebView: Boolean = false
    ) {
        playJob?.cancel()
        // Stop ExoPlayer so audio never overlaps
        activeController?.pause()
        activeController?.clearMediaItems()

        playJob = viewModelScope.launch {
            val saved = repository.getSavedPosition(video.url)
            val promptPos = if (autoResumeMs != null) {
                null
            } else if (saved != null && saved.positionMs > 5_000L &&
                (saved.durationMs <= 0L || saved.positionMs < saved.durationMs - 10_000L)
            ) {
                saved.positionMs
            } else null

            externalSubtitleCues = emptyList()
            embeddedCueText = null
            activeYouTubeStartMs = (autoResumeMs ?: 0L).coerceAtLeast(0L)
            val normalSpeed = speedBeforeTemp2x

            _uiState.update {
                it.copy(
                    currentVideo = video,
                    isPlayerExpanded = expandPlayer,
                    isPlaying = true,
                    isBuffering = true,
                    currentPositionMs = activeYouTubeStartMs,
                    durationMs = 0L,
                    playbackError = null,
                    resumePromptPositionMs = promptPos,
                    externalSubtitleName = null,
                    externalSubtitleCount = 0,
                    activeSubtitleText = null,
                    isScreenLocked = false,
                    isTemp2xActive = false,
                    playbackSpeed = normalSpeed,
                    isCastingRemote = preserveCastRemote || manualCastPreview,
                    embeddedAudioTracks = emptyList(),
                    embeddedTextTracks = emptyList()
                )
            }
            if (forceReloadWebView) {
                youtubeController.retryLoad(videoId, activeYouTubeStartMs)
            } else {
                youtubeController.loadVideo(videoId, activeYouTubeStartMs)
            }
            youtubeController.setPlaybackSpeed(normalSpeed)
            repository.savePlaybackProgress(video, activeYouTubeStartMs, 0L)
        }
    }

    fun getPendingYouTubeStartMs(): Long = activeYouTubeStartMs

    fun onYouTubeReady() {
        val current = _uiState.value.currentVideo ?: return
        if (current.isYouTube) {
            youtubeController.setPlaybackSpeed(_uiState.value.playbackSpeed)
            youtubeController.setVolumeFraction(_uiState.value.volumeLevel)
        }
    }

    fun onYouTubeStateChanged(isPlaying: Boolean, isBuffering: Boolean, isEnded: Boolean) {
        if (_uiState.value.currentVideo?.isYouTube != true) return
        _uiState.update {
            it.copy(
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                playbackError = if (isPlaying) null else it.playbackError
            )
        }
        if (!isPlaying) saveCurrentProgressNow()
        if (isEnded) handleVideoEnded()
    }

    fun onYouTubeProgress(positionMs: Long, durationMs: Long) {
        if (_uiState.value.currentVideo?.isYouTube != true) return
        val allowPosUpdate = SystemClock.elapsedRealtime() >= optimisticSeekUntilElapsedMs
        _uiState.update {
            it.copy(
                currentPositionMs = if (allowPosUpdate) positionMs else it.currentPositionMs,
                durationMs = if (durationMs > 0L) durationMs else it.durationMs
            )
        }
    }

    fun onYouTubeError(message: String) {
        if (_uiState.value.currentVideo?.isYouTube != true) return
        _uiState.update {
            it.copy(
                isBuffering = false,
                isPlaying = false,
                playbackError = message
            )
        }
    }

    fun playFirstAvailableOrFallback(): VideoItem {
        return _trailerFeed.value.trailers.firstOrNull()
            ?: queue.value.firstOrNull()
            ?: DirectStreamPresets.items.first()
    }

    fun startCastDiscovery() {
        CastSupport.startRouteDiscovery(appContext)
    }

    fun stopCastDiscovery() {
        CastSupport.stopRouteDiscovery(appContext)
    }

    fun connectCastRoute(routeId: String) {
        val selected = CastSupport.selectRoute(appContext, routeId)
        if (selected) {
            val routeName = CastSupport.discoveryState.value.routes
                .firstOrNull { it.id == routeId }?.name ?: "Smart TV"
            manualCastPreview = true
            val current = _uiState.value.currentVideo
            if (current != null) {
                _uiState.update {
                    it.copy(
                        isCastingRemote = true,
                        castDeviceName = routeName,
                        isPlayerExpanded = true
                    )
                }
            } else {
                val fallback = playFirstAvailableOrFallback()
                _uiState.update { it.copy(castDeviceName = routeName) }
                playVideo(fallback, expandPlayer = true, preserveCastRemote = true)
            }
        }
    }

    fun disconnectCastRoute() {
        CastSupport.disconnectActiveRoute(appContext)
        manualCastPreview = false
        _uiState.update {
            it.copy(
                isCastingRemote = false,
                castDeviceName = "Smart TV"
            )
        }
    }

    fun openSystemCastSettings() {
        CastSupport.openSystemCastSettings(appContext)
    }

    fun openTvRemotePreview() {
        manualCastPreview = true
        val current = _uiState.value.currentVideo
        if (current != null) {
            _uiState.update { it.copy(isCastingRemote = true, isPlayerExpanded = true) }
        } else {
            val fallback = playFirstAvailableOrFallback()
            playVideo(fallback, expandPlayer = true, preserveCastRemote = true)
        }
    }

    fun retryCurrentVideo() {
        val current = _uiState.value.currentVideo ?: return
        val resumeAt = _uiState.value.currentPositionMs.coerceAtLeast(0L)
        val ytId = current.youtubeVideoId ?: extractYouTubeVideoId(current.url)
        if (!current.isLocalFile && !ytId.isNullOrBlank()) {
            playYouTubeTrailer(
                video = current.copy(youtubeVideoId = ytId),
                videoId = ytId,
                expandPlayer = _uiState.value.isPlayerExpanded,
                autoResumeMs = resumeAt,
                preserveCastRemote = _uiState.value.isCastingRemote,
                forceReloadWebView = true
            )
        } else {
            playVideo(
                video = current,
                expandPlayer = _uiState.value.isPlayerExpanded,
                autoResumeMs = resumeAt,
                preserveCastRemote = _uiState.value.isCastingRemote
            )
        }
    }

    fun openCustomUrl(urlInput: String, titleInput: String = "") {
        val cleanUrl = StreamUrlHelper.normalizePlayableUrl(urlInput)
        if (cleanUrl.isBlank() || !StreamUrlHelper.hasSupportedScheme(cleanUrl)) {
            _uiState.update {
                it.copy(
                    currentVideo = it.currentVideo ?: VideoItem(
                        id = "url_invalid",
                        title = titleInput.trim().ifBlank { "Stream URL" },
                        url = urlInput.trim()
                    ),
                    isPlayerExpanded = true,
                    isPlaying = false,
                    isBuffering = false,
                    playbackError = "Enter a valid video or YouTube URL (https://..., .mp4, .m3u8, .mpd)."
                )
            }
            return
        }

        val ytId = extractYouTubeVideoId(cleanUrl)
        if (ytId == null && StreamUrlHelper.isCleartextHttp(cleanUrl)) {
            val fallbackItem = VideoItem(
                id = "url_http_${cleanUrl.hashCode()}",
                title = titleInput.trim().ifBlank { StreamUrlHelper.inferDisplayTitle(cleanUrl, null) },
                url = cleanUrl,
                isLocalFile = false,
                category = "HTTP URL"
            )
            _uiState.update {
                it.copy(
                    currentVideo = fallbackItem,
                    isPlayerExpanded = true,
                    isPlaying = false,
                    isBuffering = false,
                    playbackError = "Unencrypted http:// streams are blocked for Play security. Try upgrading this link to https:// or open in browser."
                )
            }
            return
        }

        val resolvedTitle = titleInput.trim().ifBlank {
            StreamUrlHelper.inferDisplayTitle(cleanUrl, ytId)
        }
        val inferredMime = if (ytId == null) StreamUrlHelper.inferMimeType(cleanUrl) else null
        val isHls = inferredMime == MimeTypes.APPLICATION_M3U8
        val artwork = if (ytId != null) "https://i.ytimg.com/vi/$ytId/hqdefault.jpg" else ""
        val itemId = "url_${UUID.randomUUID()}"
        val item = VideoItem(
            id = itemId,
            title = resolvedTitle,
            url = cleanUrl,
            isLocalFile = false,
            mimeType = inferredMime,
            artworkUrl = artwork,
            category = StreamUrlHelper.describeFormatLabel(cleanUrl, ytId),
            isHls = isHls,
            youtubeVideoId = ytId
        )
        playVideo(item, expandPlayer = true)

        if (ytId != null && titleInput.trim().isBlank()) {
            viewModelScope.launch {
                val meta = trailerRepository.fetchYouTubeVideoMetadata(ytId)
                if (meta != null) {
                    val (realTitle, authorName) = meta
                    val current = _uiState.value.currentVideo
                    if (current != null && current.id == itemId) {
                        val updated = current.copy(
                            title = realTitle,
                            channelName = authorName,
                            category = if (authorName.isNotBlank()) authorName else current.category
                        )
                        _uiState.update { it.copy(currentVideo = updated) }
                        repository.savePlaybackProgress(updated, _uiState.value.currentPositionMs, _uiState.value.durationMs)
                    }
                }
            }
        }
    }

    fun openLocalVideoUri(uri: Uri) {
        val name = queryDisplayName(uri) ?: "Local Video"
        val item = VideoItem(
            id = "local_${uri.toString().hashCode()}",
            title = name,
            url = uri.toString(),
            isLocalFile = true,
            artworkUrl = uri.toString(),
            category = "Local Storage",
            isHls = false
        )
        playVideo(item, expandPlayer = true)
        viewModelScope.launch {
            repository.saveLocalVideo(buildLocalVideoEntity(uri))
        }
    }

    fun addLocalVideosFromUris(uris: List<Uri>, autoPlayIfSingle: Boolean = false) {
        if (uris.isEmpty()) return
        if (autoPlayIfSingle && uris.size == 1) {
            openLocalVideoUri(uris.first())
            return
        }
        viewModelScope.launch {
            uris.forEach { uri ->
                repository.saveLocalVideo(buildLocalVideoEntity(uri))
            }
        }
    }

    fun playLocalVideoEntity(entity: LocalVideoEntity, autoResumeMs: Long? = null) {
        val item = VideoItem(
            id = "local_${entity.url.hashCode()}",
            title = entity.title,
            url = entity.url,
            isLocalFile = true,
            mimeType = entity.mimeType,
            artworkUrl = entity.url,
            durationLabel = entity.durationLabel,
            category = "Local Storage",
            isHls = false
        )
        playVideo(item, expandPlayer = true, autoResumeMs = autoResumeMs)
    }

    fun addLocalEntityToQueue(entity: LocalVideoEntity) {
        val item = VideoItem(
            id = "local_${entity.url.hashCode()}_${System.currentTimeMillis()}",
            title = entity.title,
            url = entity.url,
            isLocalFile = true,
            mimeType = entity.mimeType,
            artworkUrl = entity.url,
            durationLabel = entity.durationLabel,
            category = "Local Storage",
            isHls = false
        )
        addToQueue(item)
    }

    fun removeLocalVideo(url: String) {
        viewModelScope.launch { repository.deleteLocalVideo(url) }
    }

    fun clearLocalVideos() {
        viewModelScope.launch { repository.clearLocalVideos() }
    }

    fun addLocalVideoToQueue(uri: Uri) {
        val name = queryDisplayName(uri) ?: "Local Video"
        val item = VideoItem(
            id = "local_${uri.toString().hashCode()}_${System.currentTimeMillis()}",
            title = name,
            url = uri.toString(),
            isLocalFile = true,
            artworkUrl = uri.toString(),
            category = "Local Storage",
            isHls = false
        )
        addToQueue(item)
        viewModelScope.launch {
            repository.saveLocalVideo(buildLocalVideoEntity(uri))
        }
    }

    fun addToQueue(video: VideoItem) {
        viewModelScope.launch {
            val current = queue.value
            if (current.none { it.url == video.url }) {
                repository.addToQueue(video.copy(id = "q_${UUID.randomUUID()}"), current.size)
            }
        }
    }

    fun removeFromQueue(id: String) {
        viewModelScope.launch { repository.removeFromQueue(id) }
    }

    fun clearQueue() {
        viewModelScope.launch { repository.clearQueue() }
    }

    fun deleteHistoryItem(url: String) {
        viewModelScope.launch { repository.deleteHistory(url) }
    }

    fun clearWatchHistory() {
        viewModelScope.launch { repository.clearHistory() }
    }

    fun acceptResumePrompt() {
        val pos = _uiState.value.resumePromptPositionMs ?: return
        optimisticSeekUntilElapsedMs = SystemClock.elapsedRealtime() + 900L
        if (_uiState.value.currentVideo?.isYouTube == true) {
            youtubeController.seekToMs(pos)
        } else {
            activeController?.seekTo(pos)
        }
        _uiState.update { it.copy(resumePromptPositionMs = null, currentPositionMs = pos) }
    }

    fun dismissResumePrompt() {
        _uiState.update { it.copy(resumePromptPositionMs = null) }
    }

    fun togglePlayPause() {
        if (_uiState.value.currentVideo?.isYouTube == true) {
            val nextPlay = !_uiState.value.isPlaying
            if (nextPlay) youtubeController.play() else youtubeController.pause()
            _uiState.update { it.copy(isPlaying = nextPlay) }
            return
        }
        val player = activeController ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekBy(deltaMs: Long) {
        optimisticSeekUntilElapsedMs = SystemClock.elapsedRealtime() + 900L
        if (_uiState.value.currentVideo?.isYouTube == true) {
            val dur = _uiState.value.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
            val target = (_uiState.value.currentPositionMs + deltaMs).coerceIn(0L, dur)
            youtubeController.seekToMs(target)
            _uiState.update { it.copy(currentPositionMs = target) }
            refreshActiveSubtitleText()
            return
        }
        val player = activeController ?: return
        val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, dur)
        player.seekTo(target)
        _uiState.update { it.copy(currentPositionMs = target) }
        refreshActiveSubtitleText()
    }

    fun seekTo(positionMs: Long) {
        optimisticSeekUntilElapsedMs = SystemClock.elapsedRealtime() + 900L
        if (_uiState.value.currentVideo?.isYouTube == true) {
            val target = positionMs.coerceAtLeast(0L)
            youtubeController.seekToMs(target)
            _uiState.update { it.copy(currentPositionMs = target) }
            refreshActiveSubtitleText()
            return
        }
        val player = activeController ?: return
        val target = positionMs.coerceAtLeast(0L)
        player.seekTo(target)
        _uiState.update { it.copy(currentPositionMs = target) }
        refreshActiveSubtitleText()
    }

    fun setPlaybackSpeed(speed: Float) {
        speedBeforeTemp2x = speed
        if (_uiState.value.currentVideo?.isYouTube == true) {
            youtubeController.setPlaybackSpeed(speed)
        } else {
            activeController?.playbackParameters = PlaybackParameters(speed)
        }
        _uiState.update { it.copy(playbackSpeed = speed, isTemp2xActive = false) }
    }

    fun startTemp2xSpeed() {
        if (_uiState.value.isTemp2xActive) return
        speedBeforeTemp2x = _uiState.value.playbackSpeed
        if (_uiState.value.currentVideo?.isYouTube == true) {
            youtubeController.setPlaybackSpeed(2.0f)
        } else {
            activeController?.playbackParameters = PlaybackParameters(2.0f)
        }
        _uiState.update { it.copy(isTemp2xActive = true, playbackSpeed = 2.0f) }
    }

    fun stopTemp2xSpeed() {
        if (!_uiState.value.isTemp2xActive) return
        val restore = speedBeforeTemp2x
        if (_uiState.value.currentVideo?.isYouTube == true) {
            youtubeController.setPlaybackSpeed(restore)
        } else {
            activeController?.playbackParameters = PlaybackParameters(restore)
        }
        _uiState.update { it.copy(isTemp2xActive = false, playbackSpeed = restore) }
    }

    fun cycleAspectRatio() {
        _uiState.update { it.copy(aspectRatioMode = it.aspectRatioMode.next()) }
    }

    fun toggleScreenLock() {
        _uiState.update { it.copy(isScreenLocked = !it.isScreenLocked) }
    }

    fun setLandscapeFullscreen(fullscreen: Boolean) {
        _uiState.update { it.copy(isLandscapeFullscreen = fullscreen) }
    }

    fun toggleLandscapeFullscreen() {
        _uiState.update { it.copy(isLandscapeFullscreen = !it.isLandscapeFullscreen) }
    }

    fun setInPipMode(inPip: Boolean) {
        _uiState.update { it.copy(isInPipMode = inPip) }
    }

    fun setPlayerExpanded(expanded: Boolean) {
        _uiState.update {
            it.copy(
                isPlayerExpanded = expanded,
                isLandscapeFullscreen = if (!expanded) false else it.isLandscapeFullscreen,
                isScreenLocked = if (!expanded) false else it.isScreenLocked
            )
        }
    }

    fun closeMiniPlayer() {
        saveCurrentProgressNow()
        manualCastPreview = false
        youtubeController.pause()
        activeController?.stop()
        activeController?.clearMediaItems()
        _uiState.update {
            it.copy(
                currentVideo = null,
                isPlayerExpanded = false,
                isPlaying = false,
                isCastingRemote = false,
                currentPositionMs = 0L,
                durationMs = 0L
            )
        }
    }

    fun toggleCastPreviewMode(active: Boolean) {
        manualCastPreview = active
        _uiState.update { it.copy(isCastingRemote = active) }
    }

    fun adjustBrightness(delta: Float) {
        _uiState.update {
            it.copy(brightnessLevel = (it.brightnessLevel + delta).coerceIn(0.05f, 1.0f))
        }
    }

    fun adjustVolume(delta: Float) {
        val next = (_uiState.value.volumeLevel + delta).coerceIn(0f, 1f)
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val targetIndex = (next * maxVol).roundToInt().coerceIn(0, maxVol)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
        if (_uiState.value.currentVideo?.isYouTube == true) {
            youtubeController.setVolumeFraction(next)
        }
        _uiState.update { it.copy(volumeLevel = next) }
    }

    fun setVolumeExact(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val targetIndex = (clamped * maxVol).roundToInt().coerceIn(0, maxVol)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
        if (_uiState.value.currentVideo?.isYouTube == true) {
            youtubeController.setVolumeFraction(clamped)
        }
        _uiState.update { it.copy(volumeLevel = clamped) }
    }

    fun loadExternalSubtitleUri(uri: Uri) {
        viewModelScope.launch {
            val cues = withContext(Dispatchers.IO) {
                SubtitleParser.loadFromUri(appContext, uri)
            }
            val fileName = queryDisplayName(uri) ?: "Subtitles"
            externalSubtitleCues = cues
            _uiState.update {
                it.copy(
                    externalSubtitleName = fileName,
                    externalSubtitleCount = cues.size
                )
            }
            updateSubtitleStyle(subtitleStyle.value.copy(enabled = true))
            refreshActiveSubtitleText()
        }
    }

    fun clearExternalSubtitles() {
        externalSubtitleCues = emptyList()
        _uiState.update {
            it.copy(
                externalSubtitleName = null,
                externalSubtitleCount = 0
            )
        }
        refreshActiveSubtitleText()
    }

    fun selectEmbeddedTrack(option: TrackOptionUi) {
        val player = activeController ?: return
        val tracks = player.currentTracks
        val group = tracks.groups.getOrNull(option.groupIndex) ?: return
        val params = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
        player.trackSelectionParameters = params
    }

    fun disableEmbeddedTextTracks() {
        val player = activeController ?: return
        val params = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        player.trackSelectionParameters = params
    }

    fun updateSubtitleStyle(config: SubtitleStyleConfig) {
        viewModelScope.launch {
            prefsRepo.updateSubtitleStyle(config)
            refreshActiveSubtitleText()
        }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        if (option == SleepTimerOption.OFF) {
            _uiState.update { it.copy(sleepTimerOption = option, sleepRemainingSeconds = null) }
            return
        }
        if (option == SleepTimerOption.END_OF_VIDEO) {
            _uiState.update { it.copy(sleepTimerOption = option, sleepRemainingSeconds = null) }
            return
        }
        val totalSecs = (option.minutes ?: 15) * 60
        _uiState.update { it.copy(sleepTimerOption = option, sleepRemainingSeconds = totalSecs) }
        sleepTimerJob = viewModelScope.launch {
            var remaining = totalSecs
            while (remaining > 0 && isActive) {
                delay(1_000L)
                remaining--
                _uiState.update { it.copy(sleepRemainingSeconds = remaining) }
            }
            if (isActive && remaining <= 0) {
                if (_uiState.value.currentVideo?.isYouTube == true) {
                    youtubeController.pause()
                } else {
                    activeController?.pause()
                }
                _uiState.update {
                    it.copy(
                        sleepTimerOption = SleepTimerOption.OFF,
                        sleepRemainingSeconds = null,
                        isPlaying = false
                    )
                }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setAutoPlayNext(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoPlayNext(enabled) }
    }

    fun cycleRepeatMode() {
        viewModelScope.launch { prefsRepo.setRepeatMode(repeatMode.value.next()) }
    }

    fun cacheVideoOffline(video: VideoItem) {
        if (video.isYouTube) return
        CacheHolder.cacheVideo(appContext, video)
    }

    fun removeOfflineCache(url: String) {
        CacheHolder.removeCachedVideo(appContext, url)
    }

    fun clearAllOfflineCache() {
        CacheHolder.clearAllCachedVideos(appContext)
    }

    fun playNextInQueue() {
        val list = queue.value
        if (list.isEmpty()) return
        val currentUrl = _uiState.value.currentVideo?.url
        val idx = list.indexOfFirst { it.url == currentUrl }
        val nextIdx = if (idx == -1) 0 else idx + 1
        if (nextIdx < list.size) {
            playVideo(list[nextIdx], expandPlayer = _uiState.value.isPlayerExpanded)
        } else if (repeatMode.value == RepeatModeOption.REPEAT_ALL) {
            playVideo(list.first(), expandPlayer = _uiState.value.isPlayerExpanded)
        }
    }

    fun playPreviousInQueue() {
        val list = queue.value
        if (list.isEmpty()) return
        val currentUrl = _uiState.value.currentVideo?.url
        val idx = list.indexOfFirst { it.url == currentUrl }
        val prevIdx = if (idx <= 0) 0 else idx - 1
        playVideo(list[prevIdx], expandPlayer = _uiState.value.isPlayerExpanded)
    }

    fun syncOnAppResume() {
        _isOnline.value = checkNetworkOnline()
        if (_uiState.value.currentVideo?.isYouTube != true) {
            syncPlayerSnapshot()
        }
        _uiState.update { it.copy(volumeLevel = readSystemVolumeFraction()) }
    }

    private fun handleVideoEnded() {
        saveCurrentProgressNow()
        if (_uiState.value.sleepTimerOption == SleepTimerOption.END_OF_VIDEO) {
            youtubeController.pause()
            activeController?.pause()
            _uiState.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, isPlaying = false) }
            return
        }
        when (repeatMode.value) {
            RepeatModeOption.REPEAT_ONE -> {
                if (_uiState.value.currentVideo?.isYouTube == true) {
                    youtubeController.seekToMs(0L)
                    youtubeController.play()
                } else {
                    activeController?.seekTo(0L)
                    activeController?.play()
                }
            }
            RepeatModeOption.REPEAT_ALL, RepeatModeOption.OFF -> {
                if (autoPlayNext.value) {
                    val list = queue.value
                    val currentUrl = _uiState.value.currentVideo?.url
                    val idx = list.indexOfFirst { it.url == currentUrl }
                    if (idx in 0 until list.lastIndex) {
                        playVideo(list[idx + 1], expandPlayer = _uiState.value.isPlayerExpanded)
                    } else if (repeatMode.value == RepeatModeOption.REPEAT_ALL && list.isNotEmpty()) {
                        playVideo(list.first(), expandPlayer = _uiState.value.isPlayerExpanded)
                    }
                }
            }
        }
    }

    private fun syncPlayerSnapshot() {
        val player = activeController ?: return
        if (_uiState.value.currentVideo?.isYouTube == true) return
        val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        val pos = player.currentPosition.coerceAtLeast(0L)
        val isRealRemote = player.deviceInfo.playbackType == DeviceInfo.PLAYBACK_TYPE_REMOTE
        val remote = isRealRemote || manualCastPreview
        val routeName = if (isRealRemote) resolveActiveCastDeviceName() else null
        _uiState.update {
            it.copy(
                isPlaying = player.isPlaying,
                currentPositionMs = pos,
                durationMs = dur,
                bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
                isCastingRemote = remote,
                castDeviceName = routeName ?: it.castDeviceName
            )
        }
    }

    private fun resolveActiveCastDeviceName(): String? {
        if (!CastSupport.canUseMediaRouterAndGms(appContext)) return null
        return runCatching {
            val router = MediaRouter.getInstance(appContext)
            val route = router.selectedRoute
            if (!route.isDefaultOrBluetooth) route.name.takeIf { it.isNotBlank() } else null
        }.getOrNull()
    }

    private fun refreshActiveSubtitleText() {
        val style = subtitleStyle.value
        if (!style.enabled) {
            if (_uiState.value.activeSubtitleText != null) {
                _uiState.update { it.copy(activeSubtitleText = null) }
            }
            return
        }
        val text = if (externalSubtitleCues.isNotEmpty()) {
            SubtitleParser.findActiveCue(
                externalSubtitleCues,
                _uiState.value.currentPositionMs,
                style.syncOffsetMs
            )
        } else {
            embeddedCueText
        }
        if (_uiState.value.activeSubtitleText != text) {
            _uiState.update { it.copy(activeSubtitleText = text) }
        }
    }

    private fun saveCurrentProgressNow() {
        val video = _uiState.value.currentVideo ?: return
        val pos: Long
        val dur: Long
        if (video.isYouTube) {
            pos = _uiState.value.currentPositionMs.coerceAtLeast(0L)
            dur = _uiState.value.durationMs.coerceAtLeast(0L)
        } else {
            val player = activeController ?: return
            pos = player.currentPosition.coerceAtLeast(0L)
            dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: _uiState.value.durationMs
        }
        viewModelScope.launch {
            repository.savePlaybackProgress(video, pos, dur)
        }
    }

    private fun readSystemVolumeFraction(): Float {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (cur.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }

    private suspend fun buildLocalVideoEntity(uri: Uri): LocalVideoEntity = withContext(Dispatchers.IO) {
        var displayName: String? = null
        var sizeBytes = 0L
        runCatching {
            appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }
        val title = displayName?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "Local Video" }
            ?: "Local Video"
        val mimeType = runCatching { appContext.contentResolver.getType(uri) }.getOrNull()
        val durationLabel = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(appContext, uri)
                val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                if (durMs > 0L) formatDurationMs(durMs) else ""
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrDefault("")

        LocalVideoEntity(
            url = uri.toString(),
            title = title,
            mimeType = mimeType,
            durationLabel = durationLabel,
            sizeBytes = sizeBytes,
            addedAt = System.currentTimeMillis()
        )
    }

    private fun checkNetworkOnline(): Boolean {
        val cm = connectivityManager ?: return true
        return runCatching {
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrElse { true }
    }

    private fun registerConnectivityObserver() {
        runCatching {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
        }
    }

    private fun formatExoPlaybackError(error: PlaybackException): String {
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ->
                "This http:// URL uses unencrypted traffic, which is blocked for security. Try https:// instead."
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "The video server rejected this URL (HTTP error). Verify the link is a direct, public video stream."
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "Network error or timeout while loading the stream URL. Check internet and tap Retry."
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                "Video file or stream URL was not found."
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ->
                "Unsupported format or web page link. Paste a direct MP4, MKV, WebM, HLS (.m3u8), DASH (.mpd), or YouTube link — or open it in Browser."
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED ->
                "This device could not decode the video codec in this URL."
            else -> error.localizedMessage?.takeIf { it.isNotBlank() && it != "Source error" }
                ?: "Unable to play this video URL. Verify it points directly to a video or stream."
        }
    }

    override fun onCleared() {
        saveCurrentProgressNow()
        playJob?.cancel()
        positionTickerJob?.cancel()
        sleepTimerJob?.cancel()
        trailerFetchJob?.cancel()
        searchDebounceJob?.cancel()
        suggestionDebounceJob?.cancel()
        runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
        CastSupport.stopRouteDiscovery(appContext)
        activeController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }

    companion object {
        private const val TAG = "PlayerViewModel"
    }
}

class PlayerViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return PlayerViewModel(application) as T
    }
}
