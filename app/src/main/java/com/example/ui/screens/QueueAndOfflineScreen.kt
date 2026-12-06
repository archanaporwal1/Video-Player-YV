package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.cache.DownloadSnapshot
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.DirectStreamPresets
import com.example.data.model.RepeatModeOption
import com.example.data.model.VideoItem
import com.example.ui.player.formatDurationMs

@Composable
fun QueueAndOfflineScreen(
    queue: List<VideoItem>,
    watchHistory: List<WatchHistoryEntity>,
    downloads: Map<String, DownloadSnapshot>,
    totalCacheBytes: Long,
    currentPlayingUrl: String?,
    autoPlayNext: Boolean,
    repeatMode: RepeatModeOption,
    onToggleAutoPlayNext: (Boolean) -> Unit,
    onCycleRepeatMode: () -> Unit,
    onPlayVideo: (VideoItem, Long?) -> Unit,
    onRemoveFromQueue: (String) -> Unit,
    onClearQueue: () -> Unit,
    onAddLocalToQueue: () -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    onRemoveOfflineCache: (String) -> Unit,
    onClearAllOfflineCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableIntStateOf(0) }
    val sections = listOf("Up Next", "History", "Offline")

    Column(modifier = modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            sections.forEachIndexed { index, title ->
                SegmentedButton(
                    selected = selectedSection == index,
                    onClick = { selectedSection = index },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = sections.size),
                    modifier = Modifier.testTag("section_tab_$index")
                ) {
                    Text(title)
                }
            }
        }

        when (selectedSection) {
            0 -> QueueTabContent(
                queue = queue,
                currentPlayingUrl = currentPlayingUrl,
                autoPlayNext = autoPlayNext,
                repeatMode = repeatMode,
                onToggleAutoPlayNext = onToggleAutoPlayNext,
                onCycleRepeatMode = onCycleRepeatMode,
                onPlayVideo = { onPlayVideo(it, null) },
                onRemoveFromQueue = onRemoveFromQueue,
                onClearQueue = onClearQueue,
                onAddLocalToQueue = onAddLocalToQueue
            )
            1 -> HistoryTabContent(
                history = watchHistory,
                onResume = { entry ->
                    onPlayVideo(
                        VideoItem(
                            id = "hist_${entry.url.hashCode()}",
                            title = entry.title,
                            url = entry.url,
                            isLocalFile = entry.isLocalFile,
                            mimeType = entry.mimeType,
                            artworkUrl = entry.artworkUrl,
                            category = if (entry.isLocalFile) "Local File" else "Saved Stream"
                        ),
                        entry.positionMs
                    )
                },
                onDelete = onDeleteHistoryItem,
                onClearAll = onClearHistory
            )
            else -> OfflineCacheTabContent(
                downloads = downloads.values.toList(),
                totalCacheBytes = totalCacheBytes,
                onPlayCached = { snap ->
                    val sample = DirectStreamPresets.items.firstOrNull { it.url == snap.contentId }
                    val item = sample ?: VideoItem(
                        id = "cached_${snap.contentId.hashCode()}",
                        title = snap.title,
                        url = snap.contentId,
                        category = "Cached Offline"
                    )
                    onPlayVideo(item, null)
                },
                onRemoveCache = onRemoveOfflineCache,
                onClearAll = onClearAllOfflineCache
            )
        }
    }
}

