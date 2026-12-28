package com.pranavplayer.app.feature.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.PranavSpace
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall

/**
 * Phase 4 Onboarding: at most 3 screens, explaining each permission right when needed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingQuickStartSheet(
    hasMediaPermission: Boolean,
    onRequestMediaPermission: () -> Unit,
    onOpenHyperOsGuard: () -> Unit,
    onComplete: () -> Unit,
) {
    var step by remember { mutableIntStateOf(0) }
    val colors = LocalPranavColors.current

    ModalBottomSheet(
        onDismissRequest = onComplete,
        shape = PranavShapes.Sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Welcome to Pranav Player", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onComplete) { Text("Skip") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { idx ->
                    Box(
                        modifier = Modifier
                            .height(4.dp)
                            .width(if (idx == step) 28.dp else 10.dp)
                            .clip(CircleShape)
                            .background(if (idx == step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = PranavShapes.Card,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, colors.hairlineBorder),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (step) {
                        0 -> {
                            Icon(Icons.Rounded.Movie, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                            Text("1. Private Offline Cinema", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "100% offline video and lossless music playback with zero internet permissions, zero ads, and encrypted on-device Vault.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        1 -> {
                            Icon(Icons.Rounded.PermMedia, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                            Text("2. Why We Need Media Access", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Read Video & Audio permission lets Pranav Player list your local folders, movies, and songs. Folder access for subtitles or lyrics is only asked later when you choose one.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = onRequestMediaPermission,
                                enabled = !hasMediaPermission,
                                shape = PranavShapes.Card,
                                modifier = Modifier.fillMaxWidth().heightIn(min = PranavSpace.MinTouchTarget),
                            ) {
                                Text(if (hasMediaPermission) "Media Access Granted" else "Allow Video & Music Access")
                            }
                        }
                        else -> {
                            Icon(Icons.Rounded.TouchApp, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                            Text("3. Gestures & Background Music", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Swipe left for brightness, right for volume, horizontally to scrub, hold for 2× speed, and pinch to zoom. You can turn any gesture off in Settings.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = {
                                    onComplete()
                                    onOpenHyperOsGuard()
                                },
                                shape = PranavShapes.Card,
                                modifier = Modifier.fillMaxWidth().heightIn(min = PranavSpace.MinTouchTarget),
                            ) {
                                Text("Optional: Background Music Guard")
                            }
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (step > 0) {
                    TextButton(onClick = { step -= 1 }) { Text("Back") }
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                Button(
                    onClick = { if (step < 2) step += 1 else onComplete() },
                    shape = PranavShapes.Card,
                    modifier = Modifier.heightIn(min = PranavSpace.MinTouchTarget),
                ) {
                    Text(if (step < 2) "Next" else "Start Watching")
                }
            }
        }
    }
}
