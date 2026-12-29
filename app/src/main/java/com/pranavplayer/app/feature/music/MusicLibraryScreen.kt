package com.pranavplayer.app.feature.music

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.R
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.MusicFolderItem
import com.pranavplayer.app.core.media.MusicTrack
import com.pranavplayer.app.core.ui.components.AlbumArtwork
import com.pranavplayer.app.core.ui.components.EmptyStateView
import com.pranavplayer.app.core.ui.components.FavoriteHeartBurstButton
import com.pranavplayer.app.core.ui.components.ListFastScroller
import com.pranavplayer.app.core.ui.motion.coverflow3D
import com.pranavplayer.app.core.ui.motion.pressCardScale
import com.pranavplayer.app.core.ui.motion.pressTilt3D
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.PranavSpace
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.pranavplayer.app.core.ui.components.LiquidSegmentedPill
import com.pranavplayer.app.core.ui.shaders.liquidGlassSheen
import com.pranavplayer.app.core.ui.theme.AnimatedEqualizerBars
import com.pranavplayer.app.core.ui.theme.LocalPranavTokens

enum class MusicSubTab(val label: String, val labelRes: Int) {
    SONGS("Songs", R.string.tab_songs),
    ALBUMS("Albums", R.string.tab_albums),
    ARTISTS("Artists", R.string.tab_artists),
    FOLDERS("Folders", R.string.tab_folders),
}

internal fun letterBubbleFor(label: String): String {
    val ch = label.trim().firstOrNull()?.uppercaseChar() ?: return "#"
    return if (ch in 'A'..'Z') ch.toString() else "#"
}

/**
 * Phase 4 Music Library:
 * - Four tabs in spec order: Songs, Albums, Artists, Folders
 * - Fast scrollbar with letter index bubble on every tab
 * - Quiet surfaces with purposeful 3D depth on Featured Albums carousel only
 */
