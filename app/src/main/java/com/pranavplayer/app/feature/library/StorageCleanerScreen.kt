package com.pranavplayer.app.feature.library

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.core.media.CleanerDuplicateGroup
import com.pranavplayer.app.core.media.DownloadedLibraryHelper
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.VideoItem
import com.pranavplayer.app.core.ui.components.EmptyStateView
import com.pranavplayer.app.core.ui.components.MetadataPill
import com.pranavplayer.app.core.ui.components.VideoThumbnailBox
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.PranavSpace
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall

/**
 * Phase 3 Storage Cleaner:
 * - Tab 1: Watched movies sorted largest first.
 * - Tab 2: Exact duplicate movies found offline via Rust 64-bit head/tail hasher.
 * - Multi-select checkboxes with live "You will free X GB" summary bar and mandatory confirmation dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageCleanerScreen(
    allVideos: List<VideoItem>,
    duplicateGroups: List<CleanerDuplicateGroup>,
    isScanningDuplicates: Boolean,
    cleanTitleMode: Boolean,
    onScanDuplicates: () -> Unit,
    onDeleteVideos: (List<VideoItem>) -> Unit,
    onBack: () -> Unit,
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Watched by Size, 1 = Duplicates
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showConfirmDialog by remember { mutableStateOf(false) }

    val watchedBySize = remember(allVideos) { DownloadedLibraryHelper.watchedMoviesBySize(allVideos) }
    val validKeys = remember(allVideos) { allVideos.map { it.mediaKey }.toSet() }
    val activeSelectedKeys = remember(selectedKeys, validKeys) { selectedKeys.intersect(validKeys) }
    val selectedVideos = remember(allVideos, activeSelectedKeys) { allVideos.filter { it.mediaKey in activeSelectedKeys } }
    val freeBytes = remember(allVideos, activeSelectedKeys) {
        DownloadedLibraryHelper.totalReclaimableBytes(allVideos, activeSelectedKeys)
    }

    LaunchedEffect(activeTab) {
        if (activeTab == 1 && duplicateGroups.isEmpty() && !isScanningDuplicates) {
            onScanDuplicates()
        }
    }

    fun toggleKey(key: String) {
        selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Storage Cleaner", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${watchedBySize.size} watched · ${duplicateGroups.size} duplicate group(s)",
                            style = TabularLabelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                actions = {
                    if (activeSelectedKeys.isNotEmpty()) {
                        TextButton(onClick = { selectedKeys = emptySet() }) { Text("Clear") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (activeSelectedKeys.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                    shadowElevation = 8.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "You will free ${FormatUtils.formatFileSize(freeBytes)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "${selectedVideos.size} file${if (selectedVideos.size == 1) "" else "s"} selected",
                                style = TabularLabelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Button(
                            onClick = { showConfirmDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                            shape = PranavShapes.Card,
                            modifier = Modifier.heightIn(min = PranavSpace.MinTouchTarget),
                        ) {
                            Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete")
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryTabRow(
                selectedTabIndex = activeTab,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Watched (${watchedBySize.size})") })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Duplicates (${duplicateGroups.size})") })
            }

            if (activeTab == 0) {
                if (watchedBySize.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Rounded.CleaningServices,
                        title = "No Watched Movies Yet",
                        subtitle = "Movies you finish watching will appear here sorted by largest file size so you can free space safely.",
                        actionLabel = "Back",
                        onAction = onBack,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item(key = "watched_header") {
                            val totalWatchedBytes = watchedBySize.sumOf { it.sizeBytes }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Largest watched · ${FormatUtils.formatFileSize(totalWatchedBytes)} total",
                                    style = TabularLabelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TextButton(onClick = {
                                    val allWatchedKeys = watchedBySize.map { it.mediaKey }.toSet()
                                    selectedKeys = if (allWatchedKeys.all { it in selectedKeys }) {
                                        selectedKeys - allWatchedKeys
                                    } else {
                                        selectedKeys + allWatchedKeys
                                    }
                                }) { Text("Select All") }
                            }
                        }
                        items(watchedBySize, key = { it.mediaKey }) { video ->
                            CleanerSelectableRow(
                                video = video,
                                cleanTitleMode = cleanTitleMode,
                                isSelected = video.mediaKey in activeSelectedKeys,
                                onToggle = { toggleKey(video.mediaKey) },
                            )
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = onScanDuplicates,
                            enabled = !isScanningDuplicates,
                            shape = PranavShapes.Card,
                        ) {
                            Icon(Icons.Rounded.FindReplace, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isScanningDuplicates) "Scanning…" else "Scan Again")
                        }
                        if (duplicateGroups.isNotEmpty()) {
                            TextButton(onClick = {
                                val extras = duplicateGroups.flatMap { g -> g.videos.drop(1).map { it.mediaKey } }.toSet()
                                selectedKeys = selectedKeys + extras
                            }) {
                                Text("Select Extra Copies")
                            }
                        }
                    }

                    if (isScanningDuplicates) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.size(12.dp))
                            Text("Comparing local videos with 64-bit Rust hasher…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else if (duplicateGroups.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Rounded.FindReplace,
                            title = "No Duplicate Movies Found",
                            subtitle = "All local videos have unique file signatures.",
                            actionLabel = "Scan Again",
                            onAction = onScanDuplicates,
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(duplicateGroups, key = { it.hash }) { grp ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = PranavShapes.Card,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "${grp.videos.size} identical copies · ${FormatUtils.formatFileSize(grp.sizeBytes)} each",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            MetadataPill(
                                                text = "Save ${FormatUtils.formatFileSize(grp.reclaimableBytes)}",
                                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                        }
                                        grp.videos.forEachIndexed { idx, v ->
                                            CleanerSelectableRow(
                                                video = v,
                                                cleanTitleMode = cleanTitleMode,
                                                isSelected = v.mediaKey in activeSelectedKeys,
                                                subtitlePrefix = if (idx == 0) "Newest · " else "Copy · ",
                                                onToggle = { toggleKey(v.mediaKey) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirmDialog && selectedVideos.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text("Delete ${selectedVideos.size} file${if (selectedVideos.size == 1) "" else "s"}?") },
            text = {
                Text(
                    "You will free ${FormatUtils.formatFileSize(freeBytes)}. Deleted files are permanently removed from storage.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val toDelete = selectedVideos
                    showConfirmDialog = false
                    selectedKeys = emptySet()
                    onDeleteVideos(toDelete)
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun CleanerSelectableRow(
    video: VideoItem,
    cleanTitleMode: Boolean,
    isSelected: Boolean,
    subtitlePrefix: String = "",
    onToggle: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PranavShapes.Card)
            .clickable(onClick = onToggle),
        shape = PranavShapes.Card,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.40f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else LocalPranavColors.current.hairlineBorder),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (isSelected) "Selected" else "Not selected",
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 10.dp).size(22.dp),
            )
            VideoThumbnailBox(video = video, modifier = Modifier.width(96.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = video.effectiveTitle(cleanTitleMode),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${subtitlePrefix}${FormatUtils.formatFileSize(video.sizeBytes)} · ${video.folderName}",
                    style = TabularLabelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
