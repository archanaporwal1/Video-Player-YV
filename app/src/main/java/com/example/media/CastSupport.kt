package com.example.media

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.media3.cast.Cast
import androidx.media3.common.util.UnstableApi
import androidx.mediarouter.media.MediaControlIntent
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class CastRouteUi(
    val id: String,
    val name: String,
    val description: String,
    val isSelected: Boolean,
    val isConnecting: Boolean
)

data class CastDiscoveryState(
    val routes: List<CastRouteUi> = emptyList(),
    val isScanning: Boolean = false,
    val isCastReady: Boolean = false,
    val isGmsAvailable: Boolean = false,
    val activeDeviceName: String? = null
)

/**
 * Lazily and safely probes MediaRouter & Google Cast SDK availability on demand
 * and exposes live nearby Smart TV routes for the one-tap TV Device Sheet.
 */
@OptIn(UnstableApi::class)
object CastSupport {
    private const val TAG = "CastSupport"
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _isCastReady = MutableStateFlow(false)
    val isCastReady: StateFlow<Boolean> = _isCastReady.asStateFlow()

    private val _discoveryState = MutableStateFlow(CastDiscoveryState())
    val discoveryState: StateFlow<CastDiscoveryState> = _discoveryState.asStateFlow()

    @Volatile
    private var initAttempted = false
    private var discoveryRegistered = false
    private var routeSelector: MediaRouteSelector? = null