@Composable
fun MusicLibraryView(
    state: MusicPlayerUiState,
    activeTab: MusicSubTab,
    onSelectTab: (MusicSubTab) -> Unit,
    onRefresh: () -> Unit = {},
    onPlayTracks: (List<MusicTrack>, Int, Boolean) -> Unit,
    onAddPlayNext: (MusicTrack) -> Unit,
    onToggleFavorite: (MusicTrack) -> Unit,
    onHideFolder: (MusicFolderItem) -> Unit,
    onHideTrackToVault: (MusicTrack) -> Unit,
    onEditTrackTags: (MusicTrack) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedFolderPath by remember { mutableStateOf<String?>(null) }

    val colors = LocalPranavColors.current
    val tokens = LocalPranavTokens.current
    val songsLbl = stringResource(MusicSubTab.SONGS.labelRes)
    val albumsLbl = stringResource(MusicSubTab.ALBUMS.labelRes)
    val artistsLbl = stringResource(MusicSubTab.ARTISTS.labelRes)
    val foldersLbl = stringResource(MusicSubTab.FOLDERS.labelRes)

    Column(modifier = modifier.fillMaxSize()) {
        LiquidSegmentedPill(
            items = MusicSubTab.entries,
            selectedItem = activeTab,
            labelOf = {
                when (it) {
                    MusicSubTab.SONGS -> songsLbl
                    MusicSubTab.ALBUMS -> albumsLbl
                    MusicSubTab.ARTISTS -> artistsLbl
                    MusicSubTab.FOLDERS -> foldersLbl
                }
            },
            iconOf = {
                when (it) {
                    MusicSubTab.SONGS -> Icons.Rounded.MusicNote
                    MusicSubTab.ALBUMS -> Icons.Rounded.Album
                    MusicSubTab.ARTISTS -> Icons.Rounded.Person
                    MusicSubTab.FOLDERS -> Icons.Rounded.Folder
                }
            },
            onSelect = { selectedFolderPath = null; onSelectTab(it) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )

        if (state.tracks.isEmpty()) {
            EmptyStateView(
                icon = Icons.Rounded.MusicNote,
                title = "No Music Found",
                subtitle = "Audio files longer than ${state.preferences.junkAudioMinDurationSec}s appear here automatically.",
                actionLabel = "Scan Again",
                onAction = onRefresh,
            )
            return
        }

        when (activeTab) {
            MusicSubTab.SONGS -> {
                MusicTrackList(
                    tracks = state.tracks,
                    activeMediaKey = state.currentTrack?.mediaKey,
                    isPlaying = state.isPlaying,
                    showQuickPlayHeader = true,
                    onPlayTracks = onPlayTracks,
                    onAddPlayNext = onAddPlayNext,
                    onToggleFavorite = onToggleFavorite,
                    onHideTrackToVault = onHideTrackToVault,
                    onEditTrackTags = onEditTrackTags,
                )
            }

            MusicSubTab.ALBUMS -> {
                val albums = remember(state.tracks) {
                    state.tracks.groupBy { it.album }.mapValues { (_, items) ->
                        items.sortedWith(
                            compareBy<MusicTrack> { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
                                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
                        )
                    }.entries.sortedBy { it.key.lowercase() }
                }
                val featuredRowState = rememberLazyListState()
                val albumListState = rememberLazyListState()
                val hasFeatured = albums.size >= 2
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        state = albumListState,
                        contentPadding = PaddingValues(top = 10.dp, bottom = 152.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (hasFeatured) {
                            item(key = "featured_albums_3d") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(stringResource(R.string.featured_albums_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
                                    LazyRow(
                                        state = featuredRowState,
                                        flingBehavior = rememberSnapFlingBehavior(featuredRowState),
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(albums.take(10), key = { "feat_${it.key}" }) { (album, list) ->
                                            val firstTrack = list.firstOrNull() ?: return@items
                                            Surface(
                                                modifier = Modifier
                                                    .width(164.dp)
                                                    .coverflow3D(featuredRowState, "feat_$album", maxRotationY = 10f)
                                                    .pressTilt3D(maxTiltDeg = 6f)
                                                    .clip(PranavShapes.Card)
                                                    .liquidGlassSheen(cornerRadius = 18.dp, isLight = tokens.isLightTheme)
                                                    .clickable { onPlayTracks(list, 0, false) },
                                                shape = PranavShapes.Card,
                                                color = colors.glassCardFill,
                                                contentColor = MaterialTheme.colorScheme.onSurface,
                                                border = BorderStroke(1.dp, colors.glassHighlightBorder),
                                                shadowElevation = 6.dp,
                                            ) {
                                                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    AlbumArtwork(firstTrack.albumArtUri, album, Modifier.fillMaxWidth().aspectRatio(1f).clip(PranavShapes.Thumbnail))
                                                    Text(album, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(firstTrack.artist, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        items(albums, key = { it.key }) { (album, list) ->
                            val firstTrack = list.firstOrNull() ?: return@items
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .pressTilt3D(maxTiltDeg = 3.5f)
                                    .clip(PranavShapes.Card)
                                    .liquidGlassSheen(cornerRadius = 18.dp, isLight = tokens.isLightTheme)
                                    .clickable { onPlayTracks(list, 0, false) },
                                shape = PranavShapes.Card,
                                color = colors.glassCardFill,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(1.dp, colors.glassHighlightBorder),
                                shadowElevation = 4.dp,
                            ) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AlbumArtwork(firstTrack.albumArtUri, album, Modifier.size(56.dp).clip(PranavShapes.Thumbnail))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(album, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text("${firstTrack.artist} · ${list.size} tracks", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.Rounded.Album, null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    ListFastScroller(
                        listState = albumListState,
                        itemCount = albums.size + (if (hasFeatured) 1 else 0),
                        labelForIndex = { idx ->
                            val adj = if (hasFeatured) (idx - 1).coerceAtLeast(0) else idx
                            albums.getOrNull(adj)?.key?.let(::letterBubbleFor).orEmpty()
                        },
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }

            MusicSubTab.ARTISTS -> {
                val artists = remember(state.tracks) { state.tracks.groupBy { it.artist }.entries.sortedBy { it.key.lowercase() } }
                val artistListState = rememberLazyListState()
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        state = artistListState,
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 152.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(artists, key = { it.key }) { (artist, list) ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pressCardScale()
                                    .clip(PranavShapes.Card)
                                    .liquidGlassSheen(cornerRadius = 18.dp, isLight = tokens.isLightTheme)
                                    .clickable { onPlayTracks(list, 0, false) },
                                shape = PranavShapes.Card,
                                color = colors.glassCardFill,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(1.dp, colors.glassHighlightBorder),
                                shadowElevation = 4.dp,
                            ) {
                                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(Brush.linearGradient(listOf(colors.accentCyan.copy(alpha = 0.24f), colors.accentViolet.copy(alpha = 0.18f)))),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Person, null, tint = colors.accentCyan, modifier = Modifier.size(24.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(artist, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text("${list.size} songs", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.Rounded.PlayArrow, null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    ListFastScroller(
                        listState = artistListState,
                        itemCount = artists.size,
                        labelForIndex = { idx -> artists.getOrNull(idx)?.key?.let(::letterBubbleFor).orEmpty() },
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }

            MusicSubTab.FOLDERS -> {
                if (selectedFolderPath != null) {
                    val folderTracks = remember(state.tracks, selectedFolderPath) { state.tracks.filter { it.folderPath == selectedFolderPath } }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { selectedFolderPath = null }) { Text("← All Folders") }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { onPlayTracks(folderTracks, 0, false) }) { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Play") }
                            OutlinedButton(onClick = { onPlayTracks(folderTracks, 0, true) }) { Icon(Icons.Rounded.Shuffle, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Shuffle") }
                        }
                    }
                    MusicTrackList(folderTracks, state.currentTrack?.mediaKey, state.isPlaying, false, onPlayTracks, onAddPlayNext, onToggleFavorite, onHideTrackToVault, onEditTrackTags)
                } else {
                    val folderListState = rememberLazyListState()
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        LazyColumn(
                            state = folderListState,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 152.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(state.folders, key = { it.path }) { folder ->
                                val folderTracks = remember(state.tracks, folder.path) { state.tracks.filter { it.folderPath == folder.path } }
                                var menu by remember { mutableStateOf(false) }
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressCardScale()
                                        .clip(PranavShapes.Card)
                                        .liquidGlassSheen(cornerRadius = 18.dp, isLight = tokens.isLightTheme)
                                        .clickable { selectedFolderPath = folder.path },
                                    shape = PranavShapes.Card,
                                    color = colors.glassCardFill,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    border = BorderStroke(1.dp, colors.glassHighlightBorder),
                                    shadowElevation = 4.dp,
                                ) {
                                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        AlbumArtwork(folder.artworkUri, folder.name, Modifier.size(54.dp).clip(PranavShapes.Thumbnail))
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(folder.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text("${folder.trackCount} songs · ${FormatUtils.formatFileSize(folder.totalSizeBytes)}", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(onClick = { onPlayTracks(folderTracks, 0, false) }, modifier = Modifier.size(PranavSpace.MinTouchTarget)) { Icon(Icons.Rounded.PlayArrow, "Play ${folder.name}", tint = MaterialTheme.colorScheme.primary) }
                                        Box {
                                            IconButton(onClick = { menu = true }, modifier = Modifier.size(PranavSpace.MinTouchTarget)) { Icon(Icons.Rounded.MoreVert, "Options for ${folder.name}") }
                                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                                DropdownMenuItem(text = { Text("Shuffle Folder") }, leadingIcon = { Icon(Icons.Rounded.Shuffle, null) }, onClick = { menu = false; onPlayTracks(folderTracks, 0, true) })
                                                DropdownMenuItem(text = { Text("Hide Folder") }, leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) }, onClick = { menu = false; onHideFolder(folder) })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        ListFastScroller(
                            listState = folderListState,
                            itemCount = state.folders.size,
                            labelForIndex = { idx -> state.folders.getOrNull(idx)?.name?.let(::letterBubbleFor).orEmpty() },
                            modifier = Modifier.align(Alignment.CenterEnd),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicTrackList(
    tracks: List<MusicTrack>,
    activeMediaKey: String?,
    isPlaying: Boolean = false,
    showQuickPlayHeader: Boolean = false,
    onPlayTracks: (List<MusicTrack>, Int, Boolean) -> Unit,
    onAddPlayNext: (MusicTrack) -> Unit,
    onToggleFavorite: (MusicTrack) -> Unit,
    onHideTrackToVault: (MusicTrack) -> Unit,
    onEditTrackTags: (MusicTrack) -> Unit = {},
) {
    val listState = rememberLazyListState()
    val colors = LocalPranavColors.current
    val tokens = LocalPranavTokens.current
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 152.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (showQuickPlayHeader && tracks.isNotEmpty()) {
                item(key = "music_quick_actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = { onPlayTracks(tracks, 0, true) },
                            shape = PranavShapes.Pill,
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, colors.glassHighlightBorder),
                            shadowElevation = 6.dp,
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.accentGradient)
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Shuffle, null, tint = colors.onAccent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Shuffle All (${tracks.size})", style = MaterialTheme.typography.labelLarge, color = colors.onAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                        Surface(
                            onClick = { onPlayTracks(tracks, 0, false) },
                            shape = PranavShapes.Pill,
                            color = colors.glassCardFill,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(1.dp, colors.glassHighlightBorder),
                            shadowElevation = 4.dp,
                            modifier = Modifier.weight(0.78f),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = colors.accentCyan, modifier = Modifier.size(19.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Play All", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            itemsIndexed(tracks, key = { _, it -> it.mediaKey }) { idx, track ->
                val isActive = track.mediaKey == activeMediaKey
                var menu by remember { mutableStateOf(false) }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressCardScale()
                        .clip(PranavShapes.Card)
                        .liquidGlassSheen(cornerRadius = 18.dp, isLight = tokens.isLightTheme)
                        .clickable { onPlayTracks(tracks, idx, false) },
                    shape = PranavShapes.Card,
                    color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f) else colors.glassCardFill,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = if (isActive) BorderStroke(1.2.dp, colors.accentCyan) else BorderStroke(1.dp, colors.glassHighlightBorder),
                    shadowElevation = if (isActive) 6.dp else 3.dp,
                ) {
                    Row(Modifier.fillMaxWidth().padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
                        AlbumArtwork(track.albumArtUri, track.title, Modifier.size(48.dp).clip(PranavShapes.Thumbnail), customImagePath = track.customThumbnailPath)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.title, style = MaterialTheme.typography.bodyLarge, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium, color = if (isActive) colors.accentCyan else MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("${track.artist} · ${FormatUtils.formatDuration(track.durationMs)}", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (isActive) {
                            AnimatedEqualizerBars(isPlaying = isPlaying, modifier = Modifier.padding(end = 6.dp))
                        }
                        FavoriteHeartBurstButton(isFavorite = track.isFavorite, onClick = { onToggleFavorite(track) }, inactiveTint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box {
                            IconButton(onClick = { menu = true }, modifier = Modifier.size(PranavSpace.MinTouchTarget)) { Icon(Icons.Rounded.MoreVert, "More for ${track.title}", Modifier.size(20.dp)) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Play Next") }, leadingIcon = { Icon(Icons.Rounded.QueuePlayNext, null) }, onClick = { menu = false; onAddPlayNext(track) })
                                DropdownMenuItem(text = { Text(stringResource(R.string.feature_tag_editor)) }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menu = false; onEditTrackTags(track) })
                                DropdownMenuItem(text = { Text("Hide to Vault") }, leadingIcon = { Icon(Icons.Rounded.Lock, null) }, onClick = { menu = false; onHideTrackToVault(track) })
                            }
                        }
                    }
                }
            }
        }
        ListFastScroller(
            listState = listState,
            itemCount = tracks.size,
            labelForIndex = { idx -> tracks.getOrNull(idx)?.title?.let(::letterBubbleFor).orEmpty() },
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}
