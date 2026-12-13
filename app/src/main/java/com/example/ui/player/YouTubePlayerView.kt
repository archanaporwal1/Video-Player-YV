package com.example.ui.player

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.AspectRatioMode
import kotlin.math.max

private const val APP_EMBED_ORIGIN = "https://in.videoplayer.yourview"
private const val MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

class YouTubePlayerController {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var isIframeReady = false
    private var hasLoadFailure = false
    private var pendingVideoId: String? = null
    private var pendingStartSeconds: Float = 0f
    private var pendingSpeed: Float = 1.0f

    internal fun attachWebView(view: WebView, initialVideoId: String, initialStartMs: Long) {
        webView = view
        isIframeReady = false
        hasLoadFailure = false
        pendingVideoId = initialVideoId
        pendingStartSeconds = (initialStartMs.coerceAtLeast(0L) / 1000f)
    }

    internal fun markReady(readyVideoId: String?) {
        isIframeReady = true
        hasLoadFailure = false
        val targetVid = pendingVideoId
        if (!targetVid.isNullOrBlank() && targetVid != readyVideoId) {
            loadVideo(targetVid, (pendingStartSeconds * 1000f).toLong())
        }
        if (pendingSpeed != 1.0f) {
            setPlaybackSpeed(pendingSpeed)
        }
    }

    internal fun markError() {
        hasLoadFailure = true
    }

    internal fun detach() {
        webView = null
        isIframeReady = false
        hasLoadFailure = false
    }

    fun loadVideo(videoId: String, startPositionMs: Long = 0L) {
        val cleanId = sanitizeVideoId(videoId)
        pendingVideoId = cleanId
        pendingStartSeconds = (startPositionMs.coerceAtLeast(0L) / 1000f)
        if (hasLoadFailure && webView != null) {
            reloadHtml(cleanId, startPositionMs)
            return
        }
        if (!isIframeReady) return
        evalJs("window.yvLoadVideo && window.yvLoadVideo('$cleanId', $pendingStartSeconds);")
    }

    fun retryLoad(videoId: String, startPositionMs: Long = 0L) {
        val cleanId = sanitizeVideoId(videoId)
        pendingVideoId = cleanId
        pendingStartSeconds = (startPositionMs.coerceAtLeast(0L) / 1000f)
        if (!isIframeReady || hasLoadFailure) {
            reloadHtml(cleanId, startPositionMs)
        } else {
            evalJs("window.yvLoadVideo && window.yvLoadVideo('$cleanId', $pendingStartSeconds);")
        }
    }

    fun stopAndClear() {
        pendingVideoId = null
        pendingStartSeconds = 0f
        if (isIframeReady) {
            evalJs("window.yvPause && window.yvPause();")
        }
    }

    private fun reloadHtml(videoId: String, startPositionMs: Long) {
        mainHandler.post {
            val view = webView ?: return@post
            isIframeReady = false
            hasLoadFailure = false
            runCatching {
                view.loadDataWithBaseURL(
                    APP_EMBED_ORIGIN,
                    buildYouTubeIframeHtml(videoId, startPositionMs),
                    "text/html",
                    "utf-8",
                    APP_EMBED_ORIGIN
                )
            }
        }
    }

    fun play() {
        if (!isIframeReady) return
        evalJs("window.yvPlay && window.yvPlay();")
    }

    fun pause() {
        if (!isIframeReady) return
        evalJs("window.yvPause && window.yvPause();")
    }

    fun seekToMs(positionMs: Long) {
        val sec = (positionMs.coerceAtLeast(0L) / 1000f)
        if (!isIframeReady) {
            pendingStartSeconds = sec
            return
        }
        evalJs("window.yvSeekTo && window.yvSeekTo($sec);")
    }

    fun setPlaybackSpeed(speed: Float) {
        pendingSpeed = speed
        if (!isIframeReady) return
        evalJs("window.yvSetSpeed && window.yvSetSpeed($speed);")
    }

