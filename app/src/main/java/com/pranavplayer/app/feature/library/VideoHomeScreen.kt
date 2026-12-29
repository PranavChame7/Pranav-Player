package com.pranavplayer.app.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import com.pranavplayer.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.core.datastore.FolderViewMode
import com.pranavplayer.app.core.datastore.VaultSecretGesture
import com.pranavplayer.app.core.datastore.VideoFilter
import com.pranavplayer.app.core.datastore.VideoLayoutMode
import com.pranavplayer.app.core.datastore.VideoSortField
import com.pranavplayer.app.core.media.FolderItem
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.SeriesGroup
import com.pranavplayer.app.core.media.VideoItem
import com.pranavplayer.app.core.ui.components.EmptyStateView
import com.pranavplayer.app.core.ui.components.GridFastScroller
import com.pranavplayer.app.core.ui.components.ListFastScroller
import com.pranavplayer.app.core.ui.components.VideoHomeLoadingSkeleton
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import androidx.compose.material.icons.rounded.Folder
import com.pranavplayer.app.core.ui.components.LiquidSegmentedPill
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Movie
import com.pranavplayer.app.core.media.DownloadedLibraryHelper

enum class VideoSubTab(val label: String, val labelRes: Int) {
    FOLDERS("Folders", R.string.tab_folders),
    SHOWS("Shows", R.string.tab_shows),
    DOWNLOADS("Downloads", R.string.tab_downloads),
    ALL_VIDEOS("All", R.string.tab_all_videos),
}

