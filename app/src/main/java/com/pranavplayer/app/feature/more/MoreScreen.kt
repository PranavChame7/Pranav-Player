package com.pranavplayer.app.feature.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.pranavplayer.app.R
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.core.ui.motion.pressCardScale
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.PranavSpace
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import com.pranavplayer.app.core.ui.shaders.liquidGlassSheen
import com.pranavplayer.app.core.ui.theme.LocalPranavTokens

/**
 * Phase 4 "More" Tab:
 * Central home for History (Watch Log), Favorites, Hidden Vault, Settings, and Tools.
 */
@Composable
fun MoreScreen(
    historyCount: Int,
    favoritesCount: Int,
    vaultCount: Int,
    vaultStealthMode: Boolean,
    showExperimental: Boolean,
    onOpenHistory: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenStorageCleaner: () -> Unit = {},
    onOpenStorageBrowser: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenGestureGuide: () -> Unit,
    onOpenHyperOsGuard: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenLicences: () -> Unit,
    onOpenStudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "section_library") {
            Text("Library & Privacy", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        item(key = "more_history") {
            MoreRowCard(
                icon = Icons.Rounded.History,
                title = stringResource(R.string.shortcut_watch_log),
                subtitle = "$historyCount watched title(s)",
                onClick = onOpenHistory,
            )
        }
        item(key = "more_favorites") {
            MoreRowCard(
                icon = Icons.Rounded.Favorite,
                title = stringResource(R.string.more_favorites),
                subtitle = "$favoritesCount saved video(s)",
                onClick = onOpenFavorites,
            )
        }
        if (!vaultStealthMode) {
            item(key = "more_vault") {
                MoreRowCard(
                    icon = Icons.Rounded.Lock,
                    title = stringResource(R.string.vault_title),
                    subtitle = "$vaultCount encrypted item(s) · PIN & Biometric",
                    onClick = onOpenVault,
                )
            }
        }

        item(key = "more_storage_cleaner") {
            MoreRowCard(
                icon = Icons.Rounded.CleaningServices,
                title = "Storage Cleaner",
                subtitle = "Watched movies by size & duplicate finder",
                onClick = onOpenStorageCleaner,
            )
        }
        item(key = "more_storage") {
            MoreRowCard(
                icon = Icons.Rounded.SdStorage,
                title = stringResource(R.string.feature_sd_usb_title),
                subtitle = "Browse external drives & restore hidden folders",
                onClick = onOpenStorageBrowser,
            )
        }

        item(key = "section_settings") {
            Text("Settings & Tools", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
        }
        item(key = "more_settings") {
            MoreRowCard(
                icon = Icons.Rounded.Settings,
                title = stringResource(R.string.settings_title),
                subtitle = "Appearance, Playback, Subtitles, Audio, Privacy & Advanced",
                onClick = onOpenSettings,
            )
        }
        item(key = "more_gestures") {
            MoreRowCard(
                icon = Icons.Rounded.TouchApp,
                title = stringResource(R.string.more_gesture_guide),
                subtitle = "Review player swipe, tap & pinch shortcuts",
                onClick = onOpenGestureGuide,
            )
        }
        item(key = "more_hyperos") {
            MoreRowCard(
                icon = Icons.Rounded.Security,
                title = stringResource(R.string.more_background_help),
                subtitle = "HyperOS / Android battery & autostart checklist",
                onClick = onOpenHyperOsGuard,
            )
        }
        item(key = "more_diagnostics") {
            MoreRowCard(
                icon = Icons.Rounded.Memory,
                title = stringResource(R.string.more_diagnostics),
                subtitle = "Verify offline lock, Rust DSP & local crash logs",
                onClick = onOpenDiagnostics,
            )
        }
        item(key = "more_licences") {
            MoreRowCard(
                icon = Icons.Rounded.Description,
                title = stringResource(R.string.licences_title),
                subtitle = "NextLib (GPL v3), Media3 & Rust",
                onClick = onOpenLicences,
            )
        }
        if (showExperimental) {
            item(key = "more_studio") {
                MoreRowCard(
                    icon = Icons.Rounded.AutoFixHigh,
                    title = "Offline Studio (Experimental)",
                    subtitle = "Extract M4A audio, trim clips, duplicate finder & M3U",
                    onClick = onOpenStudio,
                )
            }
        }
    }
}

@Composable
private fun MoreRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = LocalPranavColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PranavSpace.MinTouchTarget)
            .pressCardScale()
            .clip(PranavShapes.Card)
            .liquidGlassSheen(cornerRadius = 18.dp, isLight = LocalPranavTokens.current.isLightTheme)
            .clickable(onClick = onClick),
        shape = PranavShapes.Card,
        color = colors.glassCardFill,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, colors.glassHighlightBorder),
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(colors.accentCyan.copy(alpha = 0.22f), colors.accentViolet.copy(alpha = 0.16f))
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