    fun setVolumeFraction(fraction: Float) {
        if (!isIframeReady) return
        val pct = (fraction.coerceIn(0f, 1f) * 100f).toInt()
        evalJs("window.yvSetVolume && window.yvSetVolume($pct);")
    }

    private fun evalJs(script: String) {
        mainHandler.post {
            runCatching {
                webView?.evaluateJavascript(script, null)
            }
        }
    }

    private fun sanitizeVideoId(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]"), "")
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun YouTubePlayerView(
    videoId: String,
    startPositionMs: Long,
    aspectRatioMode: AspectRatioMode,
    controller: YouTubePlayerController,
    onReady: () -> Unit,
    onStateChanged: (isPlaying: Boolean, isBuffering: Boolean, isEnded: Boolean) -> Unit,
    onProgress: (positionMs: Long, durationMs: Long) -> Unit,
    onError: (errorCode: Int, message: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnReady by rememberUpdatedState(onReady)
    val currentOnStateChanged by rememberUpdatedState(onStateChanged)
    val currentOnProgress by rememberUpdatedState(onProgress)
    val currentOnError by rememberUpdatedState(onError)

    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val bridge = remember(controller) {
        object {
            @JavascriptInterface
            fun onPlayerReady(loadedVideoId: String?) {
                mainHandler.post {
                    controller.markReady(loadedVideoId)
                    currentOnReady()
                }
            }

            @JavascriptInterface
            fun onPlayerState(state: Int) {
                // YT.PlayerState: UNSTARTED=-1, ENDED=0, PLAYING=1, PAUSED=2, BUFFERING=3, CUED=5
                mainHandler.post {
                    currentOnStateChanged(
                        state == 1,
                        state == 3 || state == -1,
                        state == 0
                    )
                }
            }

            @JavascriptInterface
            fun onProgress(currentSec: Double, durationSec: Double) {
                mainHandler.post {
                    val posMs = (currentSec * 1000.0).toLong().coerceAtLeast(0L)
                    val durMs = (durationSec * 1000.0).toLong().coerceAtLeast(0L)
                    currentOnProgress(posMs, durMs)
                }
            }

            @JavascriptInterface
            fun onPlayerError(code: Int) {
                val msg = when (code) {
                    -10 -> "Unable to load YouTube player. Check internet connection and tap Retry."
                    2 -> "Invalid YouTube video URL or ID."
                    5 -> "HTML5 playback error in embedded player."
                    100 -> "This video is unavailable, private, or removed."
                    101, 150, 152, 153 -> "This channel restricts in-app playback. Try Next Video or open it directly in YouTube."
                    else -> "YouTube playback error (code $code)."
                }
                mainHandler.post {
                    controller.markError()
                    currentOnError(code, msg)
                }
            }
        }
    }

    val loadedVideoRef = remember { arrayOf<String?>(null) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
        contentAlignment = Alignment.Center
    ) {
        val containerW = maxWidth.value.coerceAtLeast(1f)
        val containerH = maxHeight.value.coerceAtLeast(1f)
        val containerRatio = containerW / containerH
        val videoRatio = 16f / 9f

        val fillScale = if (aspectRatioMode == AspectRatioMode.FILL) {
            if (containerRatio > videoRatio) {
                containerRatio / videoRatio
            } else {
                videoRatio / containerRatio
            }
        } else 1f

        val stretchScaleX = if (aspectRatioMode == AspectRatioMode.STRETCH && containerRatio > videoRatio) {
            containerRatio / videoRatio
        } else 1f
        val stretchScaleY = if (aspectRatioMode == AspectRatioMode.STRETCH && containerRatio < videoRatio) {
            videoRatio / containerRatio
        } else 1f

        val frameModifier = if (containerRatio > videoRatio) {
            Modifier
                .fillMaxHeight()
                .aspectRatio(videoRatio)
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(videoRatio)
        }

        Box(
            modifier = frameModifier.graphicsLayer {
                scaleX = max(fillScale, stretchScaleX)
                scaleY = max(fillScale, stretchScaleY)
            }
        ) {
            val webViewRef = remember { arrayOfNulls<WebView>(1) }

            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(AndroidColor.BLACK)
                        isClickable = false
                        isFocusable = false
                        setOnTouchListener { _, _ -> true } // Compose gesture layer owns touch gestures

                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.userAgentString = MOBILE_CHROME_UA
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

                        runCatching {
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        }

                        webChromeClient = object : WebChromeClient() {
                            private val emptyPoster by lazy {
                                Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                            }
                            override fun getDefaultVideoPoster(): Bitmap = emptyPoster
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    controller.markError()
                                    currentOnError(-1, "Unable to load YouTube player. Check internet connection.")
                                }
                            }
                        }

                        addJavascriptInterface(bridge, "YVBridge")
                        controller.attachWebView(this, videoId, startPositionMs)
                        loadedVideoRef[0] = videoId

                        // App domain origin & historyUrl ensure YouTube receives valid Referer + Origin headers (fixes Error 152/153)
                        loadDataWithBaseURL(
                            APP_EMBED_ORIGIN,
                            buildYouTubeIframeHtml(videoId, startPositionMs),
                            "text/html",
                            "utf-8",
                            APP_EMBED_ORIGIN
                        )
                        webViewRef[0] = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            LaunchedEffect(videoId) {
                if (loadedVideoRef[0] != videoId) {
                    loadedVideoRef[0] = videoId
                    controller.loadVideo(videoId, startPositionMs)
                }
            }

            DisposableEffect(Unit) {
                onDispose {
                    controller.detach()
                    runCatching {
                        webViewRef[0]?.stopLoading()
                        webViewRef[0]?.onPause()
                        webViewRef[0]?.removeJavascriptInterface("YVBridge")
                        webViewRef[0]?.destroy()
                        webViewRef[0] = null
                    }
                }
            }
        }
    }
}

