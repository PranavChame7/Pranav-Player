package com.pranavplayer.app.feature.playlists

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pranavplayer.app.core.database.PlaybackStateDao
import com.pranavplayer.app.core.database.PlaylistDao
import com.pranavplayer.app.core.database.PlaylistEntity
import com.pranavplayer.app.core.database.PlaylistItemEntity
import com.pranavplayer.app.core.database.PlaylistWithCount
import com.pranavplayer.app.core.database.VaultDao
import com.pranavplayer.app.core.database.VideoPlaybackStateEntity
import com.pranavplayer.app.core.database.WatchLogDao
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.ui.components.EmptyStateView
import com.pranavplayer.app.core.ui.components.MediaThumbnail
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class VideoPlaylistsUiState(
    val favorites: List<VideoPlaybackStateEntity> = emptyList(),
    val history: List<VideoPlaybackStateEntity> = emptyList(),
    val watchLogCount: Int = 0,
    val playlists: List<PlaylistWithCount> = emptyList(),
    val vaultCount: Int = 0,
    val stealthMode: Boolean = false,
)

@HiltViewModel
class VideoPlaylistsViewModel @Inject constructor(
    private val playbackStateDao: PlaybackStateDao,
    private val watchLogDao: WatchLogDao,
    private val playlistDao: PlaylistDao,
    private val vaultDao: VaultDao,
    private val prefsRepo: UserPreferencesRepository,
) : ViewModel() {

    val uiState: StateFlow<VideoPlaylistsUiState> = combine(
        playbackStateDao.observeFavorites(),
        playbackStateDao.observeHistory(),
        watchLogDao.observeAll(),
        playlistDao.observePlaylistsByType("VIDEO"),
        combine(vaultDao.observeAll(), prefsRepo.preferencesFlow) { v, p -> v.size to p.vaultStealthMode },
    ) { favs, hist, log, pls, (vaultCnt, stealth) ->
        VideoPlaylistsUiState(favs, hist, log.size, pls, vaultCnt, stealth)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), VideoPlaylistsUiState())

    fun observeItems(playlistId: Long): Flow<List<PlaylistItemEntity>> = playlistDao.observeItems(playlistId)
    fun createPlaylist(name: String) = viewModelScope.launch { if (name.isNotBlank()) playlistDao.insertPlaylist(PlaylistEntity(name = name.trim(), mediaType = "VIDEO")) }
    fun renamePlaylist(id: Long, name: String) = viewModelScope.launch { if (name.isNotBlank()) playlistDao.renamePlaylist(id, name.trim()) }
    fun deletePlaylist(id: Long) = viewModelScope.launch { playlistDao.deletePlaylist(id) }
    fun removeItem(itemId: Long) = viewModelScope.launch { playlistDao.deleteItem(itemId) }
    fun reorderItems(playlistId: Long, ids: List<Long>) = viewModelScope.launch { playlistDao.reorderItems(playlistId, ids) }
    fun removeFavorite(key: String) = viewModelScope.launch { playbackStateDao.setFavorite(key, false) }
    fun clearHistory() = viewModelScope.launch { playbackStateDao.clearHistory() }
}

