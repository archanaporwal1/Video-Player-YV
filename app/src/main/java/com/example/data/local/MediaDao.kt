package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    @Query("SELECT * FROM watch_history ORDER BY lastPlayedAt DESC")
    fun observeHistory(): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE url = :url LIMIT 1")
    suspend fun getHistoryForUrl(url: String): WatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(entry: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE url = :url")
    suspend fun deleteHistory(url: String)

    @Query("DELETE FROM watch_history")
    suspend fun clearHistory()

    @Query("SELECT * FROM queue_items ORDER BY sortOrder ASC")
    fun observeQueue(): Flow<List<QueueItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQueueItem(item: QueueItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQueueItems(items: List<QueueItemEntity>)

    @Query("DELETE FROM queue_items WHERE id = :id")
    suspend fun deleteQueueItem(id: String)

    @Query("DELETE FROM queue_items")
    suspend fun clearQueue()

    @Query("SELECT * FROM local_videos ORDER BY addedAt DESC")
    fun observeLocalVideos(): Flow<List<LocalVideoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalVideo(video: LocalVideoEntity)

    @Query("DELETE FROM local_videos WHERE url = :url")
    suspend fun deleteLocalVideo(url: String)

    @Query("DELETE FROM local_videos")
    suspend fun clearLocalVideos()
}
