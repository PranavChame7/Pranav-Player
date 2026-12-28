package com.pranavplayer.app.feature.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GestureGuideScreen(
    prefs: UserPreferences,
    onBack: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Gesture & Shortcuts Guide", fontWeight = FontWeight.SemiBold)
                        Text("Live Cheat Sheet · Matched to Your Settings", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "video_gestures") {
                GuideCard("Video Player") {
                    GuideRow("Left vertical swipe", "Brightness + Ultra-Dim dark room filter")
                    GuideRow("Right vertical swipe", "Volume 0–100% → 200% Rust Boost")
                    GuideRow("Horizontal swipe", "Precision scrub with 16:9 frame preview")
                    GuideRow("Double-tap left / right", "Skip ±${prefs.doubleTapSeekSeconds}s")
                    GuideRow("Long-press hold", "Temporary ${prefs.longPressSpeed}x fast-forward")
                    GuideRow("Pinch / pan", "Zoom 25%–400% with magnetic 100% snap")
                    GuideRow("Swipe down center", if (prefs.gestureSwipeDownPipEnabled) "Enter Picture-in-Picture" else "Disabled in Settings")
                    GuideRow("Two-finger tap", if (prefs.gestureTwoFingerTapPlayPauseEnabled) "Play / Pause" else "Disabled in Settings")
                    GuideRow("Subtitles drag / pinch", "Drag subtitles to move, pinch to resize")
                }
            }
            item(key = "music_gestures") {
                GuideCard("Music & Now Playing") {
                    GuideRow("Mini-player swipe", "Swipe left/right to skip track")
                    GuideRow("Album art double-tap", "180° 3D flip to lossless specs & quick EQ")
                    GuideRow("Tap synced lyric line", "Instant seek to exact timestamp")
                    GuideRow("Visualizer mode", prefs.fftVisualizerMode.label)
                }
            }
            item(key = "vault_system") {
                GuideCard("Stealth Vault & System") {
                    GuideRow("Vault secret gesture", prefs.vaultSecretGesture.label)
                    GuideRow("Stealth fallback", "Long-press Settings → About → Version 2.0.0")
                    GuideRow("Home widgets & Tile", "4×1 Compact, 4×2 Deck & Control Center Tile")
                    GuideRow("Bluetooth A/V delay", "${prefs.bluetoothAudioDelayMs} ms auto-preset")
                }
            }
        }
    }
}

@Composable
private fun GuideCard(title: String, content: @Composable () -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun GuideRow(gesture: String, action: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(gesture, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(0.45f))
        Text(action, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.55f))
    }
}
