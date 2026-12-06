package com.example.ui.player

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.net.Uri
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
import com.example.data.local.MediaRepository
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.AspectRatioMode
import com.example.data.model.RepeatModeOption
import com.example.data.model.SampleStreams
import com.example.data.model.SleepTimerOption
import com.example.data.model.SubtitleCue
import com.example.data.model.SubtitleStyleConfig
import com.example.data.model.ThemeMode
import com.example.data.model.VideoItem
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

    private val _uiState = MutableStateFlow(
        PlayerUiState(volumeLevel = readSystemVolumeFraction())
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _playerFlow = MutableStateFlow<Player?>(null)
    val playerFlow: StateFlow<Player?> = _playerFlow.asStateFlow()

    private val _deviceInfoFlow = MutableStateFlow<DeviceInfo?>(null)
    val deviceInfoFlow: StateFlow<DeviceInfo?> = _deviceInfoFlow.asStateFlow()

    val themeMode: StateFlow<ThemeMode> = prefsRepo.themeMode.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.DARK
    )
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
    val downloads: StateFlow<Map<String, DownloadSnapshot>> = CacheHolder.downloads
    val totalCacheBytes: StateFlow<Long> = CacheHolder.totalCacheBytes

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var activeController: MediaController? = null
    private var externalSubtitleCues: List<SubtitleCue> = emptyList()
    private var embeddedCueText: String? = null
    private var speedBeforeTemp2x: Float = 1.0f
    private var sleepTimerJob: Job? = null
    private var positionTickerJob: Job? = null
    private var lastHistorySaveMs: Long = 0L
    private var pendingPlayRequest: Triple<VideoItem, Boolean, Long?>? = null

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
            val remote = deviceInfo.playbackType == DeviceInfo.PLAYBACK_TYPE_REMOTE
            val routeName = if (remote) resolveActiveCastDeviceName() else null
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
                    isBuffering = false,
                    playbackError = error.localizedMessage ?: "Unable to play this video source."
                )
            }
        }
    }

    init {
        connectToService()
        startPositionTicker()
        seedQueueIfEmpty()
    }

    private fun seedQueueIfEmpty() {
        viewModelScope.launch {
            val currentQueue = repository.queue.first()
            val alreadySeeded = prefsRepo.hasSeededQueue.first()
            val hasLegacy403 = currentQueue.any {
                it.url.contains("commondatastorage.googleapis.com/gtv-videos-bucket/sample")
            }
            if ((!alreadySeeded && currentQueue.isEmpty()) || hasLegacy403) {
                repository.replaceQueue(SampleStreams.items.take(3))
                prefsRepo.setHasSeededQueue(true)
            } else if (!alreadySeeded && currentQueue.isNotEmpty()) {
                prefsRepo.setHasSeededQueue(true)
            }
            repository.watchHistory.first()
                .filter { it.url.contains("commondatastorage.googleapis.com/gtv-videos-bucket/sample") }
                .forEach { repository.deleteHistory(it.url) }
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
                    pendingPlayRequest?.let { (video, expand, resumeMs) ->
                        pendingPlayRequest = null
                        playVideo(video, expand, resumeMs)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to connect MediaController", e)
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = viewModelScope.launch {
            while (isActive) {
                val player = activeController
                if (player != null && _uiState.value.currentVideo != null) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
                    val buf = player.bufferedPosition.coerceAtLeast(0L)
                    _uiState.update {
                        it.copy(
                            currentPositionMs = pos,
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
                delay(250L)
            }
        }
    }

    fun playVideo(video: VideoItem, expandPlayer: Boolean = true, autoResumeMs: Long? = null) {
        val player = activeController ?: run {
            pendingPlayRequest = Triple(video, expandPlayer, autoResumeMs)
            _uiState.update {
                it.copy(
                    currentVideo = video,
                    isPlayerExpanded = expandPlayer,
                    playbackError = null,
                    isBuffering = true,
                    isScreenLocked = false
                )
            }
            connectToService()
            return
        }
        viewModelScope.launch {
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

            val mediaItem = MediaItem.Builder()
                .setMediaId(video.id)
                .setUri(Uri.parse(video.url))
                .apply {
                    val inferredMime = when {
                        !video.mimeType.isNullOrBlank() -> video.mimeType
                        video.url.contains(".m3u8", ignoreCase = true) -> MimeTypes.APPLICATION_M3U8
                        video.url.contains(".mp4", ignoreCase = true) -> MimeTypes.VIDEO_MP4
                        else -> null
                    }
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

            player.setMediaItem(mediaItem)
            if (autoResumeMs != null && autoResumeMs > 0L) {
                player.seekTo(autoResumeMs)
            }
            val normalSpeed = speedBeforeTemp2x
            player.playbackParameters = PlaybackParameters(normalSpeed)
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
            // Ensure video is recorded in Watch History immediately
            repository.savePlaybackProgress(video, autoResumeMs ?: 0L, 0L)
        }
    }

    fun retryCurrentVideo() {
        val current = _uiState.value.currentVideo ?: return
        playVideo(current, expandPlayer = _uiState.value.isPlayerExpanded, autoResumeMs = _uiState.value.currentPositionMs)
    }

    fun openCustomUrl(urlInput: String, titleInput: String) {
        val cleanUrl = urlInput.trim()
        if (cleanUrl.isBlank()) return
        val title = titleInput.trim().ifBlank {
            Uri.parse(cleanUrl).lastPathSegment?.substringBefore("?")?.ifBlank { "Network Stream" }
                ?: "Network Stream"
        }
        val isHls = cleanUrl.contains(".m3u8", ignoreCase = true)
        val item = VideoItem(
            id = "url_${UUID.randomUUID()}",
            title = title,
            url = cleanUrl,
            isLocalFile = false,
            mimeType = if (isHls) MimeTypes.APPLICATION_M3U8 else null,
            category = if (isHls) "HLS • URL" else "Stream • URL",
            isHls = isHls
        )
        playVideo(item, expandPlayer = true)
    }

    fun openLocalVideoUri(uri: Uri) {
        val name = queryDisplayName(uri) ?: "Local Video"
        val item = VideoItem(
            id = "local_${uri.toString().hashCode()}",
            title = name,
            url = uri.toString(),
            isLocalFile = true,
            category = "Local File",
            isHls = false
        )
        playVideo(item, expandPlayer = true)
    }

    fun addLocalVideoToQueue(uri: Uri) {
        val name = queryDisplayName(uri) ?: "Local Video"
        val item = VideoItem(
            id = "local_${uri.toString().hashCode()}_${System.currentTimeMillis()}",
            title = name,
            url = uri.toString(),
            isLocalFile = true,
            category = "Local File",
            isHls = false
        )
        addToQueue(item)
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
        activeController?.seekTo(pos)
        _uiState.update { it.copy(resumePromptPositionMs = null, currentPositionMs = pos) }
    }

    fun dismissResumePrompt() {
        _uiState.update { it.copy(resumePromptPositionMs = null) }
    }

    fun togglePlayPause() {
        val player = activeController ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekBy(deltaMs: Long) {
        val player = activeController ?: return
        val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, dur)
        player.seekTo(target)
        _uiState.update { it.copy(currentPositionMs = target) }
        refreshActiveSubtitleText()
    }

    fun seekTo(positionMs: Long) {
        val player = activeController ?: return
        val target = positionMs.coerceAtLeast(0L)
        player.seekTo(target)
        _uiState.update { it.copy(currentPositionMs = target) }
        refreshActiveSubtitleText()
    }

    fun setPlaybackSpeed(speed: Float) {
        speedBeforeTemp2x = speed
        activeController?.playbackParameters = PlaybackParameters(speed)
        _uiState.update { it.copy(playbackSpeed = speed, isTemp2xActive = false) }
    }

    fun startTemp2xSpeed() {
        if (_uiState.value.isTemp2xActive) return
        speedBeforeTemp2x = _uiState.value.playbackSpeed
        activeController?.playbackParameters = PlaybackParameters(2.0f)
        _uiState.update { it.copy(isTemp2xActive = true, playbackSpeed = 2.0f) }
    }

    fun stopTemp2xSpeed() {
        if (!_uiState.value.isTemp2xActive) return
        val restore = speedBeforeTemp2x
        activeController?.playbackParameters = PlaybackParameters(restore)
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
        activeController?.stop()
        activeController?.clearMediaItems()
        _uiState.update {
            it.copy(
                currentVideo = null,
                isPlayerExpanded = false,
                isPlaying = false,
                currentPositionMs = 0L,
                durationMs = 0L
            )
        }
    }

    fun toggleCastPreviewMode(active: Boolean) {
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
        _uiState.update { it.copy(volumeLevel = next) }
    }

    fun setVolumeExact(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val targetIndex = (clamped * maxVol).roundToInt().coerceIn(0, maxVol)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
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
                activeController?.pause()
                _uiState.update {
                    it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepRemainingSeconds = null)
                }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setAutoPlayNext(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoPlayNext(enabled) }
    }

    fun cycleRepeatMode() {
        viewModelScope.launch { prefsRepo.setRepeatMode(repeatMode.value.next()) }
    }

    fun cacheVideoOffline(video: VideoItem) {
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
        syncPlayerSnapshot()
        _uiState.update { it.copy(volumeLevel = readSystemVolumeFraction()) }
    }

    private fun handleVideoEnded() {
        saveCurrentProgressNow()
        if (_uiState.value.sleepTimerOption == SleepTimerOption.END_OF_VIDEO) {
            activeController?.pause()
            _uiState.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, isPlaying = false) }
            return
        }
        when (repeatMode.value) {
            RepeatModeOption.REPEAT_ONE -> {
                activeController?.seekTo(0L)
                activeController?.play()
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
        val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        val pos = player.currentPosition.coerceAtLeast(0L)
        val remote = player.deviceInfo.playbackType == DeviceInfo.PLAYBACK_TYPE_REMOTE
        val routeName = if (remote) resolveActiveCastDeviceName() else null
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
        val player = activeController ?: return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: _uiState.value.durationMs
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

    override fun onCleared() {
        saveCurrentProgressNow()
        positionTickerJob?.cancel()
        sleepTimerJob?.cancel()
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
