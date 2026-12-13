package com.example

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.LocalVideoEntity
import com.example.data.local.MediaRepository
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.DirectStreamPresets
import com.example.data.model.VideoItem
import com.example.data.model.extractYouTubeVideoId
import com.example.media.PlaybackService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private val serviceRule = object : TestWatcher() {
        private var serviceController: org.robolectric.android.controller.ServiceController<PlaybackService>? = null

        override fun starting(description: Description) {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val controller = Robolectric.buildService(PlaybackService::class.java).create()
            serviceController = controller
            val binder = controller.get().onBind(
                Intent("androidx.media3.session.MediaSessionService")
            )
            val componentName = ComponentName(app, PlaybackService::class.java)
            Shadows.shadowOf(app).setComponentNameAndServiceForBindService(componentName, binder)
            Shadows.shadowOf(app).setComponentNameAndServiceForBindServiceForIntent(
                Intent("androidx.media3.session.MediaSessionService").setComponent(componentName),
                componentName,
                binder
            )
        }

        override fun finished(description: Description) {
            serviceController?.destroy()
            serviceController = null
        }
    }

    @Suppress("DEPRECATION")
    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(serviceRule).around(composeRule)

    private fun dismissWelcomeScreenIfVisible() {
        composeRule.waitForIdle()
        if (composeRule.onAllNodesWithTag("welcome_continue_button").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("welcome_continue_button").performScrollTo().performClick()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun `read app name and package id from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Video Player-YV", appName)
        assertTrue(appName.length <= 30)
        assertEquals("in.videoplayer.yourview", context.packageName)
    }

    @Test
    fun `manifest permissions cleartext setting and adaptive launcher icons comply with google play`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager
        val pkgInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        val requested = pkgInfo.requestedPermissions?.toSet().orEmpty()

        val prohibitedOrBroad = setOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.READ_MEDIA_VIDEO",
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO
        )
        prohibitedOrBroad.forEach { perm ->
            assertFalse("Unexpected permission $perm", perm in requested)
        }

        val appInfo = pm.getApplicationInfo(context.packageName, 0)
        assertEquals(0, appInfo.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC)

        assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher))
        assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_monochrome))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.yv_brand_logo))
    }

    @Test
    fun `room history and queue persistence work end to end`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val repo = MediaRepository(db.mediaDao())

        val sample = DirectStreamPresets.items.first()
        repo.savePlaybackProgress(sample, positionMs = 24_000L, durationMs = 52_000L)
        val saved = repo.getSavedPosition(sample.url)
        assertNotNull(saved)
        assertEquals(24_000L, saved?.positionMs)

        repo.replaceQueue(DirectStreamPresets.items.take(2))
        val q = repo.queue.first()
        assertEquals(2, q.size)
        assertEquals(sample.url, q.first().url)

        val localSample = LocalVideoEntity(
            url = "content://media/external/video/media/42",
            title = "vacation_4k.mp4",
            mimeType = "video/mp4",
            durationLabel = "02:15",
            sizeBytes = 12_582_912L
        )
        repo.saveLocalVideo(localSample)
        val savedLocal = repo.localVideos.first()
        assertTrue(savedLocal.any { it.url == localSample.url && it.title == "vacation_4k.mp4" })
        repo.deleteLocalVideo(localSample.url)
        assertTrue(repo.localVideos.first().none { it.url == localSample.url })
    }

    @Test
    fun `youtube trailer url extraction identifies watch short and embed links`() {
        assertEquals("dQw4w9WgXcQ", extractYouTubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ?si=123"))
        assertEquals("dQw4w9WgXcQ", extractYouTubeVideoId("https://www.youtube.com/embed/dQw4w9WgXcQ"))

        val ytItem = VideoItem(
            id = "yt_demo",
            title = "Official Movie Trailer",
            url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        )
        assertTrue(ytItem.isYouTube)
        assertFalse(DirectStreamPresets.items.first().isYouTube)
    }

    @Test
    fun `welcome screen theme toggle privacy terms help sheets and settings integration work`() {
        composeRule.waitForIdle()

        // Welcome screen should render on launch
        composeRule.onNodeWithTag("welcome_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Video Player-YV").assertIsDisplayed()
        composeRule.onNodeWithTag("welcome_continue_button").performScrollTo().assertIsDisplayed()

        // Quick Dark / Light theme toggle on Welcome screen
        composeRule.onNodeWithTag("welcome_theme_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Light").assertIsDisplayed()
        composeRule.onNodeWithTag("welcome_theme_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Dark").assertIsDisplayed()

        // Open Privacy Policy from Welcome footer and switch tabs across Terms & Help
        composeRule.onNodeWithTag("welcome_privacy_button").performScrollTo().performClick()
        composeRule.waitUntil(3_000L) {
            composeRule.onAllNodesWithText("Privacy Policy").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("legal_help_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Privacy Policy").assertIsDisplayed()
        composeRule.onNodeWithText("2. Zero-Permission Local Media Access").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("doc_tab_TERMS_OF_USE").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Terms of Use").assertIsDisplayed()

        composeRule.onNodeWithTag("doc_tab_HELP_GUIDE").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Help & User Guide").assertIsDisplayed()
        composeRule.onNodeWithText("yourview.in@gmail.com", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("help_open_tv_guide_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("close_legal_sheet_button").performClick()
        composeRule.waitForIdle()

        // Continue to main screen and verify Settings Privacy/Terms/Help + Dark Mode switch
        composeRule.onNodeWithTag("welcome_continue_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_lazy_column").performScrollToNode(hasTestTag("dark_mode_switch"))
        composeRule.onNodeWithTag("dark_mode_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("dark_mode_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Light theme active").assertIsDisplayed()
        composeRule.onNodeWithTag("dark_mode_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Dark theme active").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_lazy_column").performScrollToNode(hasTestTag("settings_privacy_button"))
        composeRule.onNodeWithTag("settings_privacy_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("legal_help_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Privacy Policy").assertIsDisplayed()
    }

    @Test
    fun `main activity launches and navigates across online offline queue and settings tabs`() {
        dismissWelcomeScreenIfVisible()

        // Verify 4 top-level tabs exist
        composeRule.onNodeWithTag("nav_online").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_offline").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_queue").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_settings").assertIsDisplayed()

        // Online Mode tab: branding, status banner, Stream URL, Connect TV, YouTube search
        composeRule.onNodeWithText("Video Player-YV").assertIsDisplayed()
        composeRule.onNodeWithTag("online_status_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("open_url_button").assertIsDisplayed()
        composeRule.onNodeWithTag("how_to_connect_tv_button").assertIsDisplayed()
        composeRule.onNodeWithTag("online_lazy_column").performScrollToNode(hasTestTag("trailer_search_input"))
        composeRule.onNodeWithTag("trailer_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("online_lazy_column").performScrollToNode(hasTestTag("category_chip_TRENDING"))
        composeRule.onNodeWithTag("category_chip_TRENDING").assertIsDisplayed()

        // Open Stream URL dialog (scroll back up to Online banner)
        composeRule.onNodeWithTag("online_lazy_column").performScrollToNode(hasTestTag("open_url_button"))
        composeRule.onNodeWithTag("open_url_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Open Stream or YouTube URL").assertIsDisplayed()
        composeRule.onNodeWithTag("stream_url_input").performTextInput("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        // Switch to dedicated Offline Mode tab (Local Storage & Cached Streams)
        composeRule.onNodeWithTag("nav_offline").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("offline_storage_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("pick_local_video_button").assertIsDisplayed()
        composeRule.onNodeWithTag("browse_device_files_button").assertIsDisplayed()
        composeRule.onNodeWithTag("offline_lazy_column").performScrollToNode(hasTestTag("clear_local_videos_button").or(androidx.compose.ui.test.hasText("Offline Media Cache")))
        composeRule.onNodeWithText("Offline Media Cache").assertIsDisplayed()

        // Switch to Queue tab & sub-sections (Up Next / History)
        composeRule.onNodeWithTag("nav_queue").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Auto-Play Next").assertIsDisplayed()
        composeRule.onNodeWithTag("repeat_mode_chip").performClick()
        composeRule.onNodeWithTag("section_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_list").assertIsDisplayed()

        // Switch to Settings tab & open Subtitle customization sheet
        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Appearance & Dark Mode").assertIsDisplayed()
        composeRule.onNodeWithTag("theme_chip_LIGHT").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_chip_DARK").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasText("Customize Subtitles & Load .SRT/.VTT"))
        composeRule.onNodeWithText("Customize Subtitles & Load .SRT/.VTT").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Audio & Subtitles").assertIsDisplayed()
        composeRule.onNodeWithTag("subtitle_delay_plus").performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `player overlay touch lock aspect ratio and tv remote preview function cleanly`() {
        dismissWelcomeScreenIfVisible()

        // Launch TV guide -> Open TV Remote preview
        composeRule.onNodeWithTag("how_to_connect_tv_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("How to Connect Your TV").assertIsDisplayed()
        composeRule.onNodeWithText("Open TV Remote").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Back to Phone View").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify CastRemoteView renders and can return to phone player view
        composeRule.onNodeWithText("Back to Phone View").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Back to Phone View").performClick()
        composeRule.waitForIdle()

        // Cycle aspect ratio Fit -> Fill
        composeRule.onNodeWithTag("player_aspect_ratio_button").assertIsDisplayed()
        composeRule.onNodeWithText("Fit").assertIsDisplayed()
        composeRule.onNodeWithTag("player_aspect_ratio_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Fill").assertIsDisplayed()

        // Activate Touch Lock and verify Unlock button appears, then unlock
        composeRule.onNodeWithTag("player_lock_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unlock_screen_button").assertIsDisplayed()
        composeRule.onNodeWithTag("unlock_screen_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_aspect_ratio_button").assertIsDisplayed()
    }

    @Test
    fun `topbar cast button opens smart tv sheet and search scope filters switch cleanly`() {
        dismissWelcomeScreenIfVisible()

        // Tap top bar Cast button -> unified Smart TV Device Sheet opens
        composeRule.onNodeWithTag("topbar_cast_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cast_device_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Cast to Smart TV").assertIsDisplayed()
        composeRule.onNodeWithTag("cast_tv_remote_preview_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Return from TV Remote to player, then collapse back to Library
        composeRule.onNodeWithText("Back to Phone View").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_back_button").performClick()
        composeRule.waitForIdle()

        // Scroll to Online search & verify SearchScope chips sit cleanly above MiniPlayer
        composeRule.onNodeWithTag("online_lazy_column").performScrollToNode(hasTestTag("search_scope_ALL_VIDEOS"))
        composeRule.onNodeWithTag("search_scope_ALL_VIDEOS").assertIsDisplayed()
        composeRule.onNodeWithTag("search_scope_TRAILERS").performClick()
        composeRule.onNodeWithTag("search_scope_FULL_AND_MOVIES").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `recent searches persist and remove cleanly in preferences`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = UserPreferencesRepository(context)
        prefs.clearRecentSearches()
        prefs.addRecentSearch("Interstellar trailer")
        prefs.addRecentSearch("Dune 2")
        val list = prefs.recentSearches.first()
        assertEquals(listOf("Dune 2", "Interstellar trailer"), list)
        prefs.removeRecentSearch("Dune 2")
        assertEquals(listOf("Interstellar trailer"), prefs.recentSearches.first())
    }

    @Test
    fun `stream url dialog upgrades http link to https and plays video from url`() {
        dismissWelcomeScreenIfVisible()

        // Open Stream URL dialog and paste an http:// direct MP4 link -> Switch to https:// -> Play Now
        composeRule.onNodeWithTag("open_url_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("stream_url_input").performTextInput("http://download.blender.org/durian/trailer/sintel_trailer-720p.mp4")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("upgrade_https_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("stream_title_input").performScrollTo().performTextInput("Sintel Movie URL")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("play_stream_url_button").performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Sintel Movie URL").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Sintel Movie URL").assertIsDisplayed()
        composeRule.onNodeWithTag("player_back_button").performClick()
        composeRule.waitForIdle()

        // Paste a YouTube short URL in Online search bar -> Direct URL card appears -> Play URL opens player
        composeRule.onNodeWithTag("online_lazy_column").performScrollToNode(hasTestTag("trailer_search_input"))
        composeRule.onNodeWithTag("trailer_search_input").performTextInput("youtu.be/dQw4w9WgXcQ")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("direct_url_play_card").assertIsDisplayed()
        composeRule.onNodeWithTag("play_pasted_url_button").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("player_back_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("player_back_button").assertIsDisplayed()
    }
}
