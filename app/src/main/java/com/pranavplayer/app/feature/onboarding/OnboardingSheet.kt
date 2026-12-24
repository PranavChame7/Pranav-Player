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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Security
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
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall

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
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Welcome to Pranav Player", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                TextButton(onClick = onComplete) { Text("Skip") }
            }

            // Progress dots
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { idx ->
                    Box(
                        modifier = Modifier
                            .height(4.dp)
                            .width(if (idx == step) 28.dp else 10.dp)
                            .clip(CircleShape)
                            .background(if (idx == step) colors.accentCyan else MaterialTheme.colorScheme.outline),
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, colors.hairlineBorder),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (step) {
                        0 -> {
                            Icon(Icons.Rounded.PermMedia, null, tint = colors.accentCyan, modifier = Modifier.size(34.dp))
                            Text("1. Local Video & Music Access", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Scans local folders, MKV/HEVC/AV1 videos, and lossless FLAC music completely offline with zero ads or telemetry.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = onRequestMediaPermission,
                                enabled = !hasMediaPermission,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (hasMediaPermission) "Media Access Granted ✓" else "Allow Video & Music Access")
                            }
                        }
                        1 -> {
                            Icon(Icons.Rounded.Security, null, tint = colors.accentViolet, modifier = Modifier.size(34.dp))
                            Text("2. HyperOS / Background Guard", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Keep music playing smoothly with the screen off or when clearing Recent Apps on Redmi / Xiaomi / Android 16.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = {
                                    onComplete()
                                    onOpenHyperOsGuard()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Open 4-Step Background Guard")
                            }
                        }
                        else -> {
                            Icon(Icons.Rounded.TouchApp, null, tint = colors.badgeNew, modifier = Modifier.size(34.dp))
                            Text("3. MX + VLC + Vault Cheat Sheet", style = MaterialTheme.typography.titleMedium)
                            GestureTipRow("Left / Right Swipe", "Brightness & 0–200% Rust Boost Volume")
                            GestureTipRow("Horizontal Swipe", "Live Thumbnail Scrub Preview + Chapters")
                            GestureTipRow("Hold Video", "2× Temporary Fast-Forward (release to reset)")
                            GestureTipRow("Pop-Up Button", "Floating Resizable Video over any app")
                            GestureTipRow("Hold \"Pranav Player\"", "1.5s secret gesture opens Stealth Vault")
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
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(if (step < 2) "Next" else "Start Watching")
                }
            }
        }
    }
}

@Composable
private fun GestureTipRow(gesture: String, action: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(gesture, style = TabularLabelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        Text(action, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
