package com.example.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Https
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DirectStreamPresets
import com.example.data.model.SleepTimerOption
import com.example.data.model.StreamUrlHelper
import com.example.data.model.SubtitleStyleConfig
import com.example.data.model.VideoItem
import com.example.data.model.extractYouTubeVideoId
import com.example.media.CastDiscoveryState
import com.example.ui.theme.TealAccent
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubtitleSettingsSheet(
    subtitleStyle: SubtitleStyleConfig,
    externalSubtitleName: String?,
    externalSubtitleCount: Int,
    embeddedTextTracks: List<TrackOptionUi>,
    embeddedAudioTracks: List<TrackOptionUi>,
    onLoadSubtitleFile: () -> Unit,
    onClearExternalSubtitle: () -> Unit,
    onSelectTrack: (TrackOptionUi) -> Unit,
    onDisableEmbeddedText: () -> Unit,
    onUpdateStyle: (SubtitleStyleConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Subtitles,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Audio & Subtitles", style = MaterialTheme.typography.titleLarge)
                }
                Switch(
                    checked = subtitleStyle.enabled,
                    onCheckedChange = { onUpdateStyle(subtitleStyle.copy(enabled = it)) },
                    modifier = Modifier.testTag("subtitle_enabled_switch")
                )
            }

            // External .srt / .vtt picker card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("External Subtitles (.srt / .vtt)", style = MaterialTheme.typography.titleSmall)
                if (externalSubtitleName != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = externalSubtitleName,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "$externalSubtitleCount cues loaded • Auto-synced",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        IconButton(onClick = onClearExternalSubtitle) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove subtitle file")
                        }
                    }
                }
                OutlinedButton(
                    onClick = onLoadSubtitleFile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("load_subtitle_file_button")
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (externalSubtitleName == null) "Load .SRT or .VTT File" else "Replace Subtitle File")
                }
            }

            // Subtitle Sync Delay (+/- 0.5s)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val offsetSeconds = subtitleStyle.syncOffsetMs / 1000.0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Subtitle Sync Delay", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = String.format(java.util.Locale.US, "%+.1fs", offsetSeconds),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            onUpdateStyle(subtitleStyle.copy(syncOffsetMs = subtitleStyle.syncOffsetMs - 500L))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("subtitle_delay_minus")
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("0.5s")
                    }
                    TextButton(
                        onClick = { onUpdateStyle(subtitleStyle.copy(syncOffsetMs = 0L)) },
                        modifier = Modifier.testTag("subtitle_delay_reset")
                    ) {
                        Text("Reset")
                    }
                    OutlinedButton(
                        onClick = {
                            onUpdateStyle(subtitleStyle.copy(syncOffsetMs = subtitleStyle.syncOffsetMs + 500L))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("subtitle_delay_plus")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("0.5s")
                    }
                }
            }

            // Appearance customization
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Font Size", style = MaterialTheme.typography.titleSmall)
                    Text("${subtitleStyle.fontSizeSp.roundToInt()}sp", style = MaterialTheme.typography.labelMedium)
                }
                Slider(
                    value = subtitleStyle.fontSizeSp,
                    onValueChange = { onUpdateStyle(subtitleStyle.copy(fontSizeSp = it)) },
                    valueRange = 13f..30f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Background Opacity", style = MaterialTheme.typography.titleSmall)
                    Text("${(subtitleStyle.backgroundOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                }
                Slider(
                    value = subtitleStyle.backgroundOpacity,
                    onValueChange = { onUpdateStyle(subtitleStyle.copy(backgroundOpacity = it)) },
                    valueRange = 0f..0.92f
                )

                Text("Subtitle Text Color", style = MaterialTheme.typography.titleSmall)
                val colors = listOf(
                    0xFFFFFFFFL to "White",
                    0xFFE5B95CL to "Gold",
                    0xFFFDE047L to "Yellow",
                    0xFF38BDF8L to "Cyan",
                    0xFF4ADE80L to "Mint"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    colors.forEach { (argb, label) ->
                        val selected = subtitleStyle.textColorArgb == argb
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(argb.toInt()))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable { onUpdateStyle(subtitleStyle.copy(textColorArgb = argb)) }
                        )
                    }
                }

                // Live Preview Pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0A0D14))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Sample Subtitle Preview • YourView",
                        fontSize = subtitleStyle.fontSizeSp.sp,
                        color = Color(subtitleStyle.textColorArgb.toInt()),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = subtitleStyle.backgroundOpacity))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (embeddedTextTracks.isNotEmpty() || embeddedAudioTracks.isNotEmpty()) {
                HorizontalDivider()
            }

            if (embeddedTextTracks.isNotEmpty()) {
                Text("Stream Caption Tracks", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = embeddedTextTracks.none { it.isSelected },
                        onClick = onDisableEmbeddedText,
                        label = { Text("Off") }
                    )
                    embeddedTextTracks.forEach { track ->
                        FilterChip(
                            selected = track.isSelected,
                            onClick = { onSelectTrack(track) },
                            label = { Text(track.label) }
                        )
                    }
                }
            }

            if (embeddedAudioTracks.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Audiotrack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Audio Tracks", style = MaterialTheme.typography.titleSmall)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    embeddedAudioTracks.forEach { track ->
                        FilterChip(
                            selected = track.isSelected,
                            onClick = { onSelectTrack(track) },
                            label = { Text(track.label) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SpeedAndSleepSheet(
    currentSpeed: Float,
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSeconds: Int?,
    onSelectSpeed: (Float) -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text("Playback Speed", style = MaterialTheme.typography.titleLarge)
            }

            val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                speeds.forEach { speed ->
                    val label = if (speed == 1.0f) "1x Normal" else "${speed}x"
                    FilterChip(
                        selected = kotlin.math.abs(currentSpeed - speed) < 0.01f,
                        onClick = { onSelectSpeed(speed) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("speed_chip_${speed}")
                    )
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(10.dp))
                    Text("Sleep Timer", style = MaterialTheme.typography.titleLarge)
                }
                if (sleepRemainingSeconds != null) {
                    val m = sleepRemainingSeconds / 60
                    val s = sleepRemainingSeconds % 60
                    Text(
                        text = String.format(java.util.Locale.US, "%02d:%02d left", m, s),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SleepTimerOption.entries.forEach { option ->
                    FilterChip(
                        selected = sleepTimerOption == option,
                        onClick = { onSelectSleepTimer(option) },
                        label = { Text(option.label) },
                        modifier = Modifier.testTag("sleep_chip_${option.name}")
                    )
                }
            }
        }
    }
}

@Composable
fun HowToConnectTvDialog(
    onOpenRemotePreview: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Tv,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = { Text("How to Connect Your TV") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GuideRow(
                    icon = Icons.Rounded.Wifi,
                    title = "1. Same Wi-Fi Network",
                    body = "Ensure your Android phone and Chromecast, Google TV, or Android TV are connected to the same Wi-Fi network."
                )
                GuideRow(
                    icon = Icons.Rounded.Cast,
                    title = "2. Tap the Cast Button",
                    body = "Tap the Cast icon in the top bar or inside the video HUD to discover nearby Smart TVs and transfer playback instantly."
                )
                GuideRow(
                    icon = Icons.Rounded.Link,
                    title = "3. Lock-Screen & Smart TV Continuity",
                    body = "Direct MP4/HLS streams play natively on your TV when your phone locks. Local videos continue via background MediaSession, and YouTube trailers can also launch directly in YouTube on TV."
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Got It")
            }
        },
        dismissButton = {
            TextButton(onClick = {
                onDismiss()
                onOpenRemotePreview()
            }) {
                Text("Open TV Remote")
            }
        }
    )
}

