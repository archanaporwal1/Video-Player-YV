package com.example.media

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.cast.Cast
import androidx.media3.cast.MediaRouteButton
import androidx.media3.cast.rememberMediaRouteButtonState
import androidx.media3.common.util.UnstableApi
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lazily and safely probes MediaRouter & Google Cast SDK availability on demand
 * (when user taps Cast), preventing eager startup crashes and GMS Cast initialization noise.
 */
@OptIn(UnstableApi::class)
object CastSupport {
    private const val TAG = "CastSupport"
    private val _isCastReady = MutableStateFlow(false)
    val isCastReady: StateFlow<Boolean> = _isCastReady.asStateFlow()

    @Volatile
    private var initAttempted = false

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
        if (!canUseMediaRouterAndGms(appContext)) {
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
    val castReady by CastSupport.isCastReady.collectAsStateWithLifecycle()

    if (castReady) {
        val buttonState = rememberMediaRouteButtonState()
        MediaRouteButton(
            state = buttonState,
            modifier = modifier
        )
    } else {
        IconButton(
            onClick = {
                if (CastSupport.canUseMediaRouterAndGms(context)) {
                    CastSupport.ensureInitializedAsync(context) {
                        // Once Cast SDK initializes cleanly, user can also tap Cast again or use TV Remote
                    }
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
}
