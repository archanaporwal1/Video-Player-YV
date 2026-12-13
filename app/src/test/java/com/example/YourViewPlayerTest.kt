package com.example

import androidx.media3.common.MimeTypes
import com.example.data.model.AspectRatioMode
import com.example.data.model.DirectStreamPresets
import com.example.data.model.RepeatModeOption
import com.example.data.model.SearchScope
import com.example.data.model.StreamUrlHelper
import com.example.data.model.TrailerCategory
import com.example.data.model.extractYouTubeVideoId
import com.example.media.CastDiscoveryState
import com.example.media.SubtitleParser
import com.example.ui.player.formatDurationMs
import com.example.ui.screens.formatBytes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YourViewPlayerTest {

    @Test
    fun srtParsingAndVttConversionWorkCorrectly() {
        val srt = """
            1
            00:00:01,500 --> 00:00:04,000
            <i>Hello</i> <b>World</b>!

            2
            00:00:05,000 --> 00:00:07,500
            Second line
            Subtitle text
        """.trimIndent()

        val vtt = SubtitleParser.convertSrtToVtt(srt)
        assertTrue(vtt.startsWith("WEBVTT"))
        assertTrue(vtt.contains("00:00:01.500 --> 00:00:04.000"))

        val cues = SubtitleParser.parse(srt)
        assertEquals(2, cues.size)
        assertEquals("Hello World!", cues[0].text)
        assertEquals("Second line\nSubtitle text", cues[1].text)

        assertEquals("Hello World!", SubtitleParser.findActiveCue(cues, 2_000L, 0L))
        assertNull(SubtitleParser.findActiveCue(cues, 4_200L, 0L))
        // Sync delay +500ms pulls cue 2 earlier when position is 4600ms -> 5100ms
        assertEquals("Second line\nSubtitle text", SubtitleParser.findActiveCue(cues, 4_600L, 500L))
        // Sync delay -500ms shifts lookup back into cue 1
        assertEquals("Hello World!", SubtitleParser.findActiveCue(cues, 4_200L, -500L))
    }

    @Test
    fun directStreamPresetsAndTrailerCategoriesAreValid() {
        assertTrue(DirectStreamPresets.items.isNotEmpty())
        DirectStreamPresets.items.forEach { item ->
            assertTrue(item.title.isNotBlank())
            assertTrue(item.url.startsWith("https://"))
            assertFalse(item.url.contains("commondatastorage.googleapis.com/gtv-videos-bucket/sample"))
        }
        assertTrue(DirectStreamPresets.items.any { it.isHls })
        assertTrue(DirectStreamPresets.items.any { !it.isHls })
        assertTrue(TrailerCategory.entries.size >= 6)
        assertEquals(3, SearchScope.entries.size)
        assertEquals("All Videos", SearchScope.ALL_VIDEOS.label)
        assertEquals("abc123XYZ00", extractYouTubeVideoId("https://www.youtube.com/watch?v=abc123XYZ00"))
        val defaultDiscovery = CastDiscoveryState()
        assertTrue(defaultDiscovery.routes.isEmpty())
        assertNull(defaultDiscovery.activeDeviceName)
    }

    @Test
    fun streamUrlHelperNormalizesAndDetectsFormatsCorrectly() {
        assertEquals(
            "dQw4w9WgXcQ",
            extractYouTubeVideoId("https://m.youtube.com/live/dQw4w9WgXcQ?feature=share")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            extractYouTubeVideoId("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ")
        )
        assertEquals(
            "https://youtu.be/dQw4w9WgXcQ",
            StreamUrlHelper.normalizePlayableUrl("Watch this video: http://youtu.be/dQw4w9WgXcQ")
        )
        assertEquals(
            "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            StreamUrlHelper.normalizePlayableUrl("test-streams.mux.dev/x36xhzz/x36xhzz.m3u8")
        )
        assertEquals(
            "https://www.dropbox.com/s/xyz/movie.mp4?dl=1",
            StreamUrlHelper.normalizePlayableUrl("https://www.dropbox.com/s/xyz/movie.mp4?dl=0")
        )
        assertEquals(
            "https://drive.google.com/uc?export=download&id=1AbCdEfGhIjK",
            StreamUrlHelper.normalizePlayableUrl("https://drive.google.com/file/d/1AbCdEfGhIjK/view?usp=sharing")
        )

        assertTrue(StreamUrlHelper.isLikelyPlayableUrl("https://example.com/movie.mp4"))
        assertTrue(StreamUrlHelper.isLikelyPlayableUrl("youtu.be/dQw4w9WgXcQ"))
        assertFalse(StreamUrlHelper.isLikelyPlayableUrl("Dune 2 official trailer"))
        assertFalse(StreamUrlHelper.isLikelyPlayableUrl("Dr. Strange"))

        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            StreamUrlHelper.inferMimeType("https://cdn.example.com/master.m3u8?token=123")
        )
        assertEquals(
            MimeTypes.APPLICATION_MPD,
            StreamUrlHelper.inferMimeType("https://cdn.example.com/stream.mpd?auth=xyz")
        )
        assertEquals(
            MimeTypes.VIDEO_MATROSKA,
            StreamUrlHelper.inferMimeType("https://cdn.example.com/film.mkv")
        )
        assertEquals(
            MimeTypes.VIDEO_MP4,
            StreamUrlHelper.inferMimeType("https://cdn.example.com/trailer.mp4?quality=hd")
        )
    }

    @Test
    fun aspectRatioAndRepeatModesCycleInOrder() {
        var ratio = AspectRatioMode.FIT
        ratio = ratio.next()
        assertEquals(AspectRatioMode.FILL, ratio)
        ratio = ratio.next()
        assertEquals(AspectRatioMode.STRETCH, ratio)
        ratio = ratio.next()
        assertEquals(AspectRatioMode.RATIO_16_9, ratio)
        ratio = ratio.next()
        assertEquals(AspectRatioMode.FIT, ratio)

        var repeat = RepeatModeOption.OFF
        repeat = repeat.next()
        assertEquals(RepeatModeOption.REPEAT_ONE, repeat)
        repeat = repeat.next()
        assertEquals(RepeatModeOption.REPEAT_ALL, repeat)
        repeat = repeat.next()
        assertEquals(RepeatModeOption.OFF, repeat)
    }

    @Test
    fun durationAndBytesFormattingMatchExpectedOutput() {
        assertEquals("00:00", formatDurationMs(0L))
        assertEquals("01:05", formatDurationMs(65_000L))
        assertEquals("1:01:05", formatDurationMs(3_665_000L))
        assertEquals("0 MB", formatBytes(0L))
        assertEquals("1.0 MB", formatBytes(1024L * 1024L))
    }
}
