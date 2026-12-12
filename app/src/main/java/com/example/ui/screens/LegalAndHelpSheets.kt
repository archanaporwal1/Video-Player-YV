package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class InfoDocType(val tabLabel: String) {
    PRIVACY_POLICY("Privacy"),
    TERMS_OF_USE("Terms"),
    HELP_GUIDE("Help")
}

private const val SUPPORT_EMAIL = "yourview.in@gmail.com"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalAndHelpSheet(
    initialDoc: InfoDocType,
    onOpenTvGuide: () -> Unit,
    onContactSupport: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var activeDoc by remember(initialDoc) { mutableStateOf(initialDoc) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("legal_help_sheet")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = when (activeDoc) {
                        InfoDocType.PRIVACY_POLICY -> Icons.Rounded.PrivacyTip
                        InfoDocType.TERMS_OF_USE -> Icons.Rounded.Description
                        InfoDocType.HELP_GUIDE -> Icons.AutoMirrored.Rounded.HelpOutline
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                Column {
                    Text(
                        text = when (activeDoc) {
                            InfoDocType.PRIVACY_POLICY -> "Privacy Policy"
                            InfoDocType.TERMS_OF_USE -> "Terms of Use"
                            InfoDocType.HELP_GUIDE -> "Help & User Guide"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Video Player-YV • in.videoplayer.yourview",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                InfoDocType.entries.forEachIndexed { index, doc ->
                    SegmentedButton(
                        selected = activeDoc == doc,
                        onClick = { activeDoc = doc },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = InfoDocType.entries.size
                        ),
                        modifier = Modifier.testTag("doc_tab_${doc.name}")
                    ) {
                        Text(doc.tabLabel)
                    }
                }
            }

            when (activeDoc) {
                InfoDocType.PRIVACY_POLICY -> PrivacyPolicyContent()
                InfoDocType.TERMS_OF_USE -> TermsOfUseContent()
                InfoDocType.HELP_GUIDE -> HelpGuideContent(
                    onOpenTvGuide = {
                        onDismiss()
                        onOpenTvGuide()
                    }
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onContactSupport(SUPPORT_EMAIL) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("contact_support_button")
                ) {
                    Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Support")
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("close_legal_sheet_button")
                ) {
                    Text("Close")
                }
            }
        }
    }
}

@Composable
private fun PrivacyPolicyContent() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PolicySectionCard(
            title = "1. No Account, No Ads, No Tracking",
            body = "Video Player-YV works without user sign-up or login. We do not collect personal registration details, display third-party advertisements, or run cross-app analytics SDKs."
        )
        PolicySectionCard(
            title = "2. Zero-Permission Local Media Access",
            body = "When you select videos or .SRT/.VTT subtitle files in the Offline tab or Player, Video Player-YV uses the official Android Photo Picker and Storage Access Framework (SAF). Only the exact files you choose are opened using scoped URI permissions—broad device storage permissions are never requested."
        )
        PolicySectionCard(
            title = "3. On-Device Storage & Cache",
            body = "Your watch progress, Up Next queue, saved local video links, recent search queries, dark/light theme choice, subtitle preferences, and offline-cached MP4/HLS streams are stored locally on your device. You can delete individual items or clear all saved data anytime inside Queue, Offline, or Settings."
        )
        PolicySectionCard(
            title = "4. Online Streaming & YouTube Services",
            body = "In the Online tab, trailer discovery, live search, autocomplete, thumbnails, and embedded playback connect over HTTPS to YouTube (youtube.com, ytimg.com, suggestqueries.google.com). Embedded YouTube playback uses YouTube's official IFrame player and is governed by Google's Privacy Policy. Custom Stream URLs connect directly to the server address you enter."
        )
        PolicySectionCard(
            title = "5. Smart TV Discovery & Casting",
            body = "Casting uses Google Cast and Android MediaRouter on your local Wi-Fi network solely to discover compatible Chromecast, Google TV, or Android TV receivers and stream your selected media."
        )
        PolicySectionCard(
            title = "6. Permissions Used",
            body = "INTERNET & ACCESS_NETWORK_STATE (online streaming and Cast), FOREGROUND_SERVICE (MEDIA_PLAYBACK & DATA_SYNC) and WAKE_LOCK (background playback and offline MP4/HLS caching), plus optional POST_NOTIFICATIONS on Android 13+ for playback controls and download status. No Camera, Microphone, Location, or Contacts permissions are used. Privacy contact: $SUPPORT_EMAIL."
        )
    }
}