@Composable
fun VideoPlaylistsTab(
    state: VideoPlaylistsUiState,
    onOpenFavorites: () -> Unit,
    onOpenWatchLog: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenStudio: () -> Unit = {},
    onOpenPlaylist: (PlaylistWithCount) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCreate by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<PlaylistWithCount?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "quick_collections") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CollectionTile(Icons.Rounded.Movie, "Watch Log", "${state.watchLogCount} titles", MaterialTheme.colorScheme.primary, onOpenWatchLog, Modifier.weight(1f))
                    CollectionTile(Icons.Rounded.Favorite, "Favorites", "${state.favorites.size} videos", Color(0xFFF43F5E), onOpenFavorites, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CollectionTile(Icons.Rounded.History, "History", "${state.history.size} played", MaterialTheme.colorScheme.secondary, onOpenHistory, Modifier.weight(1f))
                    if (!state.stealthMode) {
                        CollectionTile(Icons.Rounded.Lock, "Hidden Vault", "${state.vaultCount} locked", MaterialTheme.colorScheme.tertiary, onOpenVault, Modifier.weight(1f))
                    }
                }
            }
        }

        item(key = "offline_studio_card") {
            CollectionTile(
                Icons.Rounded.AutoFixHigh,
                "Offline Media Studio",
                "Extract Audio · Trim Clips · Duplicate Finder",
                MaterialTheme.colorScheme.primary,
                onOpenStudio,
                Modifier.fillMaxWidth(),
            )
        }

        item(key = "pl_hdr") {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Video Playlists", style = MaterialTheme.typography.titleMedium)
                FilledTonalButton(onClick = { showCreate = true }, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
        }

        if (state.playlists.isEmpty()) {
            item(key = "empty_pl") {
                EmptyStateView(Icons.AutoMirrored.Rounded.PlaylistPlay, "No Video Playlists", "Create watchlists or long-press videos to group them.", "Create Playlist", { showCreate = true })
            }
        } else {
            items(state.playlists, key = { it.id }) { pl ->
                var menu by remember { mutableStateOf(false) }
                Surface(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onOpenPlaylist(pl) },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                ) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pl.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${pl.itemCount} videos", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Options") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) }, onClick = { menu = false; renameTarget = pl })
                                DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDeletePlaylist(pl.id) })
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("New Playlist") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Playlist name") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { onCreatePlaylist(name); showCreate = false }, enabled = name.isNotBlank()) { Text("Create") } },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } },
        )
    }
    renameTarget?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Playlist") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { onRenamePlaylist(target.id, name); renameTarget = null }, enabled = name.isNotBlank()) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun CollectionTile(icon: ImageVector, title: String, subtitle: String, accent: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(10.dp), color = accent.copy(alpha = 0.16f), modifier = Modifier.size(38.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp)) }
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlistId: Long,
    playlistName: String,
    viewModel: VideoPlaylistsViewModel,
    onBack: () -> Unit,
    onPlayUri: (uri: String, title: String, key: String) -> Unit,
) {
    val dbItems by viewModel.observeItems(playlistId).collectAsStateWithLifecycle(initialValue = emptyList())
    val ordered = remember { mutableStateListOf<PlaylistItemEntity>() }
    LaunchedEffect(dbItems) { ordered.clear(); ordered.addAll(dbItems) }
    var draggingIdx by remember { mutableStateOf<Int?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val haptics = LocalHapticFeedback.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(playlistName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (ordered.isEmpty()) {
            EmptyStateView(Icons.AutoMirrored.Rounded.PlaylistPlay, "Playlist is Empty", "Add videos from any item menu.", modifier = Modifier.padding(padding))
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(ordered, key = { _, it -> it.id }) { idx, item ->
                    val dragging = draggingIdx == idx
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (dragging) 1f else 0f)
                            .graphicsLayer { translationY = if (dragging) dragY else 0f }
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPlayUri(item.uri, item.displayName, item.mediaKey) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, if (dragging) MaterialTheme.colorScheme.primary else LocalPranavColors.current.hairlineBorder),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.DragHandle, "Reorder", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp).padding(end = 6.dp).pointerInput(item.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); draggingIdx = ordered.indexOfFirst { it.id == item.id }; dragY = 0f },
                                        onDragEnd = { draggingIdx = null; dragY = 0f; viewModel.reorderItems(playlistId, ordered.map { it.id }) },
                                        onDragCancel = { draggingIdx = null; dragY = 0f },
                                        onDrag = { ch, amt ->
                                            ch.consume(); dragY += amt.y
                                            val cur = draggingIdx ?: return@detectDragGesturesAfterLongPress
                                            if (dragY > 140f && cur < ordered.lastIndex) { ordered.add(cur + 1, ordered.removeAt(cur)); draggingIdx = cur + 1; dragY -= 140f }
                                            else if (dragY < -140f && cur > 0) { ordered.add(cur - 1, ordered.removeAt(cur)); draggingIdx = cur - 1; dragY += 140f }
                                        },
                                    )
                                },
                            )
                            MediaThumbnail(Uri.parse(item.uri), item.displayName, Modifier.size(width = 72.dp, height = 44.dp).clip(RoundedCornerShape(8.dp)))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(FormatUtils.formatDuration(item.durationMs), style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (idx > 0) IconButton(onClick = { ordered.add(idx - 1, ordered.removeAt(idx)); viewModel.reorderItems(playlistId, ordered.map { it.id }) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.ArrowUpward, null, Modifier.size(16.dp)) }
                            if (idx < ordered.lastIndex) IconButton(onClick = { ordered.add(idx + 1, ordered.removeAt(idx)); viewModel.reorderItems(playlistId, ordered.map { it.id }) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.ArrowDownward, null, Modifier.size(16.dp)) }
                            IconButton(onClick = { viewModel.removeItem(item.id) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.DeleteOutline, "Remove", Modifier.size(18.dp)) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesAndHistoryScreen(
    title: String,
    items: List<VideoPlaybackStateEntity>,
    showClearAll: Boolean,
    onBack: () -> Unit,
    onClearAll: () -> Unit,
    onPlay: (VideoPlaybackStateEntity) -> Unit,
    onRemove: ((String) -> Unit)? = null,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = { if (showClearAll && items.isNotEmpty()) TextButton(onClick = onClearAll) { Text("Clear") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (items.isEmpty()) {
            EmptyStateView(Icons.Rounded.History, "Nothing Here Yet", "Played or favorited videos appear here.", modifier = Modifier.padding(padding))
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(items, key = { it.mediaKey }) { entry ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onPlay(entry) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            MediaThumbnail(Uri.parse(entry.uri), entry.displayName, Modifier.size(width = 86.dp, height = 52.dp).clip(RoundedCornerShape(10.dp)))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(entry.cleanTitle.ifBlank { entry.displayName.substringBeforeLast('.') }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (entry.isWatched) "Watched" else FormatUtils.formatRemaining(entry.durationMs, entry.positionMs),
                                    style = TabularLabelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (onRemove != null) IconButton(onClick = { onRemove(entry.mediaKey) }) { Icon(Icons.Rounded.DeleteOutline, "Remove") }
                        }
                    }
                }
            }
        }
    }
}
