package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val url: String,
    val title: String,
    val positionMs: Long,
    val durationMs: Long,
    val artworkUrl: String = "",
    val isLocalFile: Boolean = false,
    val mimeType: String? = null,
    val lastPlayedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "queue_items")
data class QueueItemEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val artworkUrl: String = "",
    val mimeType: String? = null,
    val isLocalFile: Boolean = false,
    val durationLabel: String = "",
    val category: String = "Stream",
    val sortOrder: Int = 0
)

@Entity(tableName = "local_videos")
data class LocalVideoEntity(
    @PrimaryKey val url: String,
    val title: String,
    val mimeType: String? = null,
    val durationLabel: String = "",
    val sizeBytes: Long = 0L,
    val addedAt: Long = System.currentTimeMillis()
)
