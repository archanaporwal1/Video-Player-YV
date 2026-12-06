package com.example.media

import android.content.Context
import android.net.Uri
import com.example.data.model.SubtitleCue
import java.io.BufferedReader
import java.io.InputStreamReader

object SubtitleParser {

    private val TIME_LINE_REGEX = Regex(
        """(\d{1,2}:)?(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{1,2}:)?(\d{2}):(\d{2})[,.](\d{3})"""
    )
    private val HTML_TAG_REGEX = Regex("<[^>]+>")

    fun loadFromUri(context: Context, uri: Uri): List<SubtitleCue> {
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
        } ?: return emptyList()
        return parse(raw)
    }

    /**
     * Converts .srt text into .vtt format string for interoperability, and parses cues.
     */
    fun convertSrtToVtt(srtContent: String): String {
        val normalized = srtContent.replace("\r\n", "\n").replace("\r", "\n").trimStart('\uFEFF')
        val converted = normalized.replace(
            Regex("""(\d{2}:\d{2}:\d{2}),(\d{3})"""),
            "$1.$2"
        )
        return if (converted.startsWith("WEBVTT")) converted else "WEBVTT\n\n$converted"
    }

    fun parse(rawContent: String): List<SubtitleCue> {
        val clean = rawContent
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trimStart('\uFEFF')

        val blocks = clean.split(Regex("\n\\s*\n"))
        val cues = mutableListOf<SubtitleCue>()

        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) continue
            if (lines.first().startsWith("WEBVTT") || lines.first().startsWith("NOTE")) continue

            val timeLineIndex = lines.indexOfFirst { TIME_LINE_REGEX.containsMatchIn(it) }
            if (timeLineIndex == -1) continue

            val match = TIME_LINE_REGEX.find(lines[timeLineIndex]) ?: continue
            val startMs = toMillis(
                hours = match.groupValues[1].trimEnd(':').toLongOrNull() ?: 0L,
                minutes = match.groupValues[2].toLongOrNull() ?: 0L,
                seconds = match.groupValues[3].toLongOrNull() ?: 0L,
                millis = match.groupValues[4].toLongOrNull() ?: 0L
            )
            val endMs = toMillis(
                hours = match.groupValues[5].trimEnd(':').toLongOrNull() ?: 0L,
                minutes = match.groupValues[6].toLongOrNull() ?: 0L,
                seconds = match.groupValues[7].toLongOrNull() ?: 0L,
                millis = match.groupValues[8].toLongOrNull() ?: 0L
            )

            val textLines = lines.drop(timeLineIndex + 1)
                .joinToString("\n") { line ->
                    line.replace(HTML_TAG_REGEX, "").trim()
                }
                .trim()

            if (textLines.isNotBlank() && endMs > startMs) {
                cues.add(SubtitleCue(startMs = startMs, endMs = endMs, text = textLines))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    fun findActiveCue(cues: List<SubtitleCue>, positionMs: Long, syncOffsetMs: Long): String? {
        if (cues.isEmpty()) return null
        val adjusted = positionMs + syncOffsetMs
        return cues.firstOrNull { adjusted in it.startMs..it.endMs }?.text
    }

    private fun toMillis(hours: Long, minutes: Long, seconds: Long, millis: Long): Long {
        return (hours * 3_600_000L) + (minutes * 60_000L) + (seconds * 1_000L) + millis
    }
}
