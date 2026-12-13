package com.example.data.remote

import android.util.Log
import android.util.Xml
import com.example.data.model.SearchScope
import com.example.data.model.TrailerCategory
import com.example.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

class YouTubeTrailerRepository {

    private val categoryCache = ConcurrentHashMap<TrailerCategory, List<VideoItem>>()
    private val searchCache = ConcurrentHashMap<String, List<VideoItem>>()
    private val suggestionCache = ConcurrentHashMap<String, List<String>>()

    suspend fun getTrailersForCategory(
        category: TrailerCategory,
        forceRefresh: Boolean = false
    ): Result<List<VideoItem>> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            categoryCache[category]?.let { cached ->
                if (cached.isNotEmpty()) return@withContext Result.success(cached)
            }
        }

        // Studio categories with a channelId can fetch official channel RSS first or YouTube search.
        // We try YouTube Search first for rich duration/view metadata, then RSS feed if needed.
        val searchAttempt = runCatching {
            fetchYouTubeSearchResults(
                query = category.searchQuery,
                categoryLabel = category.label
            )
        }
        val searchItems = searchAttempt.getOrNull().orEmpty()
        if (searchItems.isNotEmpty()) {
            categoryCache[category] = searchItems
            return@withContext Result.success(searchItems)
        }

        val channelId = category.channelId
        if (!channelId.isNullOrBlank()) {
            val rssAttempt = runCatching {
                fetchYouTubeChannelRss(
                    channelId = channelId,
                    categoryLabel = category.label
                )
            }
            val rssItems = rssAttempt.getOrNull().orEmpty()
            if (rssItems.isNotEmpty()) {
                categoryCache[category] = rssItems
                return@withContext Result.success(rssItems)
            }
            val rssErr = rssAttempt.exceptionOrNull()
            if (rssErr != null) {
                Log.w(TAG, "YouTube RSS fallback failed for $category", rssErr)
            }
        }

        val err = searchAttempt.exceptionOrNull()
            ?: IllegalStateException("Unable to load YouTube trailers right now. Check internet connection.")
        Result.failure(err)
    }

    suspend fun fetchAutocompleteSuggestions(rawQuery: String): List<String> = withContext(Dispatchers.IO) {
        val clean = rawQuery.trim()
        if (clean.length < 2) return@withContext emptyList()
        val key = clean.lowercase()
        suggestionCache[key]?.let { return@withContext it }

        return@withContext runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&q=$encoded"
            val body = httpGet(url, useDesktopAgent = false, connectTimeoutMs = 3_000, readTimeoutMs = 4_000)
            val root = JSONArray(body)
            val arr = root.optJSONArray(1) ?: return@runCatching emptyList()
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optString(i).trim()
                    if (item.isNotBlank() && !item.equals(clean, ignoreCase = true)) {
                        add(item)
                    }
                    if (size >= 6) break
                }
            }
            if (list.isNotEmpty()) suggestionCache[key] = list
            list
        }.getOrDefault(emptyList())
    }

    suspend fun fetchYouTubeVideoMetadata(videoId: String): Pair<String, String>? = withContext(Dispatchers.IO) {
        if (videoId.length != 11) return@withContext null
        return@withContext runCatching {
            val encoded = URLEncoder.encode("https://www.youtube.com/watch?v=$videoId", "UTF-8")
            val body = httpGet(
                url = "https://www.youtube.com/oembed?url=$encoded&format=json",
                useDesktopAgent = false,
                connectTimeoutMs = 3_000,
                readTimeoutMs = 4_000
            )
            val json = JSONObject(body)
            val title = json.optString("title").trim()
            val author = json.optString("author_name").trim()
            if (title.isNotBlank()) title to author else null
        }.getOrNull()
    }

    suspend fun searchTrailers(
        rawQuery: String,
        scope: SearchScope = SearchScope.ALL_VIDEOS
    ): Result<List<VideoItem>> = withContext(Dispatchers.IO) {
        val clean = rawQuery.trim()
        if (clean.isBlank()) {
            return@withContext getTrailersForCategory(TrailerCategory.TRENDING)
        }
        val cacheKey = "${scope.name}:${clean.lowercase()}"
        searchCache[cacheKey]?.let { cached ->
            if (cached.isNotEmpty()) return@withContext Result.success(cached)
        }

        val effectiveQuery = when (scope) {
            SearchScope.TRAILERS -> {
                if (clean.contains("trailer", ignoreCase = true) ||
                    clean.contains("teaser", ignoreCase = true)
                ) clean else "$clean official movie trailer"
            }
            SearchScope.FULL_AND_MOVIES -> {
                if (clean.contains("movie", ignoreCase = true) ||
                    clean.contains("film", ignoreCase = true) ||
                    clean.contains("full", ignoreCase = true)
                ) clean else "$clean full movie"
            }
            SearchScope.ALL_VIDEOS -> clean
        }

        return@withContext runCatching {
            val rawResults = fetchYouTubeSearchResults(
                query = effectiveQuery,
                categoryLabel = when (scope) {
                    SearchScope.TRAILERS -> "Trailer Search"
                    SearchScope.FULL_AND_MOVIES -> "Movies & Full"
                    SearchScope.ALL_VIDEOS -> "YouTube Video"
                },
                prioritizeTrailers = scope == SearchScope.TRAILERS,
                prioritizeLongForm = scope == SearchScope.FULL_AND_MOVIES
            )
            if (rawResults.isEmpty()) {
                throw IllegalStateException("No videos found for \"$clean\". Try another title.")
            }
            searchCache[cacheKey] = rawResults
            rawResults
        }
    }

    private fun fetchYouTubeSearchResults(
        query: String,
        categoryLabel: String,
        prioritizeTrailers: Boolean = true,
        prioritizeLongForm: Boolean = false
    ): List<VideoItem> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        // sp=EgIQAQ%3D%3D restricts YouTube results strictly to playable Videos (excludes channels/playlists)
        val url = "https://www.youtube.com/results?search_query=$encoded&sp=EgIQAQ%3D%3D"
        val html = httpGet(url, useDesktopAgent = true)
        val initialDataMatch = INITIAL_DATA_REGEX.find(html)
            ?: throw IllegalStateException("Could not parse YouTube search response.")

        val root = JSONObject(initialDataMatch.groupValues[1])
        val contents = root
            .optJSONObject("contents")
            ?.optJSONObject("twoColumnSearchResultsRenderer")
            ?.optJSONObject("primaryContents")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
            ?: return emptyList()

        val collected = mutableListOf<VideoItem>()
        val seenIds = hashSetOf<String>()

        for (i in 0 until contents.length()) {
            val section = contents.optJSONObject(i) ?: continue
            val itemsArray = section
                .optJSONObject("itemSectionRenderer")
                ?.optJSONArray("contents")
                ?: continue

            for (j in 0 until itemsArray.length()) {
                val renderer = itemsArray.optJSONObject(j)?.optJSONObject("videoRenderer") ?: continue
                val parsed = parseVideoRenderer(renderer, categoryLabel) ?: continue
                if (seenIds.add(parsed.youtubeVideoId.orEmpty())) {
                    collected.add(parsed)
                }
                if (collected.size >= 24) break
            }
            if (collected.size >= 24) break
        }

        return when {
            prioritizeLongForm -> collected.sortedByDescending { item ->
                val secs = parseDurationSeconds(item.durationLabel)
                val t = item.title.lowercase()
                var score = 0
                if (secs >= 20 * 60) score += 5 else if (secs >= 5 * 60) score += 2
                if ("full movie" in t || "full film" in t) score += 4
                if ("official" in t) score += 1
                score
            }
            prioritizeTrailers -> collected.sortedByDescending { item ->
                val t = item.title.lowercase()
                var score = 0
                if ("trailer" in t) score += 3
                if ("official" in t) score += 2
                if ("teaser" in t) score += 1
                score
            }
            else -> collected
        }
    }

    private fun parseDurationSeconds(label: String): Int {
        val parts = label.split(":").mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> parts[0] * 60 + parts[1]
            else -> 0
        }
    }

    private fun parseVideoRenderer(renderer: JSONObject, categoryLabel: String): VideoItem? {
        val videoId = renderer.optString("videoId").trim()
        if (videoId.length != 11) return null

        val duration = renderer.optJSONObject("lengthText")?.optString("simpleText")?.trim().orEmpty()
        // Skip livestreams (no lengthText) or ultra-long compilations/full streams if desired,
        // keep standard trailers & teasers.
        if (duration.isBlank()) return null

        val title = readRunsText(renderer.optJSONObject("title")).ifBlank { return null }
        val channel = readRunsText(renderer.optJSONObject("ownerText"))
            .ifBlank { readRunsText(renderer.optJSONObject("longBylineText")) }
            .ifBlank { "YouTube" }
        val views = renderer.optJSONObject("shortViewCountText")?.optString("simpleText")?.trim()
            ?: renderer.optJSONObject("viewCountText")?.optString("simpleText")?.trim().orEmpty()
        val published = renderer.optJSONObject("publishedTimeText")?.optString("simpleText")?.trim().orEmpty()
        val snippet = readDetailedSnippet(renderer).ifBlank {
            listOfNotNull(
                channel.takeIf { it.isNotBlank() },
                views.takeIf { it.isNotBlank() },
                published.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
        }
        val thumb = pickBestThumbnail(renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails"))
            .ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }

        return VideoItem(
            id = "yt_$videoId",
            title = title,
            url = "https://www.youtube.com/watch?v=$videoId",
            isLocalFile = false,
            mimeType = null,
            durationLabel = duration,
            artworkUrl = thumb,
            category = if (channel.isNotBlank() && categoryLabel == "YouTube Search") channel else categoryLabel,
            isHls = false,
            description = snippet,
            channelName = channel,
            viewCountLabel = views,
            publishedLabel = published,
            youtubeVideoId = videoId
        )
    }

    private fun fetchYouTubeChannelRss(
        channelId: String,
        categoryLabel: String
    ): List<VideoItem> {
        val xml = httpGet(
            url = "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId",
            useDesktopAgent = false
        )
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(StringReader(xml))
        }

        val items = mutableListOf<VideoItem>()
        var insideEntry = false
        var insideAuthor = false
        var currentTag = ""

        var feedTitle = categoryLabel
        var videoId = ""
        var title = ""
        var author = ""
        var thumbnail = ""
        var description = ""
        var published = ""
        var views = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.orEmpty()
                    when (currentTag) {
                        "entry" -> {
                            insideEntry = true
                            videoId = ""
                            title = ""
                            author = ""
                            thumbnail = ""
                            description = ""
                            published = ""
                            views = ""
                        }
                        "author" -> insideAuthor = true
                        "media:thumbnail" -> if (insideEntry && thumbnail.isBlank()) {
                            thumbnail = parser.getAttributeValue(null, "url").orEmpty()
                        }
                        "media:statistics" -> if (insideEntry) {
                            val rawViews = parser.getAttributeValue(null, "views")?.toLongOrNull()
                            if (rawViews != null && rawViews > 0L) {
                                views = formatViewCount(rawViews)
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text.orEmpty().trim()
                    if (text.isNotEmpty()) {
                        if (!insideEntry) {
                            if (currentTag == "title" && !insideAuthor) {
                                feedTitle = text
                            }
                        } else {
                            when (currentTag) {
                                "yt:videoId" -> videoId = text
                                "title" -> if (title.isBlank()) title = text
                                "name" -> if (insideAuthor) author = text
                                "media:description" -> if (description.isBlank()) {
                                    description = text.lineSequence().firstOrNull().orEmpty().take(180)
                                }
                                "published" -> if (published.isBlank()) published = text.take(10)
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "author" -> insideAuthor = false
                        "entry" -> {
                            insideEntry = false
                            if (videoId.length == 11 && title.isNotBlank()) {
                                items.add(
                                    VideoItem(
                                        id = "yt_$videoId",
                                        title = title,
                                        url = "https://www.youtube.com/watch?v=$videoId",
                                        isLocalFile = false,
                                        durationLabel = "HD",
                                        artworkUrl = thumbnail.ifBlank {
                                            "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                                        },
                                        category = author.ifBlank { feedTitle },
                                        description = description.ifBlank { "Official trailer from ${author.ifBlank { feedTitle }}" },
                                        channelName = author.ifBlank { feedTitle },
                                        viewCountLabel = views,
                                        publishedLabel = published,
                                        youtubeVideoId = videoId
                                    )
                                )
                            }
                        }
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }

        return items.sortedByDescending { item ->
            val lower = item.title.lowercase()
            when {
                "trailer" in lower -> 2
                "teaser" in lower -> 1
                else -> 0
            }
        }
    }

    private fun readRunsText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText").trim()
        if (simple.isNotEmpty()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString().trim()
    }

    private fun readDetailedSnippet(renderer: JSONObject): String {
        val snippets = renderer.optJSONArray("detailedMetadataSnippets") ?: return ""
        val first = snippets.optJSONObject(0)?.optJSONObject("snippetText") ?: return ""
        return readRunsText(first)
    }

    private fun pickBestThumbnail(thumbnails: JSONArray?): String {
        if (thumbnails == null || thumbnails.length() == 0) return ""
        var bestUrl = ""
        var bestWidth = -1
        for (i in 0 until thumbnails.length()) {
            val item = thumbnails.optJSONObject(i) ?: continue
            val url = item.optString("url").trim()
            val width = item.optInt("width", 0)
            if (url.isNotBlank() && width >= bestWidth) {
                bestWidth = width
                bestUrl = if (url.startsWith("//")) "https:$url" else url
            }
        }
        return bestUrl
    }

    private fun formatViewCount(views: Long): String {
        return when {
            views >= 1_000_000L -> String.format(java.util.Locale.US, "%.1fM views", views / 1_000_000.0)
            views >= 1_000L -> String.format(java.util.Locale.US, "%.1fK views", views / 1_000.0)
            else -> "$views views"
        }
    }

    private fun httpGet(
        url: String,
        useDesktopAgent: Boolean,
        connectTimeoutMs: Int = 6_000,
        readTimeoutMs: Int = 8_000
    ): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                if (useDesktopAgent) DESKTOP_UA else MOBILE_UA
            )
            setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code from YouTube")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val TAG = "YouTubeTrailerRepo"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        private const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        private val INITIAL_DATA_REGEX = Regex("var ytInitialData = (\\{.*?\\});</script>")
    }
}