@Composable
private fun QueueTabContent(
    queue: List<VideoItem>,
    currentPlayingUrl: String?,
    autoPlayNext: Boolean,
    repeatMode: RepeatModeOption,
    onToggleAutoPlayNext: (Boolean) -> Unit,
    onCycleRepeatMode: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onRemoveFromQueue: (String) -> Unit,
    onClearQueue: () -> Unit,
    onAddLocalToQueue: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Auto-Play Next", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Automatically advance through queue",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoPlayNext,
                            onCheckedChange = onToggleAutoPlayNext,
                            modifier = Modifier.testTag("autoplay_next_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = repeatMode != RepeatModeOption.OFF,
                            onClick = onCycleRepeatMode,
                            leadingIcon = {
                                Icon(
                                    imageVector = if (repeatMode == RepeatModeOption.REPEAT_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = { Text(repeatMode.label) },
                            modifier = Modifier.testTag("repeat_mode_chip")
                        )
                        OutlinedButton(onClick = onAddLocalToQueue) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add File")
                        }
                        if (queue.isNotEmpty()) {
                            TextButton(onClick = onClearQueue) {
                                Text("Clear")
                            }
                        }
                    }
                }
            }
        }

        if (queue.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    title = "Your Up Next Queue is Empty",
                    subtitle = "Tap \"Up Next\" on any stream or add local video files to build a playlist."
                )
            }
        } else {
            items(queue, key = { it.id }) { item ->
                val isPlayingThis = item.url == currentPlayingUrl
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isPlayingThis) 1.5.dp else 1.dp,
                            color = if (isPlayingThis) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable { onPlayVideo(item) }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 76.dp, height = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (item.artworkUrl.isNotBlank()) {
                                AsyncImage(
                                    model = item.artworkUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isPlayingThis) "Now Playing • ${item.category}" else item.category,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isPlayingThis) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onRemoveFromQueue(item.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove from queue")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryTabContent(
    history: List<WatchHistoryEntity>,
    onResume: (WatchHistoryEntity) -> Unit,
    onDelete: (String) -> Unit,
    onClearAll: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (history.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Saved Watch Progress", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onClearAll) { Text("Clear History") }
                }
            }
        }

        if (history.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.History,
                    title = "No Watch History Yet",
                    subtitle = "Playback progress is saved automatically for every stream and local video so you can resume right where you left off."
                )
            }
        } else {
            items(history, key = { it.url }) { entry ->
                val progress = if (entry.durationMs > 0L) {
                    (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onResume(entry) }
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Paused at ${formatDurationMs(entry.positionMs)}" +
                                        if (entry.durationMs > 0L) " / ${formatDurationMs(entry.durationMs)}" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row {
                                IconButton(onClick = { onResume(entry) }) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { onDelete(entry.url) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete entry")
                                }
                            }
                        }
                        if (entry.durationMs > 0L) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineCacheTabContent(
    downloads: List<DownloadSnapshot>,
    totalCacheBytes: Long,
    onPlayCached: (DownloadSnapshot) -> Unit,
    onRemoveCache: (String) -> Unit,
    onClearAll: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text("Offline Media Cache", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${formatBytes(totalCacheBytes)} stored on device",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (downloads.isNotEmpty()) {
                        OutlinedButton(onClick = onClearAll) {
                            Text("Clear All")
                        }
                    }
                }
            }
        }

        if (downloads.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.DownloadDone,
                    title = "No Offline Cached Videos",
                    subtitle = "Tap \"Offline\" on any MP4 or HLS stream in the Library tab to cache it for playback without internet."
                )
            }
        } else {
            items(downloads, key = { it.contentId }) { snap ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayCached(snap) }
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.CloudDone,
                                    contentDescription = null,
                                    tint = if (snap.isCompleted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = snap.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (snap.isCompleted) {
                                            "Ready offline • ${formatBytes(snap.bytesDownloaded)}"
                                        } else {
                                            "Caching ${snap.percentDownloaded.toInt()}% • ${formatBytes(snap.bytesDownloaded)}"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row {
                                IconButton(onClick = { onPlayCached(snap) }) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play cached video")
                                }
                                IconButton(onClick = { onRemoveCache(snap.contentId) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove cached video")
                                }
                            }
                        }
                        if (!snap.isCompleted) {
                            LinearProgressIndicator(
                                progress = { (snap.percentDownloaded / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) String.format("%.2f GB", mb / 1024.0)
    else String.format("%.1f MB", mb)
}
