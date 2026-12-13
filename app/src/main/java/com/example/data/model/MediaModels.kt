package com.example.data.model

import androidx.media3.common.MimeTypes

data class VideoItem(
    val id: String,
    val title: String,
    val url: String,
    val isLocalFile: Boolean = false,
    val mimeType: String? = null,
    val durationLabel: String = "",
    val artworkUrl: String = "",
    val category: String = "Trailer",
    val subtitleLabel: String = "",
    val isHls: Boolean = StreamUrlHelper.inferMimeType(url, mimeType) == MimeTypes.APPLICATION_M3U8,
    val description: String = "",
    val channelName: String = "",
    val viewCountLabel: String = "",
    val publishedLabel: String = "",
    val youtubeVideoId: String? = extractYouTubeVideoId(url)
) {
    val isYouTube: Boolean
        get() = !isLocalFile && !youtubeVideoId.isNullOrBlank()
}

enum class TrailerCategory(val label: String, val searchQuery: String, val channelId: String?) {
    TRENDING("Trending", "official movie trailer 2026", "UCi8e0iOVk1fEOogdfu4YgfA"),
    ACTION("Action & Sci-Fi", "new action sci fi movie official trailer", "UC3gNmTGu-TTbFPpfSs5kNkg"),
    COMEDY("Comedy & Family", "new comedy animated movie official trailer", null),
    THRILLER("Thriller & Horror", "new thriller horror movie official trailer", null),
    WARNER_BROS("Warner Bros.", "Warner Bros Pictures official movie trailer", "UCjmJDM5pRKbUlVIzDYYWb6g"),
    UNIVERSAL("Universal", "Universal Pictures official movie trailer", "UCq0OueAsdxH6b8nyAspwViw"),
    MARVEL("Marvel", "Marvel Studios official trailer", "UCvC4D8onUfXzvjTOM-dBfEA"),
    NETFLIX("Netflix Films", "Netflix official movie trailer", "UCWOA1ZGywLbqmigxE4Qlvuw")
}

enum class SearchScope(val label: String) {
    ALL_VIDEOS("All Videos"),
    TRAILERS("Trailers"),
    FULL_AND_MOVIES("Movies & Full")
}

fun extractYouTubeVideoId(input: String): String? {
    val trimmed = input.trim()
    if (trimmed.isBlank()) return null
    val patterns = listOf(
        Regex("(?:youtube(?:-nocookie)?\\.com/watch\\?(?:.*&)?v=)([A-Za-z0-9_-]{11})", RegexOption.IGNORE_CASE),
        Regex("(?:youtu\\.be/)([A-Za-z0-9_-]{11})", RegexOption.IGNORE_CASE),
        Regex("(?:youtube(?:-nocookie)?\\.com/embed/)([A-Za-z0-9_-]{11})", RegexOption.IGNORE_CASE),
        Regex("(?:youtube(?:-nocookie)?\\.com/shorts/)([A-Za-z0-9_-]{11})", RegexOption.IGNORE_CASE),
        Regex("(?:youtube(?:-nocookie)?\\.com/live/)([A-Za-z0-9_-]{11})", RegexOption.IGNORE_CASE),
        Regex("(?:youtube(?:-nocookie)?\\.com/v/)([A-Za-z0-9_-]{11})", RegexOption.IGNORE_CASE)
    )
    for (regex in patterns) {
        val match = regex.find(trimmed)
        if (match != null) return match.groupValues[1]
    }
    return null
}

object StreamUrlHelper {
    private val URL_TOKEN_REGEX = Regex(
        "(https?://[^\\s\"'<>]+|rtsp://[^\\s\"'<>]+|content://[^\\s\"'<>]+|file://[^\\s\"'<>]+|(?:www\\.|m\\.|music\\.)?(?:youtube\\.com|youtu\\.be|youtube-nocookie\\.com)/[^\\s\"'<>]+)",
        RegexOption.IGNORE_CASE
    )
    private val DOMAIN_NO_SCHEME_REGEX = Regex(
        "^(?:localhost(?::\\d+)?|[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+(?::\\d+)?)(?:/.*|\\?.*)?$"
    )
    private val DROPBOX_HOST_REGEX = Regex("^https?://(?:www\\.)?dropbox\\.com/", RegexOption.IGNORE_CASE)
    private val GDRIVE_FILE_REGEX = Regex("^https?://drive\\.google\\.com/file/d/([A-Za-z0-9_-]+)", RegexOption.IGNORE_CASE)
    private val GDRIVE_OPEN_REGEX = Regex("^https?://drive\\.google\\.com/open\\?(?:.*&)?id=([A-Za-z0-9_-]+)", RegexOption.IGNORE_CASE)
    private val VIDEO_EXT_REGEX = Regex("\\.(mp4|m4v|m3u8|mpd|mkv|webm|mov|ts|flv|3gp|ogg|ogv|ism|isml)(?:$|\\?|#)", RegexOption.IGNORE_CASE)

