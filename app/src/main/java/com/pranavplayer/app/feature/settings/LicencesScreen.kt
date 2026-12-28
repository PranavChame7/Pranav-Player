package com.pranavplayer.app.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.pranavplayer.app.R
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.core.ui.components.MetadataPill
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall

@Immutable
data class OpenSourceLicenceEntry(
    val id: String,
    val name: String,
    val version: String,
    val licenceName: String,
    val copyright: String,
    val summary: String,
    val isCopyleft: Boolean = false,
)

object OpenSourceLicencesCatalog {
    val entries: List<OpenSourceLicenceEntry> = listOf(
        OpenSourceLicenceEntry(
            id = "nextlib",
            name = "NextLib (nextlib-media3ext & nextlib-mediainfo / FFmpeg)",
            version = "1.11.1-0.19.0",
            licenceName = "GNU GPL v3.0",
            copyright = "Copyright (c) Anil Beesetti & FFmpeg contributors",
            summary = "Licensed under the GNU General Public License v3.0. Because NextLib bundles GPL-licensed FFmpeg builds, any distribution of an APK containing NextLib must comply with GPL v3 source-code availability terms (or replace NextLib with non-GPL decoders).",
            isCopyleft = true,
        ),
        OpenSourceLicenceEntry(
            id = "media3",
            name = "AndroidX Media3 (ExoPlayer, Session, UI, Effect, Transformer)",
            version = "1.11.1",
            licenceName = "Apache 2.0",
            copyright = "Copyright (c) The Android Open Source Project",
            summary = "Licensed under the Apache License, Version 2.0. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0.",
        ),
        OpenSourceLicenceEntry(
            id = "androidx",
            name = "AndroidX Jetpack (Compose, Room, DataStore, Navigation, Glance, Biometric, DocumentFile, WorkManager, ProfileInstaller)",
            version = "Compose BOM 2025.05.00 / Room 2.8.1",
            licenceName = "Apache 2.0",
            copyright = "Copyright (c) The Android Open Source Project",
            summary = "Licensed under the Apache License, Version 2.0.",
        ),
        OpenSourceLicenceEntry(
            id = "hilt",
            name = "Dagger & Hilt",
            version = "2.56.1",
            licenceName = "Apache 2.0",
            copyright = "Copyright (c) The Dagger Authors / Google LLC",
            summary = "Licensed under the Apache License, Version 2.0.",
        ),
        OpenSourceLicenceEntry(
            id = "coil3",
            name = "Coil 3 (coil-compose & coil-video)",
            version = "3.3.0",
            licenceName = "Apache 2.0",
            copyright = "Copyright (c) Coil Contributors",
            summary = "Licensed under the Apache License, Version 2.0.",
        ),
        OpenSourceLicenceEntry(
            id = "kotlin",
            name = "Kotlin Standard Library, Coroutines & Serialization",
            version = "2.1.20",
            licenceName = "Apache 2.0",
            copyright = "Copyright (c) JetBrains s.r.o.",
            summary = "Licensed under the Apache License, Version 2.0.",
        ),
        OpenSourceLicenceEntry(
            id = "rust_crates",
            name = "Rust Core Crates (jni, serde, serde_json, regex, chardetng, encoding_rs)",
            version = "video_core 8.0.0+",
            licenceName = "Apache 2.0 / MIT / BSD-3-Clause",
            copyright = "Copyright (c) Respective Rust crate authors",
            summary = "jni, serde, serde_json, and regex are dual-licensed under MIT / Apache-2.0. encoding_rs is Apache-2.0 / MIT. chardetng is Apache-2.0 / MIT / BSD-3-Clause.",
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicencesScreen(onBack: () -> Unit) {
    val expanded = remember { mutableStateMapOf<String, Boolean>() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.licences_title), fontWeight = FontWeight.SemiBold)
                        Text("${OpenSourceLicencesCatalog.entries.size} components · Offline notices", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(OpenSourceLicencesCatalog.entries, key = { it.id }) { entry ->
                val isOpen = expanded[entry.id] == true
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { expanded[entry.id] = !isOpen },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (entry.isCopyleft) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else LocalPranavColors.current.hairlineBorder,
                    ),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(entry.name, style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    MetadataPill(
                                        text = entry.licenceName,
                                        containerColor = if (entry.isCopyleft) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = if (entry.isCopyleft) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(entry.version, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Icon(if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                        }
                        AnimatedVisibility(visible = isOpen) {
                            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(entry.copyright, style = TabularLabelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(entry.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
