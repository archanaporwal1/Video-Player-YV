package com.example.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import coil.compose.AsyncImage
import com.example.media.SafeCastRouteButton
import com.example.data.model.AspectRatioMode
import com.example.data.model.SleepTimerOption
import com.example.data.model.SubtitleStyleConfig
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TealAccent
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

enum class GestureFeedbackType {
    BRIGHTNESS, VOLUME, SEEK_BACK, SEEK_FORWARD
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    player: Player?,
    youtubeController: YouTubePlayerController,
    youtubeStartMs: Long,
    uiState: PlayerUiState,
    subtitleStyle: SubtitleStyleConfig,
    onCollapse: () -> Unit,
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
    onOpenSubtitles: () -> Unit,
    onOpenSpeedSleep: () -> Unit,
    onOpenCastSheet: () -> Unit,
    onOpenCastHelp: () -> Unit,
    onToggleCastPreview: (Boolean) -> Unit,
    onPlayNext: () -> Unit,
    onPlayPrev: () -> Unit,
    onRetry: () -> Unit,
    onAcceptResume: () -> Unit,
    onDismissResume: () -> Unit,
    onToggleSubtitlesEnabled: () -> Unit,
    onYouTubeReady: () -> Unit,
    onYouTubeStateChanged: (Boolean, Boolean, Boolean) -> Unit,
    onYouTubeProgress: (Long, Long) -> Unit,
    onYouTubeError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }

    var hudVisible by remember { mutableStateOf(true) }
    var interactionNonce by remember { mutableIntStateOf(0) }
    var activeFeedback by remember { mutableStateOf<GestureFeedbackType?>(null) }
    var feedbackNonce by remember { mutableIntStateOf(0) }
    var videoBounds by remember { mutableStateOf<IntRect?>(null) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableFloatStateOf(0f) }
    var horizontalSeekTargetMs by remember { mutableStateOf<Long?>(null) }
    var horizontalSeekDeltaMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(uiState.currentVideo?.id) {
        isScrubbing = false
        horizontalSeekTargetMs = null
        horizontalSeekDeltaMs = 0L
    }

    BackHandler(enabled = !uiState.isInPipMode) {
        when {
            uiState.isScreenLocked -> Unit // Ignore accidental back while touch locked
            uiState.isLandscapeFullscreen -> onToggleLandscape()
            else -> onCollapse()
        }
    }

    // Auto-hide HUD after 3 seconds of inactivity while playing
    LaunchedEffect(hudVisible, uiState.isPlaying, interactionNonce, uiState.isScreenLocked, uiState.playbackError) {
        if (hudVisible && uiState.isPlaying && !uiState.isScreenLocked && !uiState.isCastingRemote && uiState.playbackError == null) {
            delay(3_000L)
            hudVisible = false
        }
    }

    // Auto-clear gesture feedback overlay
    LaunchedEffect(activeFeedback, feedbackNonce) {
        if (activeFeedback != null) {
            delay(950L)
            activeFeedback = null
        }
    }

    // Apply window brightness cleanly while player is expanded
    DisposableEffect(activity, uiState.brightnessLevel) {
        val window = activity?.window
        if (window != null) {
            val lp = window.attributes
            lp.screenBrightness = uiState.brightnessLevel.coerceIn(0.05f, 1.0f)
            window.attributes = lp
        }
        onDispose {
            if (window != null) {
                val lp = window.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = lp
            }
        }
    }

    // Manage landscape orientation & immersive system bars
    DisposableEffect(activity, uiState.isLandscapeFullscreen, uiState.isInPipMode) {
        val act = activity
        val win = act?.window
        val controller = if (win != null) WindowCompat.getInsetsController(win, view) else null

        if (act != null && !uiState.isInPipMode) {
            if (uiState.isLandscapeFullscreen) {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller?.hide(WindowInsetsCompat.Type.systemBars())
                controller?.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (act != null && !act.isChangingConfigurations) {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    val contentScale = when (uiState.aspectRatioMode) {
        AspectRatioMode.FIT -> ContentScale.Fit
        AspectRatioMode.FILL -> ContentScale.Crop
        AspectRatioMode.STRETCH -> ContentScale.FillBounds
        AspectRatioMode.RATIO_16_9 -> ContentScale.Fit
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (uiState.isCastingRemote && !uiState.isInPipMode) {
            // Smart TV Casting Mobile Remote View
            CastRemoteView(
                uiState = uiState,
                subtitleEnabled = subtitleStyle.enabled,
                onCollapse = onCollapse,
                onTogglePlayPause = onTogglePlayPause,
                onSeekBy = onSeekBy,
                onSeekTo = onSeekTo,
                onSetVolumeExact = onSetVolumeExact,
                onToggleSubtitles = onToggleSubtitlesEnabled,
                onDisconnectRemote = { onToggleCastPreview(false) },
                onOpenCastSheet = onOpenCastSheet,
                onOpenCastHelp = onOpenCastHelp
            )
        } else {
            // Video Surface + Gesture Canvas
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        val pos = coords.localToWindow(androidx.compose.ui.geometry.Offset.Zero)
                        videoBounds = IntRect(
                            pos.x.roundToInt(),
                            pos.y.roundToInt(),
                            (pos.x + coords.size.width).roundToInt(),
                            (pos.y + coords.size.height).roundToInt()
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                val videoModifier = if (uiState.aspectRatioMode == AspectRatioMode.RATIO_16_9) {
                    val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else 16f / 9f
                    if (containerRatio > 16f / 9f) {
                        Modifier
                            .fillMaxHeight()
                            .aspectRatio(16f / 9f)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    }
                } else {
                    Modifier.fillMaxSize()
                }

                val activeVideo = uiState.currentVideo
                val ytId = activeVideo?.youtubeVideoId
                if (activeVideo?.isYouTube == true && !ytId.isNullOrBlank()) {
                    YouTubePlayerView(
                        videoId = ytId,
                        startPositionMs = youtubeStartMs,
                        aspectRatioMode = uiState.aspectRatioMode,
                        controller = youtubeController,
                        onReady = onYouTubeReady,
                        onStateChanged = onYouTubeStateChanged,
                        onProgress = onYouTubeProgress,
                        onError = { _, msg -> onYouTubeError(msg) },
                        modifier = videoModifier
                    )
                } else {
                    ContentFrame(
                        player = player,
                        modifier = videoModifier,
                        contentScale = contentScale
                    )
                }

                // Smooth poster cover while YouTube IFrame initializes at 00:00
                if (activeVideo?.isYouTube == true &&
                    uiState.isBuffering &&
                    uiState.currentPositionMs == 0L &&
                    uiState.playbackError == null &&
                    activeVideo.artworkUrl.isNotBlank()
                ) {
                    AsyncImage(
                        model = activeVideo.artworkUrl,
                        contentDescription = activeVideo.title,
                        contentScale = ContentScale.Crop,
                        modifier = videoModifier
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.44f))
                    )
                }

                // Clean dark scrim when an embed/playback error occurs so clipped WebView HTML never leaks through
                if (uiState.playbackError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.88f))
                    )
                }

                // Simulated brightness filter overlay (only dims below 1.0f)
                val dimAlpha = ((1f - uiState.brightnessLevel) * 0.76f).coerceIn(0f, 0.76f)
                if (dimAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = dimAlpha))
                    )
                }

                // Keep gesture callbacks fresh across recompositions inside pointerInput(Unit)
                val currentOnSeekBy by rememberUpdatedState(onSeekBy)
                val currentOnSeekTo by rememberUpdatedState(onSeekTo)
                val currentOnStartTemp2x by rememberUpdatedState(onStartTemp2x)
                val currentOnStopTemp2x by rememberUpdatedState(onStopTemp2x)
                val currentOnAdjustBrightness by rememberUpdatedState(onAdjustBrightness)
                val currentOnAdjustVolume by rememberUpdatedState(onAdjustVolume)
                val currentIsTemp2x by rememberUpdatedState(uiState.isTemp2xActive)
                val currentPositionMsState by rememberUpdatedState(uiState.currentPositionMs)
                val currentDurationMsState by rememberUpdatedState(uiState.durationMs)

                // Touch Gesture Layer (disabled in PiP, when Touch Lock is active, or while error dialog is visible)
                if (!uiState.isInPipMode && !uiState.isScreenLocked && uiState.playbackError == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = {
                                        hudVisible = !hudVisible
                                        interactionNonce++
                                    },
                                    onDoubleTap = { offset ->
                                        val isLeft = offset.x < size.width / 2f
                                        if (isLeft) {
                                            currentOnSeekBy(-10_000L)
                                            activeFeedback = GestureFeedbackType.SEEK_BACK
                                        } else {
                                            currentOnSeekBy(10_000L)
                                            activeFeedback = GestureFeedbackType.SEEK_FORWARD
                                        }
                                        feedbackNonce++
                                        interactionNonce++
                                    },
                                    onLongPress = {
                                        currentOnStartTemp2x()
                                    },
                                    onPress = {
                                        tryAwaitRelease()
                                        currentOnStopTemp2x()
                                    }
                                )
                            }
                            .pointerInput(Unit) {
                                var isLeftHalf = true
                                detectVerticalDragGestures(
                                    onDragStart = { startOffset ->
                                        isLeftHalf = startOffset.x < size.width / 2f
                                    },
                                    onVerticalDrag = { _, dragAmount ->
                                        if (currentIsTemp2x) return@detectVerticalDragGestures
                                        val delta = -dragAmount / size.height.toFloat().coerceAtLeast(300f) * 1.4f
                                        if (isLeftHalf) {
                                            currentOnAdjustBrightness(delta)
                                            activeFeedback = GestureFeedbackType.BRIGHTNESS
                                        } else {
                                            currentOnAdjustVolume(delta)
                                            activeFeedback = GestureFeedbackType.VOLUME
                                        }
                                        feedbackNonce++
                                    }
                                )
                            }
                            .pointerInput(Unit) {
                                var dragOriginMs = 0L
                                var accumulatedPx = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        dragOriginMs = currentPositionMsState
                                        accumulatedPx = 0f
                                    },
                                    onHorizontalDrag = { _, dragAmount ->
                                        if (currentIsTemp2x) return@detectHorizontalDragGestures
                                        accumulatedPx += dragAmount
                                        val widthPx = size.width.toFloat().coerceAtLeast(300f)
                                        val spanMs = if (currentDurationMsState > 0L) {
                                            currentDurationMsState.coerceAtMost(120_000L)
                                        } else {
                                            90_000L
                                        }
                                        val rawDelta = ((accumulatedPx / widthPx) * spanMs).toLong()
                                        val maxPos = if (currentDurationMsState > 0L) currentDurationMsState else Long.MAX_VALUE
                                        val target = (dragOriginMs + rawDelta).coerceIn(0L, maxPos)
                                        horizontalSeekTargetMs = target
                                        horizontalSeekDeltaMs = target - dragOriginMs
                                        interactionNonce++
                                    },
                                    onDragEnd = {
                                        horizontalSeekTargetMs?.let { currentOnSeekTo(it) }
                                        horizontalSeekTargetMs = null
                                        horizontalSeekDeltaMs = 0L
                                    },
                                    onDragCancel = {
                                        horizontalSeekTargetMs = null
                                        horizontalSeekDeltaMs = 0L
                                    }
                                )
                            }
                    )
                }

                // Subtitles Overlay
                val subText = uiState.activeSubtitleText
                if (subtitleStyle.enabled && !subText.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(
                                bottom = if (uiState.isInPipMode) 8.dp else if (hudVisible) 108.dp else 28.dp,
                                start = 20.dp,
                                end = 20.dp
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = subText,
                            fontSize = if (uiState.isInPipMode) 11.sp else subtitleStyle.fontSizeSp.sp,
                            color = Color(subtitleStyle.textColorArgb.toInt()),
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = subtitleStyle.backgroundOpacity))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                if (!uiState.isInPipMode) {
                    // Long-press 2x Speed badge
                    AnimatedVisibility(
                        visible = uiState.isTemp2xActive,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                            .padding(top = 18.dp)
                    ) {
                        Surface(
                            color = GoldPrimary,
                            contentColor = ObsidianDeep,
                            shape = RoundedCornerShape(50),
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.FastForward, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("2x Speed", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    // Double-tap seek ripple & vertical swipe indicators
                    GestureOverlayIndicators(
                        activeFeedback = activeFeedback,
                        brightness = uiState.brightnessLevel,
                        volume = uiState.volumeLevel
                    )

                    // Live horizontal swipe-seek pill
                    val scrubTarget = horizontalSeekTargetMs
                    if (scrubTarget != null) {
                        val deltaSec = (horizontalSeekDeltaMs / 1000L).toInt()
                        val deltaSign = if (deltaSec >= 0) "+" else ""
                        Surface(
                            color = Color.Black.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .border(1.dp, GoldPrimary.copy(alpha = 0.6f), RoundedCornerShape(50))
                        ) {
                            Text(
                                text = "${formatDurationMs(scrubTarget)}  (${deltaSign}${deltaSec}s)",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                            )
                        }
                    }

                    // Buffering Spinner
                    if (uiState.isBuffering && uiState.playbackError == null) {
                        CircularProgressIndicator(
                            color = GoldPrimary,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(48.dp)
                        )
                    }

                    // Screen Lock subtle Unlock button
                    if (uiState.isScreenLocked) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                                .padding(16.dp)
                        ) {
                            Surface(
                                onClick = onToggleLock,
                                color = Color.Black.copy(alpha = 0.55f),
                                contentColor = GoldPrimary,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .border(1.dp, GoldPrimary.copy(alpha = 0.5f), RoundedCornerShape(50))
                                    .testTag("unlock_screen_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.LockOpen, contentDescription = "Unlock screen", modifier = Modifier.size(18.dp))
                                    Text("Unlock", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }

                    // Player Controls HUD (stays visible when playbackError != null so user can exit or Cast)
                    AnimatedVisibility(
                        visible = (hudVisible || uiState.playbackError != null) && !uiState.isScreenLocked,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        PlayerHudOverlay(
                            player = player,
                            uiState = uiState,
                            isScrubbing = isScrubbing,
                            scrubPositionMs = scrubPositionMs,
                            onScrubChange = { pos ->
                                isScrubbing = true
                                scrubPositionMs = pos
                                interactionNonce++
                            },
                            onScrubFinished = {
                                onSeekTo(scrubPositionMs.toLong())
                                isScrubbing = false
                                interactionNonce++
                            },
                            onCollapse = onCollapse,
                            onTogglePlayPause = {
                                onTogglePlayPause()
                                interactionNonce++
                            },
                            onSeekBy = {
                                onSeekBy(it)
                                interactionNonce++
                            },
                            onPlayNext = {
                                onPlayNext()
                                interactionNonce++
                            },
                            onPlayPrev = {
                                onPlayPrev()
                                interactionNonce++
                            },
                            onCycleAspectRatio = {
                                onCycleAspectRatio()
                                interactionNonce++
                            },
                            onToggleLock = {
                                onToggleLock()
                            },
                            onToggleLandscape = {
                                onToggleLandscape()
                                interactionNonce++
                            },
                            onEnterPip = { onEnterPip(videoBounds) },
                            onOpenSubtitles = {
                                onOpenSubtitles()
                                interactionNonce++
                            },
                            onOpenSpeedSleep = {
                                onOpenSpeedSleep()
                                interactionNonce++
                            },
                            onOpenCastSheet = {
                                onOpenCastSheet()
                                interactionNonce++
                            },
                            onOpenRemotePreview = { onToggleCastPreview(true) }
                        )
                    }

                    // Clean, Non-Overlapping Playback Error Recovery Card (rendered above HUD)
                    if (uiState.playbackError != null) {
                        Surface(
                            color = ObsidianElevated,
                            shape = RoundedCornerShape(20.dp),
                            shadowElevation = 10.dp,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp)
                                .widthIn(max = 400.dp)
                                .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                                .testTag("playback_error_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val errorVideo = uiState.currentVideo
                                Text(
                                    text = if (errorVideo?.isYouTube == true) "Playback Restricted" else "Unable to Play URL",
                                    color = GoldPrimary,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = uiState.playbackError,
                                    color = Color.White.copy(alpha = 0.9f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = onRetry,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = GoldPrimary,
                                            contentColor = ObsidianDeep
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("error_retry_button")
                                    ) {
                                        Text("Retry")
                                    }
                                    OutlinedButton(
                                        onClick = onPlayNext,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("error_next_button")
                                    ) {
                                        Text("Next Video", color = Color.White)
                                    }
                                }
                                if (errorVideo?.isYouTube == true) {
                                    FilledTonalButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(errorVideo.url))
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("error_open_youtube_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Open in YouTube")
                                    }
                                } else if (errorVideo != null && !errorVideo.isLocalFile && errorVideo.url.startsWith("http", ignoreCase = true)) {
                                    FilledTonalButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(errorVideo.url))
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("error_open_browser_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Open in Browser")
                                    }
                                }
                            }
                        }
                    }

                    // "Resume from MM:SS" Prompt Banner
                    val resumePos = uiState.resumePromptPositionMs
                    if (resumePos != null) {
                        Surface(
                            color = ObsidianElevated.copy(alpha = 0.95f),
                            shape = RoundedCornerShape(16.dp),
                            shadowElevation = 8.dp,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                                .padding(horizontal = 16.dp, vertical = 92.dp)
                                .border(1.dp, GoldPrimary.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Resume from ${formatDurationMs(resumePos)}?",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Saved watch progress found",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.7f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(onClick = onDismissResume) {
                                        Text("Start Over", color = Color.White.copy(alpha = 0.8f))
                                    }
                                    Button(
                                        onClick = onAcceptResume,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = GoldPrimary,
                                            contentColor = ObsidianDeep
                                        ),
                                        modifier = Modifier.testTag("resume_playback_button")
                                    ) {
                                        Text("Resume")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun PlayerHudOverlay(
    player: Player?,
    uiState: PlayerUiState,
    isScrubbing: Boolean,
    scrubPositionMs: Float,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onPlayNext: () -> Unit,
    onPlayPrev: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleLandscape: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenSpeedSleep: () -> Unit,
    onOpenCastSheet: () -> Unit,
    onOpenRemotePreview: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.72f),
                        Color.Transparent,
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.82f)
                    )
                )
            )
    ) {
        // Top Control Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onCollapse,
                modifier = Modifier.testTag("player_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Minimize player",
                    tint = Color.White
                )
            }

            Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(
                    text = uiState.currentVideo?.title ?: "Video Player-YV",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = uiState.currentVideo?.category ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldPrimary
                    )
                    if (uiState.sleepRemainingSeconds != null || uiState.sleepTimerOption == SleepTimerOption.END_OF_VIDEO) {
                        val timerLabel = if (uiState.sleepTimerOption == SleepTimerOption.END_OF_VIDEO) {
                            "Sleep: End"
                        } else {
                            val sec = uiState.sleepRemainingSeconds ?: 0
                            String.format(java.util.Locale.US, "Sleep %02d:%02d", sec / 60, sec % 60)
                        }
                        Text(
                            text = "• $timerLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = TealAccent
                        )
                    }
                }
            }

            // One-tap Smart TV Cast Sheet button + TV Remote button
            SafeCastRouteButton(
                isCasting = uiState.isCastingRemote,
                onFallbackClick = onOpenCastSheet,
                tint = if (uiState.isCastingRemote) TealAccent else Color.White,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_cast_route_button")
            )

            IconButton(
                onClick = onOpenRemotePreview,
                modifier = Modifier.testTag("player_tv_remote_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tv,
                    contentDescription = "TV Remote Control",
                    tint = Color.White
                )
            }

            IconButton(
                onClick = onEnterPip,
                modifier = Modifier.testTag("player_pip_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PictureInPictureAlt,
                    contentDescription = "Picture in Picture",
                    tint = Color.White
                )
            }

            IconButton(
                onClick = onToggleLock,
                modifier = Modifier.testTag("player_lock_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Lock touch controls",
                    tint = Color.White
                )
            }
        }

        // Center Transport Controls (suppressed when an error card is visible so buttons never collide)
        if (uiState.playbackError == null) {
            Row(
                modifier = Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onPlayPrev,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous video",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                IconButton(
                    onClick = { onSeekBy(-10_000L) },
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("player_rewind_10_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay10,
                        contentDescription = "Rewind 10 seconds",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }

                FilledIconButton(
                    onClick = onTogglePlayPause,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = GoldPrimary,
                        contentColor = ObsidianDeep
                    ),
                    modifier = Modifier
                        .size(68.dp)
                        .testTag("player_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (uiState.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(38.dp)
                    )
                }

                IconButton(
                    onClick = { onSeekBy(10_000L) },
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("player_forward_10_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forward10,
                        contentDescription = "Forward 10 seconds",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }

                IconButton(
                    onClick = onPlayNext,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next video",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        // Bottom Controls & Seek Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            val totalDuration = uiState.durationMs.coerceAtLeast(1L)
            val displayPosition = if (isScrubbing) scrubPositionMs.toLong() else uiState.currentPositionMs

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatDurationMs(displayPosition),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
                Slider(
                    value = displayPosition.toFloat().coerceIn(0f, totalDuration.toFloat()),
                    onValueChange = onScrubChange,
                    onValueChangeFinished = onScrubFinished,
                    valueRange = 0f..totalDuration.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = GoldPrimary,
                        activeTrackColor = GoldPrimary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                )
                Text(
                    text = if (uiState.durationMs > 0L) formatDurationMs(uiState.durationMs) else "--:--",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }

            // Utility Pill Row (fills width cleanly and scrolls safely on ultra-narrow viewports)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val minRowWidth = maxWidth
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .widthIn(min = minRowWidth),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(
                            onClick = onOpenSpeedSleep,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("player_speed_sleep_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = null,
                                tint = GoldPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("${uiState.playbackSpeed}x", color = Color.White, maxLines = 1)
                        }

                        TextButton(
                            onClick = onOpenSubtitles,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("player_subtitles_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Subtitles,
                                contentDescription = null,
                                tint = GoldPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Subtitles", color = Color.White, maxLines = 1)
                        }

                        TextButton(
                            onClick = onOpenSpeedSleep,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = null,
                                tint = TealAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (uiState.sleepTimerOption == SleepTimerOption.OFF) "Sleep" else uiState.sleepTimerOption.label,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = onCycleAspectRatio,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("player_aspect_ratio_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AspectRatio,
                                contentDescription = "Cycle aspect ratio",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(uiState.aspectRatioMode.label, color = Color.White, maxLines = 1)
                        }

                        IconButton(
                            onClick = onToggleLandscape,
                            modifier = Modifier.testTag("player_fullscreen_rotate_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isLandscapeFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = "Toggle landscape fullscreen",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GestureOverlayIndicators(
    activeFeedback: GestureFeedbackType?,
    brightness: Float,
    volume: Float
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Left Double-Tap Ripple
        AnimatedVisibility(
            visible = activeFeedback == GestureFeedbackType.SEEK_BACK,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 32.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = CircleShape,
                modifier = Modifier
                    .size(92.dp)
                    .border(2.dp, GoldPrimary.copy(alpha = 0.7f), CircleShape)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.FastRewind, contentDescription = null, tint = GoldPrimary)
                    Text("-10s", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Right Double-Tap Ripple
        AnimatedVisibility(
            visible = activeFeedback == GestureFeedbackType.SEEK_FORWARD,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 32.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = CircleShape,
                modifier = Modifier
                    .size(92.dp)
                    .border(2.dp, GoldPrimary.copy(alpha = 0.7f), CircleShape)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.FastForward, contentDescription = null, tint = GoldPrimary)
                    Text("+10s", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Left Brightness Pill
        AnimatedVisibility(
            visible = activeFeedback == GestureFeedbackType.BRIGHTNESS,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 24.dp)
        ) {
            VerticalLevelIndicator(
                icon = Icons.Rounded.BrightnessHigh,
                level = brightness,
                accentColor = GoldPrimary,
                label = "${(brightness * 100).roundToInt()}%"
            )
        }

        // Right Volume Pill
        AnimatedVisibility(
            visible = activeFeedback == GestureFeedbackType.VOLUME,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 24.dp)
        ) {
            VerticalLevelIndicator(
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                level = volume,
                accentColor = TealAccent,
                label = "${(volume * 100).roundToInt()}%"
            )
        }
    }
}

@Composable
private fun VerticalLevelIndicator(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    level: Float,
    accentColor: Color,
    label: String
) {
    Surface(
        color = Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .height(110.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = 0.2f)),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(level.coerceIn(0.05f, 1f))
                        .clip(RoundedCornerShape(4.dp))
                        .background(accentColor)
                )
            }
            Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun CastRemoteView(
    uiState: PlayerUiState,
    subtitleEnabled: Boolean,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onSetVolumeExact: (Float) -> Unit,
    onToggleSubtitles: () -> Unit,
    onDisconnectRemote: () -> Unit,
    onOpenCastSheet: () -> Unit,
    onOpenCastHelp: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF101726), ObsidianDeep)
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onCollapse) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Minimize", tint = Color.White)
            }
            Surface(
                color = TealAccent.copy(alpha = 0.16f),
                shape = RoundedCornerShape(50),
                modifier = Modifier.border(1.dp, TealAccent.copy(alpha = 0.45f), RoundedCornerShape(50))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.CastConnected, contentDescription = null, tint = TealAccent, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Casting to ${uiState.castDeviceName}",
                        style = MaterialTheme.typography.labelLarge,
                        color = TealAccent
                    )
                }
            }
            SafeCastRouteButton(
                isCasting = true,
                onFallbackClick = onOpenCastSheet,
                tint = TealAccent,
                modifier = Modifier.size(48.dp)
            )
        }

        // Artwork + Title
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.widthIn(max = 480.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(ObsidianElevated)
                    .border(1.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                val currentVid = uiState.currentVideo
                if (currentVid != null && currentVid.artworkUrl.isNotBlank()) {
                    AsyncImage(
                        model = currentVid.artworkUrl,
                        contentDescription = currentVid.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Rounded.Tv, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(56.dp))
                }
            }
            Text(
                text = uiState.currentVideo?.title ?: "No Media Selected",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Large Touch Controls + Seek + Volume Rocker
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val dur = uiState.durationMs.coerceAtLeast(1L)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatDurationMs(uiState.currentPositionMs), color = Color.White, style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = uiState.currentPositionMs.toFloat().coerceIn(0f, dur.toFloat()),
                    onValueChange = { onSeekTo(it.toLong()) },
                    valueRange = 0f..dur.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = GoldPrimary,
                        activeTrackColor = GoldPrimary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                Text(
                    if (uiState.durationMs > 0L) formatDurationMs(uiState.durationMs) else "--:--",
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelMedium
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledIconButton(
                    onClick = { onSeekBy(-10_000L) },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = ObsidianElevated, contentColor = Color.White),
                    modifier = Modifier.size(62.dp)
                ) {
                    Icon(Icons.Rounded.Replay10, contentDescription = "Rewind 10s", modifier = Modifier.size(30.dp))
                }

                FilledIconButton(
                    onClick = onTogglePlayPause,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = GoldPrimary, contentColor = ObsidianDeep),
                    modifier = Modifier.size(78.dp)
                ) {
                    Icon(
                        imageVector = if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (uiState.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(40.dp)
                    )
                }

                FilledIconButton(
                    onClick = { onSeekBy(10_000L) },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = ObsidianElevated, contentColor = Color.White),
                    modifier = Modifier.size(62.dp)
                ) {
                    Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10s", modifier = Modifier.size(30.dp))
                }
            }

            // Volume Rocker + Subtitle Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianElevated)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onSetVolumeExact(uiState.volumeLevel - 0.1f) }) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeDown, contentDescription = "Volume down", tint = Color.White)
                }
                Slider(
                    value = uiState.volumeLevel,
                    onValueChange = onSetVolumeExact,
                    colors = SliderDefaults.colors(thumbColor = TealAccent, activeTrackColor = TealAccent),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onSetVolumeExact(uiState.volumeLevel + 0.1f) }) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Volume up", tint = Color.White)
                }
                IconButton(onClick = onToggleSubtitles) {
                    Icon(
                        Icons.Rounded.Subtitles,
                        contentDescription = "Toggle subtitles",
                        tint = if (subtitleEnabled) GoldPrimary else Color.White.copy(alpha = 0.45f)
                    )
                }
            }

            // Informational badge explaining online URL vs local file streaming
            Surface(
                color = Color(0xFF162033),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = TealAccent, modifier = Modifier.size(20.dp))
                    Text(
                        text = if (uiState.currentVideo?.isLocalFile == true) {
                            "Local file playback: keep Video Player-YV running in the background while casting or listening."
                        } else {
                            "Online URL streaming: your TV continues streaming directly from the network even when your phone screen locks."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenCastHelp,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("TV Setup Guide", color = Color.White)
                }
                Button(
                    onClick = onDisconnectRemote,
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = ObsidianDeep),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Back to Phone View")
                }
            }
        }
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
    }
}

internal fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