    fun extractFirstUrlToken(rawInput: String): String {
        val trimmed = rawInput.trim().trim('"', '\'', '<', '>')
        if (trimmed.isBlank()) return ""
        val tokenMatch = URL_TOKEN_REGEX.find(trimmed)
        if (tokenMatch != null) {
            return tokenMatch.value.trimEnd('.', ',', ';', ')', ']', '"', '\'')
        }
        return trimmed
    }

    fun normalizePlayableUrl(rawInput: String): String {
        val token = extractFirstUrlToken(rawInput)
        if (token.isBlank()) return ""

        var url = if (token.contains("://")) {
            token
        } else if (DOMAIN_NO_SCHEME_REGEX.matches(token)) {
            "https://$token"
        } else {
            token
        }

        // YouTube player always embeds over HTTPS, so auto-upgrade http:// YouTube links
        if (url.startsWith("http://", ignoreCase = true) && extractYouTubeVideoId(url) != null) {
            url = "https://" + url.substring(7)
        }

        // Convert shared Dropbox preview links into direct streaming downloads
        if (DROPBOX_HOST_REGEX.containsMatchIn(url)) {
            url = when {
                url.contains("dl=0", ignoreCase = true) -> url.replace(Regex("dl=0", RegexOption.IGNORE_CASE), "dl=1")
                url.contains("dl=1", ignoreCase = true) || url.contains("raw=1", ignoreCase = true) -> url
                url.contains("?") -> "$url&raw=1"
                else -> "$url?raw=1"
            }
        }

        // Convert Google Drive file viewer links into direct download streams
        GDRIVE_FILE_REGEX.find(url)?.let { match ->
            val fileId = match.groupValues[1]
            url = "https://drive.google.com/uc?export=download&id=$fileId"
        } ?: GDRIVE_OPEN_REGEX.find(url)?.let { match ->
            val fileId = match.groupValues[1]
            url = "https://drive.google.com/uc?export=download&id=$fileId"
        }

        return url.replace(" ", "%20")
    }

    fun isLikelyPlayableUrl(rawInput: String): Boolean {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return false
        if (extractYouTubeVideoId(trimmed) != null) return true
        val lower = trimmed.lowercase()
        if (lower.startsWith("https://") || lower.startsWith("http://") ||
            lower.startsWith("rtsp://") || lower.startsWith("content://") || lower.startsWith("file://")
        ) {
            return true
        }
        if (URL_TOKEN_REGEX.containsMatchIn(trimmed)) return true
        if (!trimmed.any { it.isWhitespace() } && DOMAIN_NO_SCHEME_REGEX.matches(trimmed)) {
            return trimmed.contains("/") || VIDEO_EXT_REGEX.containsMatchIn(trimmed) || lower.startsWith("www.")
        }
        return false
    }

    fun isCleartextHttp(normalizedUrl: String): Boolean {
        return normalizedUrl.startsWith("http://", ignoreCase = true)
    }

    fun upgradeToHttps(rawInput: String): String {
        val normalized = normalizePlayableUrl(rawInput)
        return if (normalized.startsWith("http://", ignoreCase = true)) {
            "https://" + normalized.substring(7)
        } else {
            normalized
        }
    }

    fun hasSupportedScheme(normalizedUrl: String): Boolean {
        val lower = normalizedUrl.lowercase()
        val hasValidNetworkHost = (lower.startsWith("https://") || lower.startsWith("http://") || lower.startsWith("rtsp://")) &&
            runCatching { !java.net.URI(normalizedUrl).host.isNullOrBlank() }.getOrDefault(false)
        val isLocalScheme = lower.startsWith("content://") || lower.startsWith("file://")
        return hasValidNetworkHost || isLocalScheme
    }

    fun inferMimeType(url: String, explicitMime: String? = null): String? {
        if (!explicitMime.isNullOrBlank()) return explicitMime
        val parsedPath = runCatching { java.net.URI(url).path?.lowercase() }.getOrNull()
        val path = parsedPath ?: url.substringBefore('?').substringBefore('#').lowercase()
        val query = url.substringAfter('?', "").lowercase()
        return when {
            path.endsWith(".m3u8") || query.contains(".m3u8") || query.contains("format=m3u8") -> MimeTypes.APPLICATION_M3U8
            path.endsWith(".mpd") || query.contains(".mpd") || query.contains("format=mpd") -> MimeTypes.APPLICATION_MPD
            path.endsWith(".ism") || path.endsWith(".isml") || path.endsWith("/manifest") -> MimeTypes.APPLICATION_SS
            path.endsWith(".mp4") || path.endsWith(".m4v") -> MimeTypes.VIDEO_MP4
            path.endsWith(".webm") -> MimeTypes.VIDEO_WEBM
            path.endsWith(".mkv") -> MimeTypes.VIDEO_MATROSKA
            path.endsWith(".ts") -> MimeTypes.VIDEO_MP2T
            path.endsWith(".flv") -> MimeTypes.VIDEO_FLV
            path.endsWith(".3gp") || path.endsWith(".3gpp") -> MimeTypes.VIDEO_H263
            path.endsWith(".ogg") || path.endsWith(".ogv") -> MimeTypes.VIDEO_OGG
            else -> null
        }
    }

