package com.pranavplayer.app.feature.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.core.database.WatchLogEntity
import com.pranavplayer.app.core.datastore.FolderViewMode
import com.pranavplayer.app.core.datastore.SortSpec
import com.pranavplayer.app.core.datastore.VaultSecretGesture
import com.pranavplayer.app.core.datastore.VideoFilter
import com.pranavplayer.app.core.datastore.VideoLayoutMode
import com.pranavplayer.app.core.datastore.VideoSortField
import com.pranavplayer.app.core.media.DirectoryTreeNode
import com.pranavplayer.app.core.media.FolderItem
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.VideoItem
import com.pranavplayer.app.core.ui.components.EmptyStateView
import com.pranavplayer.app.core.ui.components.FolderCollageThumbnail
import com.pranavplayer.app.core.ui.components.GridFastScroller
import com.pranavplayer.app.core.ui.components.ListFastScroller
import com.pranavplayer.app.core.ui.components.MediaThumbnail
import com.pranavplayer.app.core.ui.components.MetadataPill
import com.pranavplayer.app.core.ui.components.SortAndFilterBottomSheet
import com.pranavplayer.app.core.ui.components.VideoThumbnailBox
import com.pranavplayer.app.core.ui.motion.LocalAnimatedVisibilityScope
import com.pranavplayer.app.core.ui.motion.LocalSharedTransitionScope
import com.pranavplayer.app.core.ui.motion.coverflow3D
import com.pranavplayer.app.core.ui.motion.pressTilt3D
import com.pranavplayer.app.core.ui.motion.rememberShaderTimeSeconds
import com.pranavplayer.app.core.ui.motion.scrollReveal3D
import com.pranavplayer.app.core.ui.shaders.prismaticBorderShader
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun ContinueWatchingCarousel(
    items: List<VideoItem>,
    cleanTitleMode: Boolean,
    onResume: (VideoItem) -> Unit,
    onDismiss: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val rowState = rememberLazyListState()
    val snapFling = rememberSnapFlingBehavior(lazyListState = rowState)
    val shaderTime by rememberShaderTimeSeconds(active = true, speed = 0.85f)
    val sharedScope = LocalSharedTransitionScope.current
    val animVisScope = LocalAnimatedVisibilityScope.current

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Continue Watching", style = MaterialTheme.typography.titleMedium)
            Text("${items.size} in progress", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyRow(
            state = rowState,
            flingBehavior = snapFling,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { it.mediaKey }) { video ->
                val isLeadHero = items.firstOrNull()?.mediaKey == video.mediaKey
                val sharedMod = if (sharedScope != null && animVisScope != null) {
                    with(sharedScope) {
                        Modifier.sharedElement(
                            sharedContentState = rememberSharedContentState(key = "hero_${video.mediaKey}"),
                            animatedVisibilityScope = animVisScope,
                        )
                    }
                } else Modifier
                Surface(
                    modifier = Modifier
                        .width(276.dp)
                        .aspectRatio(16f / 9f)
                        .coverflow3D(rowState, video.mediaKey, maxRotationY = 16f)
                        .pressTilt3D(maxTiltDeg = 8f)
                        .then(sharedMod)
                        .clip(RoundedCornerShape(18.dp))
                        .prismaticBorderShader(18.dp, 1.5.dp, { shaderTime }, enabled = isLeadHero)
                        .clickable { onResume(video) },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                ) {
                    Box(Modifier.fillMaxSize()) {
                        MediaThumbnail(video.uri, video.effectiveTitle(cleanTitleMode), Modifier.fillMaxSize(), customImagePath = video.customThumbnailPath)
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.25f), 0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.90f))
                            )
                        )
                        Row(Modifier.align(Alignment.TopStart).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            video.episodePill?.let { MetadataPill(it, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary) }
                            video.resolutionBadge?.let { MetadataPill(it, Color.Black.copy(alpha = 0.7f), Color.White) }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.62f))
                                .clickable { onDismiss(video) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Close, "Dismiss", tint = Color.White, modifier = Modifier.size(15.dp))
                        }
                        Row(
                            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(video.effectiveTitle(cleanTitleMode), style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(FormatUtils.formatRemaining(video.durationMs, video.positionMs), style = TabularLabelSmall, color = Color.White.copy(alpha = 0.8f))
                            }
                            Spacer(Modifier.width(8.dp))
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(34.dp)) {
                                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp)) }
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(3.5.dp).align(Alignment.BottomCenter).background(Color.White.copy(alpha = 0.18f))) {
                            Box(Modifier.fillMaxWidth(video.progressFraction.coerceIn(0.02f, 1f)).fillMaxHeight().background(LocalPranavColors.current.accentGradient))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoldersTab(
    uiState: LibraryUiState,
    listState: LazyListState,
    onRefresh: () -> Unit,
    onResumeVideo: (VideoItem) -> Unit,
    onDismissContinueWatching: (VideoItem) -> Unit,
    onOpenFolder: (FolderItem) -> Unit,
    onHideFolder: (FolderItem) -> Unit,
    onHideFolderToVault: (FolderItem) -> Unit,
    onPickFolderThumbnail: (FolderItem) -> Unit = {},
    onResetFolderThumbnail: (FolderItem) -> Unit = {},
    onPlayVideo: (VideoItem) -> Unit,
    onVideoMenu: (VideoItem) -> Unit,
    onToggleSelect: (VideoItem) -> Unit,
    onSecretPinchVaultTrigger: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var currentTreePath by remember { mutableStateOf("") }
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

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize().then(pinchModifier),
    ) {
        if (uiState.folders.isEmpty() && !uiState.isLoading) {
            EmptyStateView(Icons.Rounded.FolderOff, "No Video Folders Found", "Download or record videos on your device, or restore hidden folders in Settings.", "Scan Again", onRefresh)
            return@PullToRefreshBox
        }

        val currentTreeNode = remember(uiState.directoryTree, currentTreePath) {
            findTreeNode(uiState.directoryTree, currentTreePath) ?: uiState.directoryTree
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 8.dp, bottom = 148.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (uiState.continueWatching.isNotEmpty() && currentTreePath.isEmpty()) {
                item(key = "continue_watching") {
                    ContinueWatchingCarousel(uiState.continueWatching, uiState.preferences.cleanTitleMode, onResumeVideo, onDismissContinueWatching)
                    Spacer(Modifier.height(6.dp))
                }
            }

            if (uiState.preferences.folderViewMode == FolderViewMode.FLAT) {
                item(key = "folders_hdr") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Folders", style = MaterialTheme.typography.titleMedium)
                        Text("${uiState.folders.size} folders · ${uiState.allVideos.size} videos", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(uiState.folders, key = { it.path }) { folder ->
                    FolderCard(folder, { onOpenFolder(folder) }, { onHideFolder(folder) }, { onHideFolderToVault(folder) }, { onPickFolderThumbnail(folder) }, { onResetFolderThumbnail(folder) }, Modifier.padding(horizontal = 16.dp))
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
                        cleanTitleMode = uiState.preferences.cleanTitleMode,
                        isSelected = v.mediaKey in uiState.selectedMediaKeys,
                        selectionMode = uiState.isSelectionMode,
                        highlightQuery = "",
                        onClick = { if (uiState.isSelectionMode) onToggleSelect(v) else onPlayVideo(v) },
                        onLongClick = { onToggleSelect(v) },
                        onMoreClick = { onVideoMenu(v) },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectoryBreadcrumbBar(currentPath: String, onNavigateTo: (String) -> Unit, modifier: Modifier = Modifier) {
    val segs = remember(currentPath) { currentPath.split('/').filter { it.isNotBlank() } }
    Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer, border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder)) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Storage", style = MaterialTheme.typography.labelLarge, color = if (segs.isEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clickable { onNavigateTo("") }.padding(4.dp))
            var acc = ""
            segs.forEachIndexed { idx, s ->
                acc = if (acc.isEmpty()) s else "$acc/$s"
                val target = acc
                Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Text(s, style = MaterialTheme.typography.labelLarge, color = if (idx == segs.lastIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clickable { onNavigateTo(target) }.padding(4.dp))
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FolderCard(
    folder: FolderItem,
    onClick: () -> Unit,
    onHide: () -> Unit,
    onHideToVault: () -> Unit,
    onPickThumbnail: () -> Unit = {},
    onResetThumbnail: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LocalPranavColors.current
    var menu by remember { mutableStateOf(false) }
    val sharedScope = LocalSharedTransitionScope.current
    val animVisScope = LocalAnimatedVisibilityScope.current
    val sharedCoverMod = if (sharedScope != null && animVisScope != null) {
        with(sharedScope) {
            Modifier.sharedBounds(
                sharedContentState = rememberSharedContentState(key = "folder_cover_${folder.path}"),
                animatedVisibilityScope = animVisScope,
            )
        }
    } else Modifier

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .scrollReveal3D()
            .pressTilt3D(maxTiltDeg = 6f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, colors.hairlineBorder),
    ) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            FolderCollageThumbnail(folder.previewUris, Modifier.size(width = 88.dp, height = 64.dp).then(sharedCoverMod), customImagePath = folder.customThumbnailPath)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(folder.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                    if (folder.unwatchedCount > 0) MetadataPill("${folder.unwatchedCount} NEW", colors.badgeNew.copy(alpha = 0.18f), colors.badgeNew)
                }
                Text(folder.relativePath, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${folder.videoCount} ${if (folder.videoCount == 1) "video" else "videos"} · ${FormatUtils.formatFileSize(folder.totalSizeBytes)}", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Folder options", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Hide Folder from Library") }, leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) }, onClick = { menu = false; onHide() })
                    DropdownMenuItem(text = { Text("Use Custom Cover") }, leadingIcon = { Icon(Icons.Rounded.VideoLibrary, null) }, onClick = { menu = false; onPickThumbnail() })
                    if (!folder.customThumbnailPath.isNullOrBlank()) {
                        DropdownMenuItem(text = { Text("Reset Auto Cover") }, leadingIcon = { Icon(Icons.Rounded.History, null) }, onClick = { menu = false; onResetThumbnail() })
                    }
                    DropdownMenuItem(text = { Text("Move Folder to Stealth Vault") }, leadingIcon = { Icon(Icons.Rounded.Lock, null) }, onClick = { menu = false; onHideToVault() })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideosTab(
    uiState: LibraryUiState,
    searchActive: Boolean,
    listState: LazyListState,
    gridState: LazyGridState,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSearchCommit: (String) -> Unit,
    onRemoveRecentSearch: (String) -> Unit,
    onSelectFilter: (VideoFilter) -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onVideoMenu: (VideoItem) -> Unit,
    onToggleSelect: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val videos = uiState.filteredVideos
    val sortField = uiState.preferences.videoSort.field
    val cleanMode = uiState.preferences.cleanTitleMode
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

    Column(modifier = modifier.fillMaxSize()) {
        if (searchActive) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search clean title, series, folder, year…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = { if (uiState.searchQuery.isNotEmpty()) IconButton(onClick = { onSearchChange("") }) { Icon(Icons.Rounded.Close, "Clear") } },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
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
                                trailingIcon = { Icon(Icons.Rounded.Close, "Remove", Modifier.size(14.dp).clickable { onRemoveRecentSearch(item) }) },
                            )
                        }
                    }
                }
            }
        }

        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(VideoFilter.entries, key = { it.name }) { f ->
                FilterChip(selected = uiState.preferences.activeFilter == f, onClick = { onSelectFilter(f) }, label = { Text(f.label) })
            }
        }

        PullToRefreshBox(isRefreshing = uiState.isRefreshing, onRefresh = onRefresh, modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (videos.isEmpty() && !uiState.isLoading) {
                EmptyStateView(
                    Icons.Rounded.VideoLibrary,
                    if (uiState.searchQuery.isNotBlank()) "No Matching Videos" else "No Videos Found",
                    if (uiState.searchQuery.isNotBlank()) "Try another title or clear filters." else "Local videos will appear here automatically.",
                    if (uiState.preferences.activeFilter != VideoFilter.ALL) "Reset Filter" else null,
                    { onSelectFilter(VideoFilter.ALL) },
                )
            } else {
                Box(Modifier.fillMaxSize()) {
                    when (uiState.preferences.videoLayoutMode) {
                        VideoLayoutMode.GRID -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 148.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(videos, key = { it.mediaKey }) { v ->
                                    GridVideoCard(v, cleanMode, v.mediaKey in uiState.selectedMediaKeys, uiState.isSelectionMode, uiState.searchQuery, { if (uiState.isSelectionMode) onToggleSelect(v) else onPlayVideo(v) }, { onToggleSelect(v) }, { onVideoMenu(v) })
                                }
                            }
                            GridFastScroller(gridState, videos.size, bubbleLabel, Modifier.align(Alignment.CenterEnd))
                        }
                        VideoLayoutMode.DETAILED_LIST, VideoLayoutMode.COMPACT_LIST -> {
                            val compact = uiState.preferences.videoLayoutMode == VideoLayoutMode.COMPACT_LIST
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 148.dp),
                                verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(videos, key = { it.mediaKey }) { v ->
                                    if (compact) CompactVideoRow(v, cleanMode, v.mediaKey in uiState.selectedMediaKeys, uiState.isSelectionMode, uiState.searchQuery, { if (uiState.isSelectionMode) onToggleSelect(v) else onPlayVideo(v) }, { onToggleSelect(v) }, { onVideoMenu(v) })
                                    else DetailedVideoRow(v, cleanMode, v.mediaKey in uiState.selectedMediaKeys, uiState.isSelectionMode, uiState.searchQuery, { if (uiState.isSelectionMode) onToggleSelect(v) else onPlayVideo(v) }, { onToggleSelect(v) }, { onVideoMenu(v) })
                                }
                            }
                            ListFastScroller(listState, videos.size, bubbleLabel, Modifier.align(Alignment.CenterEnd))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun DetailedVideoRow(
    video: VideoItem,
    cleanTitleMode: Boolean,
    isSelected: Boolean,
    selectionMode: Boolean,
    highlightQuery: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val sharedScope = LocalSharedTransitionScope.current
    val animVisScope = LocalAnimatedVisibilityScope.current
    val thumbShared = if (sharedScope != null && animVisScope != null) {
        with(sharedScope) {
            Modifier.sharedElement(
                sharedContentState = rememberSharedContentState(key = "video_thumb_${video.mediaKey}"),
                animatedVisibilityScope = animVisScope,
            )
        }
    } else Modifier
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .scrollReveal3D()
            .pressTilt3D(maxTiltDeg = 6f)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
            onClick = onClick,
            onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() },
        ),
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else LocalPranavColors.current.hairlineBorder),
    ) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selectionMode) {
                Icon(if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 10.dp).size(22.dp))
            }
            VideoThumbnailBox(video, Modifier.width(126.dp).then(thumbShared))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(highlightedText(video.effectiveTitle(cleanTitleMode), highlightQuery, MaterialTheme.colorScheme.primary), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    video.episodePill?.let { MetadataPill(it, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer) }
                    Text(FormatUtils.formatFileSize(video.sizeBytes), style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(video.folderName, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!selectionMode) {
                IconButton(onClick = onMoreClick) { Icon(Icons.Rounded.MoreVert, "Actions", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CompactVideoRow(
    video: VideoItem,
    cleanTitleMode: Boolean,
    isSelected: Boolean,
    selectionMode: Boolean,
    highlightQuery: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).combinedClickable(
            onClick = onClick,
            onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() },
        ),
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else LocalPranavColors.current.hairlineBorder),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selectionMode) {
                Icon(if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 8.dp).size(20.dp))
            }
            VideoThumbnailBox(video, Modifier.width(76.dp), showBadges = false)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(highlightedText(video.effectiveTitle(cleanTitleMode), highlightQuery, MaterialTheme.colorScheme.primary), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(video.resolutionBadge, FormatUtils.formatFileSize(video.sizeBytes), video.folderName).joinToString(" · "), style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!selectionMode) IconButton(onClick = onMoreClick, modifier = Modifier.size(34.dp)) { Icon(Icons.Rounded.MoreVert, "Actions", Modifier.size(18.dp)) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun GridVideoCard(
    video: VideoItem,
    cleanTitleMode: Boolean,
    isSelected: Boolean,
    selectionMode: Boolean,
    highlightQuery: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val sharedScope = LocalSharedTransitionScope.current
    val animVisScope = LocalAnimatedVisibilityScope.current
    val gridThumbShared = if (sharedScope != null && animVisScope != null) {
        with(sharedScope) {
            Modifier.sharedElement(
                sharedContentState = rememberSharedContentState(key = "video_thumb_${video.mediaKey}"),
                animatedVisibilityScope = animVisScope,
            )
        }
    } else Modifier
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .scrollReveal3D()
            .pressTilt3D(maxTiltDeg = 7f)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
            onClick = onClick,
            onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() },
        ),
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else LocalPranavColors.current.hairlineBorder),
    ) {
        Column(Modifier.padding(8.dp)) {
            Box {
                VideoThumbnailBox(video, Modifier.fillMaxWidth().then(gridThumbShared))
                if (selectionMode) {
                    Icon(if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).size(20.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(highlightedText(video.effectiveTitle(cleanTitleMode), highlightQuery, MaterialTheme.colorScheme.primary), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(FormatUtils.formatFileSize(video.sizeBytes), style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!selectionMode) IconButton(onClick = onMoreClick, modifier = Modifier.size(28.dp)) { Icon(Icons.Rounded.MoreVert, "Actions", Modifier.size(18.dp)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun FolderDetailScreen(
    folderPath: String,
    folderName: String,
    uiState: LibraryUiState,
    onBack: () -> Unit,
    onCycleLayout: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onVideoMenu: (VideoItem) -> Unit,
    onToggleSelect: (VideoItem) -> Unit,
    onUpdateSort: (SortSpec, Boolean) -> Unit,
    onSelectFilter: (VideoFilter) -> Unit,
) {
    val videos = remember(uiState.allVideos, uiState.preferences, folderPath) { uiState.videosInFolder(folderPath) }
    var showSort by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val cleanMode = uiState.preferences.cleanTitleMode

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    val sharedScope = LocalSharedTransitionScope.current
                    val animVisScope = LocalAnimatedVisibilityScope.current
                    val mod = if (sharedScope != null && animVisScope != null) {
                        with(sharedScope) {
                            Modifier.sharedBounds(rememberSharedContentState(key = "folder_cover_$folderPath"), animVisScope)
                        }
                    } else Modifier
                    Text(folderName, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = mod)
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { showSort = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sort") }
                    IconButton(onClick = onCycleLayout) { Icon(if (uiState.preferences.videoLayoutMode == VideoLayoutMode.GRID) Icons.Rounded.ViewList else Icons.Rounded.GridView, "Layout") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (uiState.preferences.videoLayoutMode == VideoLayoutMode.GRID) {
                LazyVerticalGrid(state = gridState, columns = GridCells.Fixed(2), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
                    items(videos, key = { it.mediaKey }) { v ->
                        GridVideoCard(v, cleanMode, v.mediaKey in uiState.selectedMediaKeys, uiState.isSelectionMode, "", { if (uiState.isSelectionMode) onToggleSelect(v) else onPlayVideo(v) }, { onToggleSelect(v) }, { onVideoMenu(v) })
                    }
                }
                GridFastScroller(gridState, videos.size, { videos.getOrNull(it)?.cleanTitle?.take(1)?.uppercase().orEmpty() }, Modifier.align(Alignment.CenterEnd))
            } else {
                LazyColumn(state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    items(videos, key = { it.mediaKey }) { v ->
                        DetailedVideoRow(v, cleanMode, v.mediaKey in uiState.selectedMediaKeys, uiState.isSelectionMode, "", { if (uiState.isSelectionMode) onToggleSelect(v) else onPlayVideo(v) }, { onToggleSelect(v) }, { onVideoMenu(v) })
                    }
                }
                ListFastScroller(listState, videos.size, { videos.getOrNull(it)?.cleanTitle?.take(1)?.uppercase().orEmpty() }, Modifier.align(Alignment.CenterEnd))
            }
        }
    }

    if (showSort) {
        SortAndFilterBottomSheet(
            currentSort = uiState.preferences.sortForFolder(folderPath),
            activeFilter = uiState.preferences.activeFilter,
            folderScopeName = folderName,
            isUsingFolderOverride = folderPath in uiState.preferences.perFolderSortOverrides,
            onSelectSort = onUpdateSort,
            onSelectFilter = onSelectFilter,
            onDismiss = { showSort = false },
        )
    }
}

private enum class WatchLogFilter(val label: String) {
    ALL("All"),
    MOVIES("Movies"),
    SERIES("Series"),
    COMPLETED("Completed"),
    IN_PROGRESS("In Progress"),
}

/**
 * "What I Watched" — Clean Titles-Only Movie & Series Log.
 * Shows ONLY clean human titles (no raw filenames, folder paths, or codec clutter),
 * with smart TV Series grouping, filters, search, remove, and Copy Watched Titles export.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchLogScreen(
    entries: List<WatchLogEntity>,
    onBack: () -> Unit,
    onReplay: (WatchLogEntity) -> Unit,
    onRemove: (String) -> Unit,
) {
    var filter by remember { mutableStateOf(WatchLogFilter.ALL) }
    var search by remember { mutableStateOf("") }
    val expandedShows = remember { mutableStateMapOf<String, Boolean>() }
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val filtered = remember(entries, filter, search) {
        entries.filter { e ->
            val okFilter = when (filter) {
                WatchLogFilter.ALL -> true
                WatchLogFilter.MOVIES -> !e.isSeries
                WatchLogFilter.SERIES -> e.isSeries
                WatchLogFilter.COMPLETED -> e.isCompleted
                WatchLogFilter.IN_PROGRESS -> !e.isCompleted
            }
            okFilter && (search.isBlank() || e.cleanTitle.contains(search.trim(), true) || e.displayTitle.contains(search.trim(), true))
        }
    }

    val movies = remember(filtered) { filtered.filter { !it.isSeries } }
    val seriesGroups = remember(filtered) {
        filtered.filter { it.isSeries }.groupBy { it.showName ?: it.cleanTitle }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("What I Watched", fontWeight = FontWeight.SemiBold)
                        Text("Clean Titles Only", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = {
                    if (filtered.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                val plainText = buildString {
                                    movies.forEach { m ->
                                        appendLine(if (m.year != null) "${m.cleanTitle} (${m.year})" else m.cleanTitle)
                                    }
                                    seriesGroups.forEach { (show, eps) ->
                                        appendLine("$show (${eps.size} episode${if (eps.size == 1) "" else "s"})")
                                    }
                                }.trim()
                                clipboard.setText(AnnotatedString(plainText))
                                scope.launch { snackbar.showSnackbar("Copied clean watched titles list") }
                            },
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Watched Titles List")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search watched movies & series…") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (search.isNotEmpty()) IconButton(onClick = { search = "" }) { Icon(Icons.Rounded.Close, "Clear") } },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )

            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(WatchLogFilter.entries, key = { it.name }) { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                }
            }

            if (filtered.isEmpty()) {
                EmptyStateView(Icons.Rounded.Movie, "Your Watch Log is Empty", "Movies and series you watch appear here as clean, clutter-free titles.")
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // Grouped TV Series Cards
                    seriesGroups.forEach { (showTitle, episodes) ->
                        val isExpanded = expandedShows[showTitle] == true
                        item(key = "show_$showTitle") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable { expandedShows[showTitle] = !isExpanded },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.Tv, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(showTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${episodes.size} episode${if (episodes.size == 1) "" else "s"} watched · ${FormatUtils.formatDateTime(episodes.maxOf { it.watchedAt })}",
                                                style = TabularLabelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Icon(if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                                    }
                                    AnimatedVisibility(visible = isExpanded) {
                                        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            episodes.sortedWith(compareBy({ it.season ?: 0 }, { it.episode ?: 0 })).forEach { ep ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                        .clickable { onReplay(ep) }
                                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    val epTag = when {
                                                        ep.season != null && ep.episode != null -> "S%02dE%02d".format(ep.season, ep.episode)
                                                        ep.episode != null -> "EP %02d".format(ep.episode)
                                                        else -> "Episode"
                                                    }
                                                    Text(epTag, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                                    Spacer(Modifier.width(10.dp))
                                                    Text(FormatUtils.formatDateTime(ep.watchedAt), style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                                    MetadataPill(
                                                        if (ep.isCompleted) "Watched" else "${ep.completionPercent}%",
                                                        if (ep.isCompleted) LocalPranavColors.current.badgeNew.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer,
                                                        if (ep.isCompleted) LocalPranavColors.current.badgeNew else MaterialTheme.colorScheme.onPrimaryContainer,
                                                    )
                                                    IconButton(onClick = { onRemove(ep.mediaKey) }, modifier = Modifier.size(30.dp)) {
                                                        Icon(Icons.Rounded.DeleteOutline, "Remove", Modifier.size(16.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Clean Movie Title Rows (Titles Only)
                    items(movies, key = { it.mediaKey }) { movie ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onReplay(movie) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                        ) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Movie, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = if (movie.year != null) "${movie.cleanTitle} (${movie.year})" else movie.cleanTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = FormatUtils.formatDateTime(movie.watchedAt),
                                        style = TabularLabelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                MetadataPill(
                                    text = if (movie.isCompleted) "Watched" else "${movie.completionPercent}%",
                                    containerColor = if (movie.isCompleted) LocalPranavColors.current.badgeNew.copy(alpha = 0.20f) else MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = if (movie.isCompleted) LocalPranavColors.current.badgeNew else MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                IconButton(onClick = { onRemove(movie.mediaKey) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.DeleteOutline, "Remove", Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun highlightedText(text: String, query: String, highlightColor: Color): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(text)
    val start = text.indexOf(query.trim(), ignoreCase = true)
    if (start < 0) return AnnotatedString(text)
    val end = (start + query.trim().length).coerceAtMost(text.length)
    return buildAnnotatedString {
        append(text.substring(0, start))
        withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold)) { append(text.substring(start, end)) }
        append(text.substring(end))
    }
}

private fun findTreeNode(root: DirectoryTreeNode, target: String): DirectoryTreeNode? {
    if (target.isBlank() || root.path == target) return root
    for (c in root.subFolders) if (target == c.path || target.startsWith("${c.path}/")) return findTreeNode(c, target)
    return null
}