/**
 * Phase 4 Videos Screen:
 * - Large Continue Watching row at top
 * - Folders and All Videos as two clean tabs
 * - Top bar handles grid/list switch, sort, and search
 * - Long-press selects videos; adapts column count on tablets/foldables/landscape
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoHomeScreen(
    uiState: LibraryUiState,
    activeSubTab: VideoSubTab,
    onSelectSubTab: (VideoSubTab) -> Unit,
    searchActive: Boolean,
    folderListState: LazyListState,
    videoListState: LazyListState,
    videoGridState: LazyGridState,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSearchCommit: (String) -> Unit,
    onRemoveRecentSearch: (String) -> Unit,
    onSelectFilter: (VideoFilter) -> Unit,
    onResumeVideo: (VideoItem) -> Unit,
    onDismissContinueWatching: (VideoItem) -> Unit,
    onOpenFolder: (FolderItem) -> Unit,
    onHideFolder: (FolderItem) -> Unit,
    onHideFolderToVault: (FolderItem) -> Unit,
    onPickFolderThumbnail: (FolderItem) -> Unit,
    onResetFolderThumbnail: (FolderItem) -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onVideoMenu: (VideoItem) -> Unit,
    onToggleSelect: (VideoItem) -> Unit,
    onSecretPinchVaultTrigger: () -> Unit,
    onOpenStorageCleaner: () -> Unit = {},
    onOpenSeries: (SeriesGroup) -> Unit = {},
    onRequestAllVideosPermission: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var currentTreePath by remember { mutableStateOf("") }
    BackHandler(enabled = activeSubTab == VideoSubTab.FOLDERS && uiState.preferences.folderViewMode == FolderViewMode.TREE && currentTreePath.isNotEmpty()) {
        currentTreePath = currentTreePath.substringBeforeLast('/', "")
    }

    var pinchScaleAccum by remember { mutableFloatStateOf(1f) }
    val haptics = LocalHapticFeedback.current
    val pinchEnabled = uiState.preferences.vaultSecretGesture == VaultSecretGesture.TWO_FINGER_PINCH_OUT
    val pinchModifier = if (pinchEnabled) {
        Modifier.pointerInput(pinchEnabled) {
            detectTransformGestures { _, _, zoom, _ ->
                if (zoom > 1.02f) {
                    pinchScaleAccum *= zoom
                    if (pinchScaleAccum >= 1.45f) {
                        pinchScaleAccum = 1f
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSecretPinchVaultTrigger()
                    }
                } else {
                    pinchScaleAccum = 1f
                }
            }
        }
    } else Modifier

    val cleanMode = uiState.preferences.cleanTitleMode
    val videos = uiState.filteredVideos
    val sortField = uiState.preferences.videoSort.field
    val bubbleLabel: (Int) -> String = remember(videos, sortField) {
        { idx ->
            val v = videos.getOrNull(idx)
            if (v == null) "" else when (sortField) {
                VideoSortField.NAME -> v.cleanTitle.firstOrNull()?.uppercase() ?: "#"
                VideoSortField.DATE_ADDED -> FormatUtils.formatShortDate(v.dateAddedSec)
                VideoSortField.DATE_MODIFIED -> FormatUtils.formatShortDate(v.dateModifiedSec)
                VideoSortField.SIZE -> FormatUtils.formatFileSize(v.sizeBytes)
                VideoSortField.DURATION -> FormatUtils.formatDuration(v.durationMs)
                VideoSortField.RESOLUTION -> v.resolutionBadge ?: "SD"
                VideoSortField.PROGRESS -> "${(v.progressFraction * 100).toInt()}%"
            }
        }
    }

    Column(modifier = modifier.fillMaxSize().then(pinchModifier)) {
        if (searchActive) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search videos, folders, series…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) { Icon(Icons.Rounded.Close, "Clear search") }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearchCommit(uiState.searchQuery) }),
                    shape = PranavShapes.Card,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedBorderColor = LocalPranavColors.current.hairlineBorder,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (uiState.searchQuery.isBlank() && uiState.recentSearches.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(uiState.recentSearches, key = { it }) { item ->
                            AssistChip(
                                onClick = { onSearchChange(item); onSearchCommit(item) },
                                label = { Text(item, maxLines = 1) },
                                leadingIcon = { Icon(Icons.Rounded.History, null, Modifier.size(16.dp)) },
                                trailingIcon = { Icon(Icons.Rounded.Close, "Remove $item", Modifier.size(14.dp).clickable { onRemoveRecentSearch(item) }) },
                            )
                        }
                    }
                }
            }
        }

        // Phase 2 (#12): Android 14+ partial visual permission banner
        if (uiState.isPartialVideoAccess) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                shape = PranavShapes.Card,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.partial_video_access_banner),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRequestAllVideosPermission) {
                        Text(stringResource(R.string.action_allow_all_videos))
                    }
                }
            }
        }

        // V10.1 Liquid Glass Pill tailored for Downloaded Movies, Shows & Local Folders
        val foldersLabel = stringResource(VideoSubTab.FOLDERS.labelRes)
        val showsLabel = stringResource(VideoSubTab.SHOWS.labelRes)
        val downloadsLabel = stringResource(VideoSubTab.DOWNLOADS.labelRes)
        val allLabel = "All"
        LiquidSegmentedPill(
            items = VideoSubTab.entries,
            selectedItem = activeSubTab,
            labelOf = {
                when (it) {
                    VideoSubTab.FOLDERS -> foldersLabel
                    VideoSubTab.SHOWS -> showsLabel
                    VideoSubTab.DOWNLOADS -> downloadsLabel
                    VideoSubTab.ALL_VIDEOS -> allLabel
                }
            },
            iconOf = {
                when (it) {
                    VideoSubTab.FOLDERS -> Icons.Rounded.Folder
                    VideoSubTab.SHOWS -> Icons.Rounded.Tv
                    VideoSubTab.DOWNLOADS -> Icons.Rounded.Download
                    VideoSubTab.ALL_VIDEOS -> Icons.Rounded.Movie
                }
            },
            onSelect = onSelectSubTab,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val gridColumns = when {
                maxWidth >= 840.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
            }

            PullToRefreshBox(isRefreshing = uiState.isRefreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
                when (activeSubTab) {
                    VideoSubTab.FOLDERS -> {
                        if (uiState.isLoading && uiState.allVideos.isEmpty()) {
                            VideoHomeLoadingSkeleton()
                        } else if (uiState.folders.isEmpty() && !uiState.isLoading) {
                            EmptyStateView(
                                icon = Icons.Rounded.FolderOff,
                                title = stringResource(R.string.empty_no_folders_title),
                                subtitle = "Add videos to device storage or unhide folders in Settings → Privacy.",
                                actionLabel = "Scan Again",
                                onAction = onRefresh,
                            )
                        } else {
                            val currentTreeNode = remember(uiState.directoryTree, currentTreePath) {
                                findTreeNode(uiState.directoryTree, currentTreePath) ?: uiState.directoryTree
                            }
                            LazyColumn(
                                state = folderListState,
                                contentPadding = PaddingValues(top = 12.dp, bottom = 148.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                if (uiState.continueWatching.isNotEmpty() && currentTreePath.isEmpty() && uiState.searchQuery.isBlank()) {
                                    item(key = "continue_watching_folders") {
                                        ContinueWatchingCarousel(uiState.continueWatching, cleanMode, onResumeVideo, onDismissContinueWatching)
                                        Spacer(Modifier.height(6.dp))
                                    }
                                }
                                if (uiState.preferences.folderViewMode == FolderViewMode.FLAT) {
                                    item(key = "folders_count") {
                                        Row(
                                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                "Local Folders",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onBackground,
                                            )
                                            Text(
                                                "${uiState.folders.size} folders · ${uiState.allVideos.size} videos",
                                                style = TabularLabelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    items(uiState.folders, key = { it.path }) { folder ->
                                        FolderCard(
                                            folder = folder,
                                            onClick = { onOpenFolder(folder) },
                                            onHide = { onHideFolder(folder) },
                                            onHideToVault = { onHideFolderToVault(folder) },
                                            onPickThumbnail = { onPickFolderThumbnail(folder) },
                                            onResetThumbnail = { onResetFolderThumbnail(folder) },
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                        )
                                    }
                                } else {
                                    item(key = "breadcrumbs") {
                                        DirectoryBreadcrumbBar(currentTreeNode.path, { currentTreePath = it }, Modifier.padding(horizontal = 16.dp))
                                    }
                                    items(currentTreeNode.subFolders, key = { "td_${it.path}" }) { sub ->
                                        val fi = FolderItem(sub.path, sub.name, sub.path, sub.path, sub.totalVideoCount, sub.totalSizeBytes, 0L, sub.unwatchedCount, sub.previewUris)
                                        FolderCard(fi, { currentTreePath = sub.path }, { onHideFolder(fi) }, { onHideFolderToVault(fi) }, { onPickFolderThumbnail(fi) }, { onResetFolderThumbnail(fi) }, Modifier.padding(horizontal = 16.dp))
                                    }
                                    items(currentTreeNode.directVideos, key = { "tv_${it.mediaKey}" }) { v ->
                                        DetailedVideoRow(
                                            video = v,
                                            cleanTitleMode = cleanMode,
                                            isSelected = v.mediaKey in uiState.selectedMediaKeys,
                                            selectionMode = uiState.isSelectionMode,
                                            highlightQuery = uiState.searchQuery,
                                            onClick = { if (uiState.isSelectionMode) onToggleSelect(v) else onPlayVideo(v) },
                                            onLongClick = { if (uiState.isSelectionMode) onToggleSelect(v) else onVideoMenu(v) },
                                            onMoreClick = { onVideoMenu(v) },
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    VideoSubTab.ALL_VIDEOS -> {
                        Column(Modifier.fillMaxSize()) {
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(VideoFilter.entries, key = { it.name }) { f ->
                                    FilterChip(selected = uiState.preferences.activeFilter == f, onClick = { onSelectFilter(f) }, label = { Text(f.label) })
                                }
                            }
                            if (uiState.isLoading && uiState.allVideos.isEmpty()) {
                                VideoHomeLoadingSkeleton()
                            } else if (videos.isEmpty() && !uiState.isLoading) {
                                val hasFilterOrQuery = uiState.preferences.activeFilter != VideoFilter.ALL || uiState.searchQuery.isNotBlank()
                                EmptyStateView(
                                    icon = Icons.Rounded.VideoLibrary,
                                    title = if (hasFilterOrQuery) "No Matching Videos" else stringResource(R.string.empty_no_videos_title),
                                    subtitle = if (hasFilterOrQuery) "Your current search or filter didn't match any local videos." else "Local videos on your device will appear here once scanned.",
                                    actionLabel = if (hasFilterOrQuery) "Clear Filters" else "Scan Again",
                                    onAction = if (hasFilterOrQuery) { { onSearchChange(""); onSelectFilter(VideoFilter.ALL) } } else onRefresh,
                                )
                            } else {
                                Box(Modifier.weight(1f).fillMaxWidth()) {
                                    when (uiState.preferences.videoLayoutMode) {
                                        VideoLayoutMode.GRID -> {
                                            LazyVerticalGrid(
                                                state = videoGridState,
                                                columns = GridCells.Fixed(gridColumns),
                                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 148.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = Modifier.fillMaxSize(),
                                            ) {
                                                if (uiState.continueWatching.isNotEmpty() && uiState.searchQuery.isBlank() && uiState.preferences.activeFilter == VideoFilter.ALL) {
                                                    item(key = "cw_grid", span = { GridItemSpan(gridColumns) }) {
                                                        ContinueWatchingCarousel(uiState.continueWatching, cleanMode, onResumeVideo, onDismissContinueWatching)
                                                    }
                                                }
                                                items(videos, key = { it.mediaKey }) { v ->
                                                    GridVideoCard(v, cleanMode, v.mediaKey in uiState.selectedMediaKeys, uiState.isSelectionMode, uiState.searchQuery, { if (uiState.isSelectionMode) onToggleSelect(v) else onPlayVideo(v) }, { if (uiState.isSelectionMode) onToggleSelect(v) else onVideoMenu(v) }, { onVideoMenu(v) })
                                                }
                                            }
                                            GridFastScroller(videoGridState, videos.size, bubbleLabel, Modifier.align(Alignment.CenterEnd))
                                        }
                                        VideoLayoutMode.DETAILED_LIST, VideoLayoutMode.COMPACT_LIST -> {
                                            val compact = uiState.preferences.videoLayoutMode == VideoLayoutMode.COMPACT_LIST
                                            LazyColumn(
                                                state = videoListState,
                                                contentPadding = PaddingValues(top = 4.dp, bottom = 148.dp),
                                                verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp),
                                                modifier = Modifier.fillMaxSize(),
                                            ) {
                                                if (uiState.continueWatching.isNotEmpty() && uiState.searchQuery.isBlank() && uiState.preferences.activeFilter == VideoFilter.ALL) {
                                                    item(key = "cw_list") {
                                                        ContinueWatchingCarousel(uiState.continueWatching, cleanMode, onResumeVideo, onDismissContinueWatching)
                                                        Spacer(Modifier.height(6.dp))
                                                    }
                                                }
                                                items(videos, key = { it.mediaKey }) { v ->
                                                    Box(Modifier.padding(horizontal = 16.dp)) {
                                                        if (compact) CompactVideoRow(v, cleanMode, v.mediaKey in uiState.selectedMediaKeys, uiState.isSelectionMode, uiState.searchQuery, { if (uiState.isSelectionMode) onToggleSelect(v) else onPlayVideo(v) }, { if (uiState.isSelectionMode) onToggleSelect(v) else onVideoMenu(v) }, { onVideoMenu(v) })
                                                        else DetailedVideoRow(v, cleanMode, v.mediaKey in uiState.selectedMediaKeys, uiState.isSelectionMode, uiState.searchQuery, { if (uiState.isSelectionMode) onToggleSelect(v) else onPlayVideo(v) }, { if (uiState.isSelectionMode) onToggleSelect(v) else onVideoMenu(v) }, { onVideoMenu(v) })
                                                    }
                                                }
                                            }
                                            ListFastScroller(videoListState, videos.size, bubbleLabel, Modifier.align(Alignment.CenterEnd))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    VideoSubTab.SHOWS -> {
                        val q = uiState.searchQuery.trim()
                        val filteredShows = remember(uiState.webSeries, q) {
                            if (q.isBlank()) uiState.webSeries
                            else uiState.webSeries.filter { s ->
                                s.showName.contains(q, ignoreCase = true) ||
                                    s.episodes.any { it.displayName.contains(q, ignoreCase = true) }
                            }
                        }
                        if (uiState.isLoading && uiState.allVideos.isEmpty()) {
                            VideoHomeLoadingSkeleton()
                        } else if (filteredShows.isEmpty()) {
                            EmptyStateView(
                                icon = Icons.Rounded.Tv,
                                title = if (q.isNotBlank()) "No Matching Shows" else "No Web Series Detected Yet",
                                subtitle = "Downloaded episodes with S01E01 / Season tags group here automatically with Resume Episode and Skip Intro.",
                                actionLabel = if (q.isNotBlank()) "Clear Search" else "Scan Again",
                                onAction = if (q.isNotBlank()) { { onSearchChange("") } } else onRefresh,
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(top = 10.dp, bottom = 148.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                item(key = "shows_tab_header") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "TV Shows & Series",
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Text(
                                            text = "${filteredShows.size} show${if (filteredShows.size == 1) "" else "s"} · ${filteredShows.sumOf { it.totalEpisodes }} episodes",
                                            style = TabularLabelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                items(filteredShows, key = { "show_tab_${it.showName}" }) { series ->
                                    SeriesCard(
                                        series = series,
                                        onOpenSeries = { onOpenSeries(series) },
                                        onResumeEpisode = { onPlayVideo(series.resumeEpisode) },
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                            }
                        }
                    }

                    VideoSubTab.DOWNLOADS -> {
                        var dlFilter by remember { mutableStateOf(0) } // 0=All Downloads, 1=Movies (>20m), 2=Unwatched
                        val q = uiState.searchQuery.trim()
                        val allDownloads = remember(uiState.allVideos, q) {
                            uiState.allVideos
                                .filter { v ->
                                    !v.isVaultItem && (
                                        DownloadedLibraryHelper.isDownloadFolder(v.folderPath, v.folderName) ||
                                            DownloadedLibraryHelper.isInMoviesFolder(v.folderPath, v.folderName)
                                        )
                                }
                                .filter { v ->
                                    q.isBlank() ||
                                        v.effectiveTitle(cleanMode).contains(q, ignoreCase = true) ||
                                        v.displayName.contains(q, ignoreCase = true)
                                }
                                .sortedWith(compareByDescending<VideoItem> { it.dateAddedSec }.thenByDescending { it.dateModifiedSec })
                        }
                        val shownDownloads = remember(allDownloads, dlFilter) {
                            when (dlFilter) {
                                1 -> allDownloads.filter { it.durationMs >= 20L * 60_000L || DownloadedLibraryHelper.isInMoviesFolder(it.folderPath, it.folderName) }
                                2 -> allDownloads.filter { !it.isWatched }
                                else -> allDownloads
                            }
                        }
                        val totalDlBytes = remember(shownDownloads) { shownDownloads.sumOf { it.sizeBytes } }

                        if (uiState.isLoading && uiState.allVideos.isEmpty()) {
                            VideoHomeLoadingSkeleton()
                        } else if (allDownloads.isEmpty()) {
                            EmptyStateView(
                                icon = Icons.Rounded.Download,
                                title = if (q.isNotBlank()) "No Matching Downloads" else "No Downloaded Movies Yet",
                                subtitle = "Videos saved in Internal Storage/Download or Movies appear here automatically with clean titles and one-tap play.",
                                actionLabel = if (q.isNotBlank()) "Clear Search" else "Scan Again",
                                onAction = if (q.isNotBlank()) { { onSearchChange("") } } else onRefresh,
                            )
                        } else {
                            Column(Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text(
                                            text = "Downloads & Movies",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                        Text(
                                            text = "${shownDownloads.size} item${if (shownDownloads.size == 1) "" else "s"} · ${FormatUtils.formatFileSize(totalDlBytes)}",
                                            style = TabularLabelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    TextButton(onClick = onOpenStorageCleaner) {
                                        Text("Clean Storage", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    val chips = listOf("All (${allDownloads.size})", "Movies (>20m)", "Unwatched")
                                    items(chips.size, key = { "dlf_$it" }) { idx ->
                                        FilterChip(
                                            selected = dlFilter == idx,
                                            onClick = { dlFilter = idx },
                                            label = { Text(chips[idx], fontWeight = if (dlFilter == idx) FontWeight.Bold else FontWeight.Medium) },
                                        )
                                    }
                                }
                                if (shownDownloads.isEmpty()) {
                                    EmptyStateView(
                                        icon = Icons.Rounded.Download,
                                        title = "Nothing Under This Filter",
                                        subtitle = "Try switching back to All to see every video in Download & Movies.",
                                        actionLabel = "Show All",
                                        onAction = { dlFilter = 0 },
                                    )
                                } else {
                                    LazyColumn(
                                        contentPadding = PaddingValues(top = 6.dp, bottom = 148.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                    ) {
                                        items(shownDownloads, key = { "dl_tab_${it.mediaKey}" }) { v ->
                                            Box(Modifier.padding(horizontal = 16.dp)) {
                                                DetailedVideoRow(
                                                    video = v,
                                                    cleanTitleMode = cleanMode,
                                                    isSelected = v.mediaKey in uiState.selectedMediaKeys,
                                                    selectionMode = uiState.isSelectionMode,
                                                    highlightQuery = uiState.searchQuery,
                                                    onClick = { if (uiState.isSelectionMode) onToggleSelect(v) else onPlayVideo(v) },
                                                    onLongClick = { if (uiState.isSelectionMode) onToggleSelect(v) else onVideoMenu(v) },
                                                    onMoreClick = { onVideoMenu(v) },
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
    }
}