private fun buildYouTubeIframeHtml(initialVideoId: String, initialStartMs: Long): String {
    val safeInitialId = initialVideoId.replace(Regex("[^A-Za-z0-9_-]"), "")
    val safeStartSec = (initialStartMs.coerceAtLeast(0L) / 1000f)
    return """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
<meta name="referrer" content="strict-origin-when-cross-origin">
<style>
  html, body {
    margin: 0;
    padding: 0;
    width: 100%;
    height: 100%;
    background-color: #000000;
    overflow: hidden;
  }
  #player {
    position: absolute;
    top: 0;
    left: 0;
    width: 100%;
    height: 100%;
    border: 0;
  }
</style>
</head>
<body>
<div id="player"></div>
<script>
  var APP_ORIGIN = '$APP_EMBED_ORIGIN';
  var ytPlayer = null;
  var progressTimer = null;
  var initWatchdog = null;
  var pendingVideoId = '$safeInitialId';
  var pendingStartSec = $safeStartSec;
  var fallbackAttemptedForVideo = null;
  var currentHost = 'https://www.youtube.com';

  function clearWatchdog() {
    if (initWatchdog) {
      clearTimeout(initWatchdog);
      initWatchdog = null;
    }
  }

  window.yvNotifyScriptError = function() {
    clearWatchdog();
    if (window.YVBridge) window.YVBridge.onPlayerError(-10);
  };

  initWatchdog = setTimeout(function() {
    if (!ytPlayer && window.YVBridge) {
      window.YVBridge.onPlayerError(-10);
    }
  }, 12000);

  function createPlayer(hostUrl) {
    currentHost = hostUrl;
    var container = document.getElementById('player');
    if (ytPlayer && typeof ytPlayer.destroy === 'function') {
      try { ytPlayer.destroy(); } catch (e) {}
      ytPlayer = null;
    }
    if (!container) {
      var div = document.createElement('div');
      div.id = 'player';
      document.body.appendChild(div);
    }

    var createdForId = pendingVideoId || '';
    var createdStartSec = Math.floor(pendingStartSec || 0);

    ytPlayer = new YT.Player('player', {
      width: '100%',
      height: '100%',
      host: hostUrl,
      videoId: createdForId,
      playerVars: {
        autoplay: 1,
        playsinline: 1,
        start: createdStartSec > 0 ? createdStartSec : undefined,
        controls: 0,
        disablekb: 1,
        fs: 0,
        rel: 0,
        modestbranding: 1,
        iv_load_policy: 3,
        cc_load_policy: 1,
        enablejsapi: 1,
        origin: APP_ORIGIN,
        widget_referrer: APP_ORIGIN
      },
      events: {
        onReady: function(event) {
          clearWatchdog();
          try {
            var iframeEl = event.target.getIframe();
            if (iframeEl) {
              iframeEl.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
            }
          } catch (e) {}
          if (pendingVideoId && pendingVideoId !== createdForId) {
            event.target.loadVideoById({ videoId: pendingVideoId, startSeconds: pendingStartSec || 0 });
          } else if (pendingVideoId && typeof event.target.playVideo === 'function') {
            try { event.target.playVideo(); } catch (e) {}
          }
          startProgressLoop();
          if (window.YVBridge) window.YVBridge.onPlayerReady(createdForId);
        },
        onStateChange: function(event) {
          if (window.YVBridge) window.YVBridge.onPlayerState(event.data);
          emitProgressNow();
        },
        onError: function(event) {
          clearWatchdog();
          var code = event.data;
          if ((code === 152 || code === 153 || code === 150 || code === 101) &&
              pendingVideoId &&
              fallbackAttemptedForVideo !== pendingVideoId) {
            fallbackAttemptedForVideo = pendingVideoId;
            var nextHost = (currentHost === 'https://www.youtube.com')
              ? 'https://www.youtube-nocookie.com'
              : 'https://www.youtube.com';
            createPlayer(nextHost);
            return;
          }
          if (window.YVBridge) window.YVBridge.onPlayerError(code);
        }
      }
    });
  }

  function onYouTubeIframeAPIReady() {
    clearWatchdog();
    createPlayer('https://www.youtube.com');
  }

  function emitProgressNow() {
    try {
      if (ytPlayer && typeof ytPlayer.getCurrentTime === 'function') {
        var cur = ytPlayer.getCurrentTime() || 0;
        var dur = ytPlayer.getDuration() || 0;
        if (window.YVBridge) window.YVBridge.onProgress(cur, dur);
      }
    } catch (e) {}
  }

  function startProgressLoop() {
    if (progressTimer) clearInterval(progressTimer);
    progressTimer = setInterval(emitProgressNow, 250);
  }

  window.yvLoadVideo = function(videoId, startSec) {
    pendingVideoId = videoId;
    pendingStartSec = startSec || 0;
    fallbackAttemptedForVideo = null;
    if (ytPlayer && typeof ytPlayer.loadVideoById === 'function') {
      ytPlayer.loadVideoById({ videoId: videoId, startSeconds: pendingStartSec });
    } else if (typeof YT !== 'undefined' && YT.Player) {
      createPlayer('https://www.youtube.com');
    }
  };

  window.yvPlay = function() {
    if (ytPlayer && typeof ytPlayer.playVideo === 'function') ytPlayer.playVideo();
  };

  window.yvPause = function() {
    if (ytPlayer && typeof ytPlayer.pauseVideo === 'function') ytPlayer.pauseVideo();
  };

  window.yvSeekTo = function(sec) {
    if (ytPlayer && typeof ytPlayer.seekTo === 'function') {
      ytPlayer.seekTo(sec, true);
      emitProgressNow();
    }
  };

  window.yvSetSpeed = function(rate) {
    if (ytPlayer && typeof ytPlayer.setPlaybackRate === 'function') {
      ytPlayer.setPlaybackRate(rate);
    }
  };

  window.yvSetVolume = function(pct) {
    if (ytPlayer && typeof ytPlayer.setVolume === 'function') {
      ytPlayer.setVolume(pct);
    }
  };
</script>
<script src="https://www.youtube.com/iframe_api" onerror="window.yvNotifyScriptError()"></script>
</body>
</html>
""".trimIndent()
}