@Composable
private fun GuideRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(top = 2.dp)
        )
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Suppress("DEPRECATION")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OpenStreamUrlDialog(
    onPlayUrl: (url: String, title: String) -> Unit,
    onDismiss: () -> Unit
) {
    var url by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current

    val normalizedUrl = StreamUrlHelper.normalizePlayableUrl(url)
    val ytId = extractYouTubeVideoId(normalizedUrl)
    val isSupported = normalizedUrl.isNotBlank() && StreamUrlHelper.hasSupportedScheme(normalizedUrl)
    val isInsecureHttp = ytId == null && StreamUrlHelper.isCleartextHttp(normalizedUrl)
    val canPlay = isSupported && !isInsecureHttp

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open Stream or YouTube URL") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Paste any YouTube link, movie MP4, MKV, WebM, DASH (.mpd), or HLS (.m3u8) URL.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Video or YouTube URL") },
                    placeholder = { Text("https://... or youtu.be/...") },
                    isError = isInsecureHttp,
                    supportingText = when {
                        isInsecureHttp -> {
                            { Text("Unencrypted http:// is blocked for Play security. Tap \"Switch to https://\" below.") }
                        }
                        url.isNotBlank() && !isSupported -> {
                            { Text("Enter a full video link such as https://... or youtu.be/...") }
                        }
                        isSupported -> {
                            { Text("Detected: ${StreamUrlHelper.describeFormatLabel(normalizedUrl, ytId)}") }
                        }
                        else -> null
                    },
                    trailingIcon = {
                        if (url.isNotBlank()) {
                            IconButton(onClick = { url = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear URL")
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    clipboard.getText()?.text?.let { pasted ->
                                        if (pasted.isNotBlank()) url = pasted.trim()
                                    }
                                },
                                modifier = Modifier.testTag("paste_stream_url_button")
                            ) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste URL from clipboard")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stream_url_input")
                )

                if (isInsecureHttp) {
                    FilledTonalButton(
                        onClick = { url = StreamUrlHelper.upgradeToHttps(url) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upgrade_https_button")
                    ) {
                        Icon(Icons.Rounded.Https, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Switch to https://")
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title (Optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stream_title_input")
                )
                Text(
                    "Direct Test Streams (MP4 / HLS)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DirectStreamPresets.items.forEach { preset ->
                        FilterChip(
                            selected = url == preset.url,
                            onClick = {
                                url = preset.url
                                title = preset.title
                            },
                            label = { Text(preset.title) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (canPlay) {
                        onPlayUrl(normalizedUrl, title)
                        onDismiss()
                    }
                },
                enabled = canPlay,
                modifier = Modifier.testTag("play_stream_url_button")
            ) {
                Text("Play Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CastDeviceSheet(
    discoveryState: CastDiscoveryState,
    currentVideo: VideoItem?,
    isCastingRemote: Boolean,
    activeCastName: String,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onConnectRoute: (String) -> Unit,
    onDisconnect: () -> Unit,
    onOpenRemotePreview: () -> Unit,
    onOpenSystemCastSettings: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onOpenSetupGuide: () -> Unit,
    onDismiss: () -> Unit
) {
    DisposableEffect(Unit) {
        onStartDiscovery()
        onDispose { onStopDiscovery() }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("cast_device_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isCastingRemote) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                        contentDescription = null,
                        tint = if (isCastingRemote) TealAccent else MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text("Cast to Smart TV", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (discoveryState.isScanning) "Scanning Wi-Fi for nearby TVs..." else "Ready for Google Cast & Wireless Display",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(
                    onClick = onStartDiscovery,
                    modifier = Modifier.testTag("cast_rescan_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Rescan")
                }
            }

            if (discoveryState.isScanning) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }

            val connectedLabel = discoveryState.activeDeviceName ?: if (isCastingRemote) activeCastName else null
            if (connectedLabel != null) {
                Surface(
                    color = TealAccent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TealAccent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.CastConnected, contentDescription = null, tint = TealAccent)
                            Text(
                                text = "Connected to $connectedLabel",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = TealAccent
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onOpenRemotePreview()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Open TV Remote")
                            }
                            OutlinedButton(
                                onClick = onDisconnect,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Disconnect")
                            }
                        }
                    }
                }
            }

            // Live discovered Cast routes
            if (discoveryState.routes.isNotEmpty()) {
                Text("Available Wi-Fi TVs", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    discoveryState.routes.forEach { route ->
                        Surface(
                            onClick = {
                                onConnectRoute(route.id)
                                onDismiss()
                            },
                            color = if (route.isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cast_route_${route.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tv,
                                    contentDescription = null,
                                    tint = if (route.isSelected) TealAccent else MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = route.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (route.isConnecting) "Connecting..." else route.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = if (route.isSelected) "Active" else "Connect",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (route.isSelected) TealAccent else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (discoveryState.isGmsAvailable) {
                                    "No Chromecast / Google TV found yet"
                                } else {
                                    "Google Cast SDK unavailable on this device"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Make sure your phone and Smart TV share the same Wi-Fi, or use Wireless Screen Mirror below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (currentVideo?.isYouTube == true) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "YouTube Video on Smart TV",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "YouTube videos cannot stream directly through generic Chromecast receivers. Launch directly in the YouTube app to cast cleanly to your TV.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = {
                                onDismiss()
                                onOpenExternalUrl(currentVideo.url)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cast_open_youtube_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Open in YouTube TV / App")
                        }
                    }
                }
            }

            HorizontalDivider()

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenSystemCastSettings()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cast_screen_mirror_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ScreenShare, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Wireless Display / Screen Mirror")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        onOpenRemotePreview()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cast_tv_remote_preview_button")
                ) {
                    Icon(Icons.Rounded.Tv, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("TV Remote")
                }
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenSetupGuide()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cast_setup_guide_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Setup Guide")
                }
            }
        }
    }
}

