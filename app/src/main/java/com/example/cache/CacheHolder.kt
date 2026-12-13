package com.example.cache

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadHelper
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.example.data.model.StreamUrlHelper
import com.example.data.model.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

data class DownloadSnapshot(
    val contentId: String,
    val title: String,
    val state: Int,
    val percentDownloaded: Float,
    val bytesDownloaded: Long,
    val contentLength: Long
) {
    val isCompleted: Boolean
        @OptIn(UnstableApi::class)
        get() = state == Download.STATE_COMPLETED

    val isDownloading: Boolean
        @OptIn(UnstableApi::class)
        get() = state == Download.STATE_DOWNLOADING || state == Download.STATE_QUEUED
}

@OptIn(UnstableApi::class)
object CacheHolder {
    const val DOWNLOAD_NOTIFICATION_CHANNEL_ID = "yourview_offline_downloads"
    private const val TAG = "CacheHolder"

    @Volatile
    private var databaseProvider: StandaloneDatabaseProvider? = null

    @Volatile
    private var downloadCache: SimpleCache? = null

    @Volatile
    private var downloadManager: DownloadManager? = null

    @Volatile
    private var downloadNotificationHelper: DownloadNotificationHelper? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _downloads = MutableStateFlow<Map<String, DownloadSnapshot>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadSnapshot>> = _downloads.asStateFlow()

    private val _totalCacheBytes = MutableStateFlow(0L)
    val totalCacheBytes: StateFlow<Long> = _totalCacheBytes.asStateFlow()

    @Volatile
    private var pollingJob: Job? = null

    fun getDatabaseProvider(context: Context): StandaloneDatabaseProvider {
        return databaseProvider ?: synchronized(this) {
            databaseProvider ?: StandaloneDatabaseProvider(context.applicationContext).also {
                databaseProvider = it
            }
        }
    }

    fun getDownloadCache(context: Context): Cache {
        return downloadCache ?: synchronized(this) {
            downloadCache ?: run {
                val downloadDirectory = File(context.applicationContext.filesDir, "offline_media_cache")
                if (!downloadDirectory.exists()) downloadDirectory.mkdirs()
                SimpleCache(downloadDirectory, NoOpCacheEvictor(), getDatabaseProvider(context)).also {
                    downloadCache = it
                }
            }
        }
    }