    fun describeFormatLabel(url: String, ytId: String? = extractYouTubeVideoId(url)): String {
        if (!ytId.isNullOrBlank()) return "YouTube Video"
        return when (inferMimeType(url)) {
            MimeTypes.APPLICATION_M3U8 -> "HLS Stream (.m3u8)"
            MimeTypes.APPLICATION_MPD -> "DASH Stream (.mpd)"
            MimeTypes.APPLICATION_SS -> "SmoothStreaming"
            MimeTypes.VIDEO_MP4 -> "MP4 Video"
            MimeTypes.VIDEO_WEBM -> "WebM Video"
            MimeTypes.VIDEO_MATROSKA -> "MKV Video"
            MimeTypes.VIDEO_MP2T -> "MPEG-TS Stream"
            else -> "Direct Video URL"
        }
    }

    fun inferDisplayTitle(url: String, ytId: String? = extractYouTubeVideoId(url)): String {
        if (!ytId.isNullOrBlank()) return "YouTube Video ($ytId)"
        val segment = runCatching { java.net.URI(url).path?.substringAfterLast('/') }.getOrNull()
            ?.substringBefore('?')
            ?.substringBefore('#')
            ?.trim()
            .orEmpty()
        if (segment.isNotBlank() && segment != "/") {
            val cleaned = segment
                .replace("%20", " ")
                .replace('_', ' ')
            return cleaned
        }
        val host = runCatching { java.net.URI(url).host }.getOrNull()?.removePrefix("www.")
        return host?.takeIf { it.isNotBlank() } ?: "Network Stream"
    }
}

enum class AspectRatioMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    STRETCH("Stretch"),
    RATIO_16_9("16:9");

    fun next(): AspectRatioMode {
        val entries = entries
        return entries[(ordinal + 1) % entries.size]
    }
}

enum class RepeatModeOption(val label: String) {
    OFF("Off"),
    REPEAT_ONE("Repeat One"),
    REPEAT_ALL("Repeat All");

    fun next(): RepeatModeOption {
        val entries = entries
        return entries[(ordinal + 1) % entries.size]
    }
}

enum class SleepTimerOption(val label: String, val minutes: Int?) {
    OFF("Off", null),
    MIN_15("15 min", 15),
    MIN_30("30 min", 30),
    MIN_60("60 min", 60),
    END_OF_VIDEO("End of Video", -1)
}

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

data class SubtitleStyleConfig(
    val enabled: Boolean = true,
    val fontSizeSp: Float = 18f,
    val textColorArgb: Long = 0xFFFFFFFFL,
    val backgroundOpacity: Float = 0.65f,
    val syncOffsetMs: Long = 0L
)

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

/**
 * Direct MP4/HLS stream presets exposed only inside the "Open Stream URL" dialog
 * for users testing direct ExoPlayer / Chromecast streams.
 */
object DirectStreamPresets {
    val items: List<VideoItem> = listOf(
        VideoItem(
            id = "mux_hls",
            title = "Mux Adaptive HLS",
            url = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            mimeType = MimeTypes.APPLICATION_M3U8,
            durationLabel = "10:34",
            category = "HLS • .m3u8",
            isHls = true,
            description = "Adaptive bitrate HLS multi-rendition stream for Smart TV & mobile."
        ),
        VideoItem(
            id = "angel_one_hls",
            title = "Angel One (Multi-Audio HLS)",
            url = "https://storage.googleapis.com/shaka-demo-assets/angel-one-hls/hls.m3u8",
            mimeType = MimeTypes.APPLICATION_M3U8,
            durationLabel = "01:00",
            category = "HLS • Captions",
            isHls = true,
            description = "Multi-language audio and WebVTT subtitle HLS stream."
        ),
        VideoItem(
            id = "sintel_hd_mp4",
            title = "Sintel Trailer (720p MP4)",
            url = "https://download.blender.org/durian/trailer/sintel_trailer-720p.mp4",
            mimeType = MimeTypes.VIDEO_MP4,
            durationLabel = "00:52",
            category = "MP4 • 720p",
            isHls = false,
            description = "720p MP4 stream for offline SimpleCache & Chromecast verification."
        )
    )
}

