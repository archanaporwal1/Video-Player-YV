package com.example.media

import android.app.PendingIntent
import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.cast.CastPlayer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.cache.CacheHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var exoPlayer: ExoPlayer
    private var activePlayer: Player? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var castObserverJob: Job? = null

    override fun onCreate() {
        super.onCreate()

        val cacheDataSourceFactory = CacheHolder.getReadOnlyCacheDataSourceFactory(this)
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
        exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheDataSourceFactory, extractorsFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
            .build()

        activePlayer = exoPlayer

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(buildMediaSessionContext(), exoPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()

        // Upgrade MediaSession player to CastPlayer lazily once user initiates Cast discovery
        castObserverJob = serviceScope.launch {
            CastSupport.isCastReady.collectLatest { ready ->
                if (ready && activePlayer === exoPlayer) {
                    runCatching {
                        val castPlayer = CastPlayer.Builder(this@PlaybackService)
                            .setLocalPlayer(exoPlayer)
                            .build()
                        activePlayer = castPlayer
                        mediaSession?.setPlayer(castPlayer)
                    }.onFailure { t ->
                        Log.w(TAG, "CastPlayer upgrade skipped, continuing with ExoPlayer", t)
                    }
                }
            }
        }
    }

    /**
     * Media3's MediaSessionLegacyStub unconditionally queries `content://androidx.car.app.connection`
     * on API 33+ even on devices/emulators without Android Auto installed, causing ActivityThread to
     * log "Failed to find provider info for androidx.car.app.connection". When that provider is
     * absent, intercept that authority in-process while forwarding everything else cleanly.
     */
    private fun buildMediaSessionContext(): Context {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return this
        }
        val hasCarConnectionProvider = runCatching {
            packageManager.resolveContentProvider(CAR_CONNECTION_AUTHORITY, 0) != null
        }.getOrDefault(false)
        if (hasCarConnectionProvider) {
            return this
        }

        val realAppContext = applicationContext
        val guardedResolver: ContentResolver = runCatching {
            val provider = CarConnectionGuardProvider(realAppContext).apply {
                attachInfo(
                    realAppContext,
                    ProviderInfo().apply {
                        authority = CAR_CONNECTION_AUTHORITY
                        packageName = realAppContext.packageName
                        exported = false
                    }
                )
            }
            ContentResolver.wrap(provider)
        }.getOrElse {
            realAppContext.contentResolver
        }

        val guardedAppContext = object : ContextWrapper(realAppContext) {
            override fun getContentResolver(): ContentResolver = guardedResolver
            override fun getApplicationContext(): Context = this
        }
        return object : ContextWrapper(this) {
            override fun getApplicationContext(): Context = guardedAppContext
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        castObserverJob?.cancel()
        serviceScope.cancel()
        mediaSession?.run {
            runCatching { player.release() }
            if (activePlayer !== exoPlayer) {
                runCatching { exoPlayer.release() }
            }
            release()
            mediaSession = null
        }
        activePlayer = null
        super.onDestroy()
    }

    private class CarConnectionGuardProvider(
        private val realContext: Context
    ) : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor? {
            if (uri.authority == CAR_CONNECTION_AUTHORITY) {
                return null
            }
            return runCatching {
                realContext.contentResolver.query(uri, projection, selection, selectionArgs, sortOrder)
            }.getOrNull()
        }

        override fun call(authority: String, method: String, arg: String?, extras: Bundle?): Bundle? {
            if (authority == CAR_CONNECTION_AUTHORITY) {
                return null
            }
            return runCatching {
                val targetUri = Uri.Builder().scheme(ContentResolver.SCHEME_CONTENT).authority(authority).build()
                realContext.contentResolver.call(targetUri, method, arg, extras)
            }.getOrNull()
        }

        override fun call(method: String, arg: String?, extras: Bundle?): Bundle? = null

        override fun getType(uri: Uri): String? {
            if (uri.authority == CAR_CONNECTION_AUTHORITY) return null
            return runCatching { realContext.contentResolver.getType(uri) }.getOrNull()
        }

        override fun insert(uri: Uri, values: ContentValues?): Uri? {
            if (uri.authority == CAR_CONNECTION_AUTHORITY) return null
            return runCatching { realContext.contentResolver.insert(uri, values) }.getOrNull()
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            if (uri.authority == CAR_CONNECTION_AUTHORITY) return 0
            return runCatching {
                realContext.contentResolver.delete(uri, selection, selectionArgs)
            }.getOrDefault(0)
        }

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?
        ): Int {
            if (uri.authority == CAR_CONNECTION_AUTHORITY) return 0
            return runCatching {
                realContext.contentResolver.update(uri, values, selection, selectionArgs)
            }.getOrDefault(0)
        }
    }

    companion object {
        private const val TAG = "PlaybackService"
        private const val CAR_CONNECTION_AUTHORITY = "androidx.car.app.connection"
    }
}
