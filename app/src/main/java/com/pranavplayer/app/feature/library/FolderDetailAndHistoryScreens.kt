package com.pranavplayer.app.feature.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.core.database.WatchLogEntity
import com.pranavplayer.app.core.datastore.SortSpec
import com.pranavplayer.app.core.datastore.VideoFilter
import com.pranavplayer.app.core.datastore.VideoLayoutMode
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.SeriesGroup
import com.pranavplayer.app.core.media.VideoItem
import com.pranavplayer.app.core.ui.components.EmptyStateView
import com.pranavplayer.app.core.ui.components.GridFastScroller
import com.pranavplayer.app.core.ui.components.ListFastScroller
import com.pranavplayer.app.core.ui.components.MetadataPill
import com.pranavplayer.app.core.ui.components.SortAndFilterBottomSheet
import com.pranavplayer.app.core.ui.components.VideoThumbnailBox
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.PranavSpace
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.pranavplayer.app.core.ui.components.MediaThumbnail
import com.pranavplayer.app.core.ui.motion.pressTilt3D
import com.pranavplayer.app.core.ui.shaders.liquidGlassSheen
import com.pranavplayer.app.core.ui.theme.LocalPranavTokens

@OptIn(ExperimentalMaterial3Api::class)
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
                title = { Text(folderName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { showSort = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sort") }
                    IconButton(onClick = onCycleLayout) { Icon(if (uiState.preferences.videoLayoutMode == VideoLayoutMode.GRID) Icons.Rounded.ViewList else Icons.Rounded.GridView, "Switch layout") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val cols = when {
                maxWidth >= 840.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
            }
            if (videos.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Rounded.Movie,
                    title = "No Videos in Folder",
                    subtitle = if (uiState.preferences.activeFilter != VideoFilter.ALL) "Current filter hides videos in this folder." else "This folder has no playable videos.",
                    actionLabel = if (uiState.preferences.activeFilter != VideoFilter.ALL) "Reset Filter" else "Back",
                    onAction = if (uiState.preferences.activeFilter != VideoFilter.ALL) { { onSelectFilter(VideoFilter.ALL) } } else onBack,
                )
            } else if (uiState.preferences.videoLayoutMode == VideoLayoutMode.GRID) {
                LazyVerticalGrid(state = gridState, columns = GridCells.Fixed(cols), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
                    items(videos, key = { it.mediaKey }) { v ->
                        GridVideoCard(v, cleanMode, v.mediaKey in uiState.selectedMediaKeys, uiState.isSelectionMode, "", { if (uiState.isSelectionMode) onToggleSelect(v) else onPlayVideo(v) }, { if (uiState.isSelectionMode) onToggleSelect(v) else onVideoMenu(v) }, { onVideoMenu(v) })
                    }
                }
                GridFastScroller(gridState, videos.size, { videos.getOrNull(it)?.cleanTitle?.take(1)?.uppercase().orEmpty() }, Modifier.align(Alignment.CenterEnd))
            } else {
                LazyColumn(state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    items(videos, key = { it.mediaKey }) { v ->
                        DetailedVideoRow(v, cleanMode, v.mediaKey in uiState.selectedMediaKeys, uiState.isSelectionMode, "", { if (uiState.isSelectionMode) onToggleSelect(v) else onPlayVideo(v) }, { if (uiState.isSelectionMode) onToggleSelect(v) else onVideoMenu(v) }, { onVideoMenu(v) })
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
 * Watch Log presented as "History" inside More (Phase 4 / Section 6).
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
    val seriesGroups = remember(filtered) { filtered.filter { it.isSeries }.groupBy { it.showName ?: it.cleanTitle } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("History", fontWeight = FontWeight.SemiBold)
                        Text("Watched movies & series", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = {
                    if (filtered.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                val plainText = buildString {
                                    movies.forEach { m -> appendLine(if (m.year != null) "${m.cleanTitle} (${m.year})" else m.cleanTitle) }
                                    seriesGroups.forEach { (show, eps) -> appendLine("$show (${eps.size} episode${if (eps.size == 1) "" else "s"})") }
                                }.trim()
                                clipboard.setText(AnnotatedString(plainText))
                                scope.launch { snackbar.showSnackbar("Copied watched history list") }
                            },
                        ) { Icon(Icons.Rounded.ContentCopy, "Copy watched history") }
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
                placeholder = { Text("Search history…") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (search.isNotEmpty()) IconButton(onClick = { search = "" }) { Icon(Icons.Rounded.Close, "Clear") } },
                singleLine = true,
                shape = PranavShapes.Card,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )

            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(WatchLogFilter.entries, key = { it.name }) { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                }
            }

            if (filtered.isEmpty()) {
                val filteredOut = filter != WatchLogFilter.ALL || search.isNotBlank()
                EmptyStateView(
                    icon = Icons.Rounded.Movie,
                    title = if (filteredOut) "No Matching History" else "No Watch History Yet",
                    subtitle = if (filteredOut) "Clear search or filters to view all watched titles." else "Videos you watch will appear here automatically.",
                    actionLabel = if (filteredOut) "Reset Filter" else "Back",
                    onAction = if (filteredOut) { { filter = WatchLogFilter.ALL; search = "" } } else onBack,
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    seriesGroups.forEach { (showTitle, episodes) ->
                        val isExpanded = expandedShows[showTitle] == true
                        item(key = "show_$showTitle") {
                            Surface(Modifier.fillMaxWidth(), shape = PranavShapes.Card, color = MaterialTheme.colorScheme.surfaceContainer, border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder)) {
                                Column(Modifier.padding(14.dp)) {
                                    Row(Modifier.fillMaxWidth().clickable { expandedShows[showTitle] = !isExpanded }, verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Tv, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(showTitle, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text("${episodes.size} episode${if (episodes.size == 1) "" else "s"} · ${FormatUtils.formatDateTime(episodes.maxOf { it.watchedAt })}", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Icon(if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                                    }
                                    AnimatedVisibility(visible = isExpanded) {
                                        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            episodes.sortedWith(compareBy({ it.season ?: 0 }, { it.episode ?: 0 })).forEach { ep ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().clip(PranavShapes.Thumbnail).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable { onReplay(ep) }.padding(horizontal = 12.dp, vertical = 10.dp),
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
                                                    MetadataPill(if (ep.isCompleted) "Watched" else "${ep.completionPercent}%", if (ep.isCompleted) LocalPranavColors.current.badgeNew.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer, if (ep.isCompleted) LocalPranavColors.current.badgeNew else MaterialTheme.colorScheme.onPrimaryContainer)
                                                    IconButton(onClick = { onRemove(ep.mediaKey) }, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.DeleteOutline, "Remove", Modifier.size(18.dp)) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    items(movies, key = { it.mediaKey }) { movie ->
                        Surface(Modifier.fillMaxWidth().clip(PranavShapes.Card).clickable { onReplay(movie) }, shape = PranavShapes.Card, color = MaterialTheme.colorScheme.surfaceContainer, border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder)) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Movie, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(if (movie.year != null) "${movie.cleanTitle} (${movie.year})" else movie.cleanTitle, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(FormatUtils.formatDateTime(movie.watchedAt), style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                MetadataPill(if (movie.isCompleted) "Watched" else "${movie.completionPercent}%", if (movie.isCompleted) LocalPranavColors.current.badgeNew.copy(alpha = 0.20f) else MaterialTheme.colorScheme.primaryContainer, if (movie.isCompleted) LocalPranavColors.current.badgeNew else MaterialTheme.colorScheme.onPrimaryContainer)
                                IconButton(onClick = { onRemove(movie.mediaKey) }, modifier = Modifier.size(PranavSpace.MinTouchTarget)) { Icon(Icons.Rounded.DeleteOutline, "Remove", Modifier.size(18.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesDetailScreen(
    showName: String,
    series: SeriesGroup?,
    cleanTitleMode: Boolean,
    onBack: () -> Unit,
    onPlayEpisode: (VideoItem) -> Unit,
    onVideoMenu: (VideoItem) -> Unit,
) {
    val seasons = series?.seasons.orEmpty()
    var selectedSeason by remember(showName, seasons) { mutableStateOf(series?.resumeEpisode?.season ?: seasons.firstOrNull() ?: 1) }
    val seasonEpisodes = remember(series, selectedSeason) { series?.episodes?.filter { (it.season ?: 1) == selectedSeason }.orEmpty() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(showName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        series?.let { Text("${it.watchedCount} / ${it.totalEpisodes} watched", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (series == null) {
            EmptyStateView(Icons.Rounded.Tv, "Series Not Found", "Episodes for this show are no longer available.", "Back", onBack, modifier = Modifier.padding(padding))
            return@Scaffold
        }
        val colors = LocalPranavColors.current
        val tokens = LocalPranavTokens.current
        val watchedFraction = if (series.totalEpisodes > 0) (series.watchedCount.toFloat() / series.totalEpisodes.toFloat()).coerceIn(0f, 1f) else 0f
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(key = "show_hero_banner") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressTilt3D(maxTiltDeg = 4f)
                        .clip(PranavShapes.Card)
                        .clickable { onPlayEpisode(series.resumeEpisode) },
                    shape = PranavShapes.Card,
                    color = colors.glassCardFill,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, colors.glassHighlightBorder),
                    shadowElevation = 10.dp,
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                        MediaThumbnail(series.posterUri, showName, Modifier.fillMaxSize(), customImagePath = series.customThumbnailPath)
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.25f), Color.Transparent, Color.Black.copy(alpha = 0.90f))
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(showName, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${series.seasons.size} season${if (series.seasons.size == 1) "" else "s"} · ${series.watchedCount} / ${series.totalEpisodes} episodes watched",
                                style = TabularLabelSmall,
                                color = Color.White.copy(alpha = 0.80f),
                            )
                            Box(Modifier.fillMaxWidth().height(3.5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.24f))) {
                                Box(Modifier.fillMaxWidth(watchedFraction.coerceAtLeast(0.03f)).fillMaxHeight().clip(CircleShape).background(colors.accentGradient))
                            }
                            Surface(
                                onClick = { onPlayEpisode(series.resumeEpisode) },
                                shape = PranavShapes.Pill,
                                color = Color.Transparent,
                                border = BorderStroke(1.dp, colors.glassHighlightBorder),
                            ) {
                                Row(
                                    modifier = Modifier.background(colors.accentGradient).padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                    Text("Resume ${series.resumeLabel}", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
            if (seasons.size > 1) {
                item(key = "season_chips") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(seasons, key = { it }) { s ->
                            FilterChip(selected = selectedSeason == s, onClick = { selectedSeason = s }, label = { Text("Season $s") })
                        }
                    }
                }
            }
            items(seasonEpisodes, key = { it.mediaKey }) { ep ->
                val meta = listOfNotNull(ep.episodePill ?: "Episode", ep.resolutionBadge, ep.videoCodecBadge, FormatUtils.formatFileSize(ep.sizeBytes)).joinToString(" · ")
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressTilt3D(maxTiltDeg = 3f)
                        .clip(PranavShapes.Card)
                        .liquidGlassSheen(cornerRadius = 18.dp, isLight = tokens.isLightTheme)
                        .clickable { onPlayEpisode(ep) },
                    shape = PranavShapes.Card,
                    color = colors.glassCardFill,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, colors.glassHighlightBorder),
                    shadowElevation = 4.dp,
                ) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        VideoThumbnailBox(video = ep, modifier = Modifier.width(126.dp), showBadges = false)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(ep.effectiveTitle(cleanTitleMode), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(meta, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (ep.isWatched) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.CheckCircle, null, tint = colors.badgeNew, modifier = Modifier.size(14.dp))
                                    Text("Watched", style = TabularLabelSmall, color = colors.badgeNew, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        IconButton(onClick = { onVideoMenu(ep) }, modifier = Modifier.size(PranavSpace.MinTouchTarget)) { Icon(Icons.Rounded.MoreVert, "More", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}
