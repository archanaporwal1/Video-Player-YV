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
    val isHls: Boolean = url.contains(".m3u8", ignoreCase = true),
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
        Regex("(?:youtube\\.com/watch\\?(?:.*&)?v=)([A-Za-z0-9_-]{11})"),
        Regex("(?:youtu\\.be/)([A-Za-z0-9_-]{11})"),
        Regex("(?:youtube\\.com/embed/)([A-Za-z0-9_-]{11})"),
        Regex("(?:youtube\\.com/shorts/)([A-Za-z0-9_-]{11})")
    )
    for (regex in patterns) {
        val match = regex.find(trimmed)
        if (match != null) return match.groupValues[1]
    }
    return null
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