@Composable
private fun TermsOfUseContent() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PolicySectionCard(
            title = "1. Permitted Personal Use",
            body = "Video Player-YV is a media utility for playing local device video files, public or authorized MP4/HLS streams, and YouTube trailers or videos through the official embedded player."
        )
        PolicySectionCard(
            title = "2. Content Rights & YouTube Terms",
            body = "You are responsible for ensuring you have the legal right to stream, cast, or cache any custom URL or media file you open. YouTube playback remains subject to YouTube's Terms of Service; if a channel restricts embedded playback (such as Error 150/152), use the Open in YouTube option."
        )
        PolicySectionCard(
            title = "3. Offline Caching Restrictions",
            body = "Offline caching applies strictly to direct non-YouTube MP4/HLS streams and user-selected local files. YouTube streams are never downloaded or extracted for offline storage."
        )
        PolicySectionCard(
            title = "4. Hardware & Network Availability",
            body = "Online playback requires an active internet connection, and Smart TV casting requires compatible Cast or wireless display hardware on the same Wi-Fi network. The app is provided on an \"as-is\" basis without warranties."
        )
        PolicySectionCard(
            title = "5. Updates & Support",
            body = "Features may be updated to maintain Android and Google Play Store compliance. For support, bug reports, or policy questions, email $SUPPORT_EMAIL."
        )
    }
}

@Composable
private fun HelpGuideContent(onOpenTvGuide: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PolicySectionCard(
            title = "Online Tab (Internet Streaming)",
            body = "Search YouTube trailers and videos instantly with scope filters (All Videos, Trailers, Movies & Full), or tap Stream URL to play custom MP4, MKV, WebM, or HLS (.m3u8) links. If internet drops, tap Switch to Offline Mode right on the status banner."
        )
        PolicySectionCard(
            title = "Offline Tab (Local Device Storage)",
            body = "Works without internet. Tap Add from Gallery to pick videos from Photos/Gallery, or Browse Files to open MP4, MKV, or WebM videos from Downloads and device folders. Cached MP4/HLS streams and offline resume history also appear here."
        )
        PolicySectionCard(
            title = "Player Gestures & Controls",
            body = "Double-tap left or right to seek -10s / +10s. Swipe vertically on the left for brightness or right for volume. Swipe horizontally to scrub timeline, or press and hold for temporary 2x speed. Use the bottom bar for Playback Speed, Sleep Timer, Aspect Ratio (Fit/Fill/Stretch/16:9), Landscape Rotate, Picture-in-Picture (PiP), and Touch Lock."
        )
        PolicySectionCard(
            title = "Subtitles (.SRT / .VTT) & Audio Tracks",
            body = "Open Subtitles in the player or Settings to load external .srt / .vtt subtitle files, adjust timing sync in ±0.5s steps, customize font size, color, and background opacity, or switch embedded audio/caption tracks."
        )
        PolicySectionCard(
            title = "Smart TV Casting & Error 152 Help",
            body = "Connect your phone and Chromecast, Google TV, or Android TV to the same Wi-Fi network, then tap the Cast icon in the top bar or player HUD. For YouTube videos blocked from in-app embedding (Error 150/152), tap Next Video or Open in YouTube on the player card."
        )
        PolicySectionCard(
            title = "Contact Support",
            body = "Need help or want to report a bug? Reach us anytime at $SUPPORT_EMAIL or tap the Support button below."
        )
        OutlinedButton(
            onClick = onOpenTvGuide,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("help_open_tv_guide_button")
        ) {
            Icon(Icons.Rounded.Tv, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Open Smart TV Connection Guide")
        }
    }
}

@Composable
private fun PolicySectionCard(
    title: String,
    body: String
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
