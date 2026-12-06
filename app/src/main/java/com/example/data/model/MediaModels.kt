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
    val category: String = "Stream",
    val subtitleLabel: String = "",
    val isHls: Boolean = url.contains(".m3u8", ignoreCase = true),
    val description: String = ""
)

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

object SampleStreams {
    val items: List<VideoItem> = listOf(
        VideoItem(
            id = "sintel_hd_mp4",
            title = "Sintel (720p HD)",
            url = "https://download.blender.org/durian/trailer/sintel_trailer-720p.mp4",
            mimeType = MimeTypes.VIDEO_MP4,
            durationLabel = "00:52",
            artworkUrl = "",
            category = "MP4 • 720p",
            isHls = false,
            description = "Blender Durian Open Movie Project fantasy short in crisp 720p MP4."
        ),
        VideoItem(
            id = "mux_hls",
            title = "Mux Adaptive Stream",
            url = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            mimeType = MimeTypes.APPLICATION_M3U8,
            durationLabel = "10:34",
            artworkUrl = "",
            category = "HLS • .m3u8",
            isHls = true,
            description = "Adaptive bitrate HLS multi-rendition stream for Smart TV & mobile."
        ),
        VideoItem(
            id = "bbb_mp4",
            title = "Big Buck Bunny",
            url = "https://storage.googleapis.com/exoplayer-test-media-0/BigBuckBunny_320x180.mp4",
            mimeType = MimeTypes.VIDEO_MP4,
            durationLabel = "09:56",
            artworkUrl = "https://peach.blender.org/wp-content/uploads/title_anouncement.jpg",
            category = "MP4 • Classic",
            isHls = false,
            description = "Blender Open Movie classic animated feature for local & Cast playback."
        ),
        VideoItem(
            id = "angel_one_hls",
            title = "Angel One (Multi-Track HLS)",
            url = "https://storage.googleapis.com/shaka-demo-assets/angel-one-hls/hls.m3u8",
            mimeType = MimeTypes.APPLICATION_M3U8,
            durationLabel = "01:00",
            artworkUrl = "",
            category = "HLS • Captions",
            isHls = true,
            description = "Multi-language audio and WebVTT subtitle HLS test stream."
        ),
        VideoItem(
            id = "bipbop_hls",
            title = "BipBop Master HLS",
            url = "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8",
            mimeType = MimeTypes.APPLICATION_M3U8,
            durationLabel = "10:00",
            artworkUrl = "",
            category = "HLS • fMP4",
            isHls = true,
            description = "Apple fMP4 HLS stream with multiple audio & caption tracks."
        ),
        VideoItem(
            id = "bunny_w3c_mp4",
            title = "Bunny Trailer (W3C MP4)",
            url = "https://media.w3.org/2010/05/bunny/trailer.mp4",
            mimeType = MimeTypes.VIDEO_MP4,
            durationLabel = "00:33",
            artworkUrl = "",
            category = "MP4 • Fast",
            isHls = false,
            description = "Fast-loading open W3C reference MP4 trailer for instant gesture testing."
        )
    )
}