    private val routerCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) {
            publishRoutes(router)
        }

        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) {
            publishRoutes(router)
        }

        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) {
            publishRoutes(router)
        }

        override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
            publishRoutes(router)
        }

        override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
            publishRoutes(router)
        }
    }

    fun canUseMediaRouterAndGms(context: Context): Boolean {
        val appContext = context.applicationContext
        val gmsStatus = runCatching {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(appContext)
        }.getOrDefault(ConnectionResult.SERVICE_MISSING)
        if (gmsStatus != ConnectionResult.SUCCESS) return false

        return runCatching {
            MediaRouter.getInstance(appContext)
            true
        }.getOrElse { t ->
            Log.w(TAG, "MediaRouter unavailable in this environment", t)
            false
        }
    }

    fun ensureInitializedAsync(context: Context, onReady: (() -> Unit)? = null) {
        if (_isCastReady.value) {
            onReady?.invoke()
            return
        }
        val appContext = context.applicationContext
        val gmsOk = canUseMediaRouterAndGms(appContext)
        _discoveryState.update { it.copy(isGmsAvailable = gmsOk) }
        if (!gmsOk) {
            _isCastReady.value = false
            return
        }
        if (initAttempted) return
        initAttempted = true
        runCatching {
            CastContext.getSharedInstance(appContext, ContextCompat.getMainExecutor(appContext))
                .addOnSuccessListener {
                    runCatching {
                        Cast.getSingletonInstance(appContext).initialize()
                        _isCastReady.value = true
                        _discoveryState.update { it.copy(isCastReady = true) }
                        onReady?.invoke()
                    }.onFailure { t ->
                        Log.w(TAG, "Media3 Cast initialization skipped", t)
                        _isCastReady.value = false
                    }
                }
                .addOnFailureListener { t ->
                    Log.w(TAG, "CastContext unavailable on this device", t)
                    _isCastReady.value = false
                }
        }.onFailure { t ->
            Log.w(TAG, "CastContext lookup failed", t)
            _isCastReady.value = false
        }
    }

    fun startRouteDiscovery(context: Context) {
        val appContext = context.applicationContext
        ensureInitializedAsync(appContext) {
            mainHandler.post { attachDiscoveryCallback(appContext) }
        }
        mainHandler.post {
            attachDiscoveryCallback(appContext)
        }
    }

    fun stopRouteDiscovery(context: Context) {
        val appContext = context.applicationContext
        mainHandler.post {
            if (!discoveryRegistered) return@post
            runCatching {
                MediaRouter.getInstance(appContext).removeCallback(routerCallback)
            }
            discoveryRegistered = false
            _discoveryState.update { it.copy(isScanning = false) }
        }
    }

    fun selectRoute(context: Context, routeId: String): Boolean {
        val appContext = context.applicationContext
        return runCatching {
            val router = MediaRouter.getInstance(appContext)
            val target = router.routes.firstOrNull { it.id == routeId } ?: return false
            router.selectRoute(target)
            publishRoutes(router)
            true
        }.getOrDefault(false)
    }

    fun disconnectActiveRoute(context: Context) {
        val appContext = context.applicationContext
        runCatching {
            val router = MediaRouter.getInstance(appContext)
            router.unselect(MediaRouter.UNSELECT_REASON_DISCONNECTED)
            publishRoutes(router)
        }
    }

    fun openSystemCastSettings(context: Context) {
        val intent = Intent(Settings.ACTION_CAST_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (!launched) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    private fun attachDiscoveryCallback(appContext: Context) {
        val gmsOk = canUseMediaRouterAndGms(appContext)
        _discoveryState.update { it.copy(isGmsAvailable = gmsOk) }
        if (!gmsOk) {
            _discoveryState.update { it.copy(isScanning = false, routes = emptyList()) }
            return
        }
        runCatching {
            val router = MediaRouter.getInstance(appContext)
            val selector = getOrBuildSelector()
            if (discoveryRegistered) {
                router.removeCallback(routerCallback)
            }
            router.addCallback(
                selector,
                routerCallback,
                MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY
            )
            discoveryRegistered = true
            _discoveryState.update { it.copy(isScanning = true) }
            publishRoutes(router)
        }.onFailure { t ->
            Log.w(TAG, "Unable to start MediaRouter discovery", t)
            _discoveryState.update { it.copy(isScanning = false) }
        }
    }

    private fun getOrBuildSelector(): MediaRouteSelector {
        routeSelector?.let { return it }
        return MediaRouteSelector.Builder()
            .addControlCategory(
                CastMediaControlIntent.categoryForCast(
                    CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID
                )
            )
            .addControlCategory(MediaControlIntent.CATEGORY_REMOTE_PLAYBACK)
            .addControlCategory(MediaControlIntent.CATEGORY_LIVE_VIDEO)
            .build()
            .also { routeSelector = it }
    }

    private fun publishRoutes(router: MediaRouter) {
        val selector = getOrBuildSelector()
        val selectedRoute = router.selectedRoute
        val castRoutes = router.routes
            .filter { route ->
                !route.isDefaultOrBluetooth && route.matchesSelector(selector)
            }
            .map { route ->
                CastRouteUi(
                    id = route.id,
                    name = route.name.ifBlank { "Smart TV" },
                    description = route.description?.takeIf { it.isNotBlank() } ?: "Wi-Fi Cast Receiver",
                    isSelected = route.id == selectedRoute.id,
                    isConnecting = route.connectionState == MediaRouter.RouteInfo.CONNECTION_STATE_CONNECTING
                )
            }
        val activeName = if (!selectedRoute.isDefaultOrBluetooth) {
            selectedRoute.name.takeIf { it.isNotBlank() }
        } else {
            null
        }
        _discoveryState.update {
            it.copy(
                routes = castRoutes,
                isCastReady = _isCastReady.value,
                activeDeviceName = activeName
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun SafeCastRouteButton(
    isCasting: Boolean,
    onFallbackClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    val context = LocalContext.current

    IconButton(
        onClick = {
            if (CastSupport.canUseMediaRouterAndGms(context)) {
                CastSupport.ensureInitializedAsync(context)
            }
            onFallbackClick()
        },
        modifier = modifier
    ) {
        Icon(
            imageVector = if (isCasting) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
            contentDescription = "Cast to Smart TV",
            tint = tint
        )
    }
}
