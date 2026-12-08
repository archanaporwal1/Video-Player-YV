package com.example.data.local

import com.example.data.model.VideoItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class MediaRepository(private val dao: MediaDao) {

    val watchHistory: Flow<List<WatchHistoryEntity>> = dao.observeHistory()

    val queue: Flow<List<VideoItem>> = dao.observeQueue().map { entities ->
        entities.map { entity ->
            VideoItem(
                id = entity.id,
                title = entity.title,
                url = entity.url,
                isLocalFile = entity.isLocalFile,
                mimeType = entity.mimeType,
                durationLabel = entity.durationLabel,
                artworkUrl = entity.artworkUrl,
                category = entity.category
            )
        }
    }

    val localVideos: Flow<List<LocalVideoEntity>> = dao.observeLocalVideos()

    suspend fun savePlaybackProgress(
        video: VideoItem,
        positionMs: Long,
        durationMs: Long
    ) {
        if (video.url.isBlank()) return
        dao.upsertHistory(
            WatchHistoryEntity(
                url = video.url,
                title = video.title,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                artworkUrl = video.artworkUrl,
                isLocalFile = video.isLocalFile,
                mimeType = video.mimeType,
                lastPlayedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getSavedPosition(url: String): WatchHistoryEntity? = dao.getHistoryForUrl(url)

    suspend fun deleteHistory(url: String) = dao.deleteHistory(url)

    suspend fun clearHistory() = dao.clearHistory()

    suspend fun saveLocalVideo(video: LocalVideoEntity) {
        if (video.url.isBlank()) return
        dao.upsertLocalVideo(video)
    }

    suspend fun deleteLocalVideo(url: String) = dao.deleteLocalVideo(url)

    suspend fun clearLocalVideos() = dao.clearLocalVideos()

    suspend fun addToQueue(video: VideoItem, order: Int) {
        dao.upsertQueueItem(
            QueueItemEntity(
                id = video.id,
                url = video.url,
                title = video.title,
                artworkUrl = video.artworkUrl,
                mimeType = video.mimeType,
                isLocalFile = video.isLocalFile,
                durationLabel = video.durationLabel,
                category = video.category,
                sortOrder = order
            )
        )
    }

    suspend fun replaceQueue(items: List<VideoItem>) {
        dao.clearQueue()
        dao.upsertQueueItems(
            items.mapIndexed { index, video ->
                QueueItemEntity(
                    id = video.id,
                    url = video.url,
                    title = video.title,
                    artworkUrl = video.artworkUrl,
                    mimeType = video.mimeType,
                    isLocalFile = video.isLocalFile,
                    durationLabel = video.durationLabel,
                    category = video.category,
                    sortOrder = index
                )
            }
        )
    }

    suspend fun removeFromQueue(id: String) = dao.deleteQueueItem(id)

    suspend fun clearQueue() = dao.clearQueue()
}