    fun getHttpDataSourceFactory(): DefaultHttpDataSource.Factory {
        return DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 ExoPlayerLib/Media3")
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)
    }

    fun getReadOnlyCacheDataSourceFactory(context: Context): DataSource.Factory {
        val upstreamFactory = DefaultDataSource.Factory(
            context.applicationContext,
            getHttpDataSourceFactory()
        )
        return CacheDataSource.Factory()
            .setCache(getDownloadCache(context))
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setCacheWriteDataSinkFactory(null)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun getDownloadNotificationHelper(context: Context): DownloadNotificationHelper {
        return downloadNotificationHelper ?: synchronized(this) {
            downloadNotificationHelper ?: DownloadNotificationHelper(
                context.applicationContext,
                DOWNLOAD_NOTIFICATION_CHANNEL_ID
            ).also { downloadNotificationHelper = it }
        }
    }

    fun getDownloadManager(context: Context): DownloadManager {
        return downloadManager ?: synchronized(this) {
            downloadManager ?: run {
                val appCtx = context.applicationContext
                val manager = DownloadManager(
                    appCtx,
                    getDatabaseProvider(appCtx),
                    getDownloadCache(appCtx),
                    getHttpDataSourceFactory(),
                    Executors.newFixedThreadPool(2)
                ).apply {
                    maxParallelDownloads = 2
                }
                manager.addListener(object : DownloadManager.Listener {
                    override fun onDownloadChanged(
                        downloadManager: DownloadManager,
                        download: Download,
                        finalException: Exception?
                    ) {
                        scope.launch { refreshSnapshots(appCtx, downloadManager) }
                    }

                    override fun onDownloadRemoved(
                        downloadManager: DownloadManager,
                        download: Download
                    ) {
                        scope.launch { refreshSnapshots(appCtx, downloadManager) }
                    }
                })
                downloadManager = manager
                scope.launch { refreshSnapshots(appCtx, manager) }
                manager
            }
        }
    }

    private fun ensurePollingWhileActive(context: Context, manager: DownloadManager) {
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            while (isActive) {
                delay(800)
                val hasActive = refreshSnapshots(context, manager)
                if (!hasActive) break
            }
        }
    }

    private fun refreshSnapshots(context: Context, manager: DownloadManager): Boolean {
        val map = linkedMapOf<String, DownloadSnapshot>()
        var hasActive = false
        val cursor = manager.downloadIndex.getDownloads()
        cursor.use {
            while (it.moveToNext()) {
                val dl = it.download
                if (dl.state == Download.STATE_DOWNLOADING ||
                    dl.state == Download.STATE_QUEUED ||
                    dl.state == Download.STATE_RESTARTING
                ) {
                    hasActive = true
                }
                val title = dl.request.data.toString(Charsets.UTF_8).ifBlank { dl.request.id }
                map[dl.request.id] = DownloadSnapshot(
                    contentId = dl.request.id,
                    title = title,
                    state = dl.state,
                    percentDownloaded = dl.percentDownloaded.coerceIn(0f, 100f),
                    bytesDownloaded = dl.bytesDownloaded,
                    contentLength = dl.contentLength
                )
            }
        }
        _downloads.value = map
        _totalCacheBytes.value = getDownloadCache(context).cacheSpace
        if (hasActive) {
            ensurePollingWhileActive(context, manager)
        }
        return hasActive
    }

    fun cacheVideo(context: Context, video: VideoItem) {
        if (video.isLocalFile || video.url.isBlank()) return
        val appContext = context.applicationContext
        val manager = getDownloadManager(appContext)
        val uri = Uri.parse(video.url)
        val titleBytes = video.title.toByteArray(Charsets.UTF_8)
        val inferredMime = StreamUrlHelper.inferMimeType(video.url, video.mimeType)

        if (inferredMime == MimeTypes.APPLICATION_M3U8 ||
            inferredMime == MimeTypes.APPLICATION_MPD ||
            inferredMime == MimeTypes.APPLICATION_SS
        ) {
            val mediaItem = MediaItem.Builder()
                .setUri(uri)
                .setMimeType(inferredMime)
                .build()
            val helper = DownloadHelper.forMediaItem(
                appContext,
                mediaItem,
                DefaultRenderersFactory(appContext),
                getHttpDataSourceFactory()
            )
            helper.prepare(object : DownloadHelper.Callback {
                override fun onPrepared(helper: DownloadHelper, tracksInfoAvailable: Boolean) {
                    val request = helper.getDownloadRequest(video.url, titleBytes)
                    DownloadService.sendAddDownload(
                        appContext,
                        OfflineDownloadService::class.java,
                        request,
                        false
                    )
                    ensurePollingWhileActive(appContext, manager)
                    helper.release()
                }

                override fun onPrepareError(helper: DownloadHelper, e: IOException) {
                    Log.w(TAG, "Adaptive stream prepare error, falling back to direct request", e)
                    val fallbackRequest = DownloadRequest.Builder(video.url, uri)
                        .setMimeType(inferredMime)
                        .setData(titleBytes)
                        .build()
                    DownloadService.sendAddDownload(
                        appContext,
                        OfflineDownloadService::class.java,
                        fallbackRequest,
                        false
                    )
                    ensurePollingWhileActive(appContext, manager)
                    helper.release()
                }
            })
        } else {
            val request = DownloadRequest.Builder(video.url, uri)
                .setMimeType(inferredMime ?: MimeTypes.VIDEO_MP4)
                .setData(titleBytes)
                .build()
            DownloadService.sendAddDownload(
                appContext,
                OfflineDownloadService::class.java,
                request,
                false
            )
            ensurePollingWhileActive(appContext, manager)
        }
    }

    fun removeCachedVideo(context: Context, contentId: String) {
        DownloadService.sendRemoveDownload(
            context.applicationContext,
            OfflineDownloadService::class.java,
            contentId,
            false
        )
    }

    fun clearAllCachedVideos(context: Context) {
        DownloadService.sendRemoveAllDownloads(
            context.applicationContext,
            OfflineDownloadService::class.java,
            false
        )
    }
}
