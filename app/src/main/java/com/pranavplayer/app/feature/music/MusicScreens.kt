package com.pranavplayer.app.feature.music

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.MusicFolderItem
import com.pranavplayer.app.core.media.MusicTrack
import com.pranavplayer.app.core.ui.components.AlbumArtwork
import com.pranavplayer.app.core.ui.components.EmptyStateView
import com.pranavplayer.app.core.ui.components.MetadataPill
import com.pranavplayer.app.core.ui.components.FavoriteHeartBurstButton
import com.pranavplayer.app.core.ui.components.ModernGlassIconButton
import com.pranavplayer.app.core.ui.components.MorphingPlayPauseButton
import com.pranavplayer.app.core.ui.components.PranavIconButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material.icons.rounded.GraphicEq
import com.pranavplayer.app.core.datastore.FftVisualizerMode
import com.pranavplayer.app.core.ui.components.WavyAudioSeekbar
import com.pranavplayer.app.core.ui.motion.FlipCard3D
import com.pranavplayer.app.core.ui.motion.coverflow3D
import com.pranavplayer.app.core.ui.motion.pressTilt3D
import com.pranavplayer.app.core.ui.motion.rememberGyroscopeTilt
import com.pranavplayer.app.core.ui.motion.rememberShaderTimeSeconds
import com.pranavplayer.app.core.ui.motion.scrollReveal3D
import com.pranavplayer.app.core.ui.shaders.liquidAuroraShader
import com.pranavplayer.app.core.ui.shaders.prismaticBorderShader
import com.pranavplayer.app.core.ui.theme.AnimatedEqualizerBars
import com.pranavplayer.core.nativebridge.AutotuneKey
import com.pranavplayer.core.nativebridge.AutotuneScale
import com.pranavplayer.core.nativebridge.EqPreset
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import com.pranavplayer.app.feature.player.DspEqSheetContent
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class MusicSubTab(val label: String) {
    FOLDERS("Folders"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    FAVORITES("Favorites"),
}

@Composable
fun MusicLibraryView(
    state: MusicPlayerUiState,
    activeTab: MusicSubTab,
    onSelectTab: (MusicSubTab) -> Unit,
    onPlayTracks: (List<MusicTrack>, Int, Boolean) -> Unit,
    onAddPlayNext: (MusicTrack) -> Unit,
    onToggleFavorite: (MusicTrack) -> Unit,
    onHideFolder: (MusicFolderItem) -> Unit,
    onHideTrackToVault: (MusicTrack) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedFolderPath by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MusicSubTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { selectedFolderPath = null; onSelectTab(tab) },
                    label = { Text(tab.label, maxLines = 1) },
                )
            }
        }

        if (state.tracks.isEmpty()) {
            EmptyStateView(
                Icons.Rounded.MusicNote,
                "No Music Found",
                "Audio files longer than ${state.preferences.junkAudioMinDurationSec}s appear here automatically (WhatsApp voice notes & tones excluded).",
            )
            return
        }

        when (activeTab) {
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
                    MusicTrackList(folderTracks, state.currentTrack?.mediaKey, onPlayTracks, onAddPlayNext, onToggleFavorite, onHideTrackToVault)
                } else {
                    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 152.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.folders, key = { it.path }) { folder ->
                            val folderTracks = remember(state.tracks, folder.path) { state.tracks.filter { it.folderPath == folder.path } }
                            var menu by remember { mutableStateOf(false) }
                            Surface(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { selectedFolderPath = folder.path },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                            ) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AlbumArtwork(folder.artworkUri, folder.name, Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(folder.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${folder.trackCount} songs · ${FormatUtils.formatFileSize(folder.totalSizeBytes)}", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { onPlayTracks(folderTracks, 0, false) }) { Icon(Icons.Rounded.PlayArrow, "Play Folder", tint = MaterialTheme.colorScheme.primary) }
                                    IconButton(onClick = { onPlayTracks(folderTracks, 0, true) }) { Icon(Icons.Rounded.Shuffle, "Shuffle Folder") }
                                    Box {
                                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Options") }
                                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                            DropdownMenuItem(text = { Text("Hide Folder") }, leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) }, onClick = { menu = false; onHideFolder(folder) })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            MusicSubTab.SONGS -> MusicTrackList(state.tracks, state.currentTrack?.mediaKey, onPlayTracks, onAddPlayNext, onToggleFavorite, onHideTrackToVault)
            MusicSubTab.FAVORITES -> {
                if (state.favorites.isEmpty()) EmptyStateView(Icons.Rounded.Favorite, "No Favorite Songs", "Tap the heart icon on any track to save it here.")
                else MusicTrackList(state.favorites, state.currentTrack?.mediaKey, onPlayTracks, onAddPlayNext, onToggleFavorite, onHideTrackToVault)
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
                LazyColumn(contentPadding = PaddingValues(top = 6.dp, bottom = 152.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (albums.size >= 2) {
                        item(key = "featured_albums_3d") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Featured Albums", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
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
                                                .width(156.dp)
                                                .coverflow3D(featuredRowState, "feat_$album", maxRotationY = 12f)
                                                .pressTilt3D(maxTiltDeg = 7f)
                                                .clip(RoundedCornerShape(18.dp))
                                                .clickable { onPlayTracks(list, 0, false) },
                                            shape = RoundedCornerShape(18.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                                        ) {
                                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                AlbumArtwork(firstTrack.albumArtUri, album, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)))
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
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).scrollReveal3D().pressTilt3D(maxTiltDeg = 5f).clip(RoundedCornerShape(16.dp)).clickable { onPlayTracks(list, 0, false) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                        ) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                AlbumArtwork(firstTrack.albumArtUri, album, Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(album, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${firstTrack.artist} · ${list.size} tracks", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Rounded.Album, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
            MusicSubTab.ARTISTS -> {
                val artists = remember(state.tracks) { state.tracks.groupBy { it.artist }.entries.sortedBy { it.key.lowercase() } }
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 152.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(artists, key = { it.key }) { (artist, list) ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).scrollReveal3D().pressTilt3D(maxTiltDeg = 5f).clip(RoundedCornerShape(16.dp)).clickable { onPlayTracks(list, 0, false) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                        ) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Person, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(artist, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${list.size} songs", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Rounded.PlayArrow, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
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
    onPlayTracks: (List<MusicTrack>, Int, Boolean) -> Unit,
    onAddPlayNext: (MusicTrack) -> Unit,
    onToggleFavorite: (MusicTrack) -> Unit,
    onHideTrackToVault: (MusicTrack) -> Unit,
) {
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 152.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(tracks, key = { _, it -> it.mediaKey }) { idx, track ->
            val isActive = track.mediaKey == activeMediaKey
            var menu by remember { mutableStateOf(false) }
            Surface(
                modifier = Modifier.fillMaxWidth().scrollReveal3D().pressTilt3D(maxTiltDeg = 4f).clip(RoundedCornerShape(14.dp)).clickable { onPlayTracks(tracks, idx, false) },
                shape = RoundedCornerShape(14.dp),
                color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, if (isActive) MaterialTheme.colorScheme.primary else LocalPranavColors.current.hairlineBorder),
            ) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    AlbumArtwork(track.albumArtUri, track.title, Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${track.artist} · ${FormatUtils.formatDuration(track.durationMs)}", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FavoriteHeartBurstButton(
                        isFavorite = track.isFavorite,
                        onClick = { onToggleFavorite(track) },
                        inactiveTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.size(34.dp)) { Icon(Icons.Rounded.MoreVert, "More", Modifier.size(18.dp)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Play Next") }, leadingIcon = { Icon(Icons.Rounded.QueuePlayNext, null) }, onClick = { menu = false; onAddPlayNext(track) })
                            DropdownMenuItem(text = { Text("Hide to Vault") }, leadingIcon = { Icon(Icons.Rounded.Lock, null) }, onClick = { menu = false; onHideTrackToVault(track) })
                        }
                    }
                }
            }
        }
    }
}

/**
 * Docked translucent Mini-Player shared across both Video and Music sections.
 * Supports swipe left/right to skip tracks, thin top progress line, and tap to expand Now Playing.
 */
@Composable
fun DockedMiniPlayer(
    state: MusicPlayerUiState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack ?: return
    var swipeAccum by remember { mutableFloatStateOf(0f) }
    val borderTime by rememberShaderTimeSeconds(active = state.isPlaying, speed = 0.85f)
    val progress = if (state.durationMs > 0L) (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .pressTilt3D(maxTiltDeg = 4f, pressedScale = 0.98f)
            .clip(RoundedCornerShape(16.dp))
            .prismaticBorderShader(16.dp, 1.3.dp, { borderTime }, enabled = state.isPlaying)
            .clickable(onClick = onExpand)
            .pointerInput(track.mediaKey) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (swipeAccum < -90f) onSkipNext()
                        else if (swipeAccum > 90f) onSkipPrev()
                        swipeAccum = 0f
                    },
                    onHorizontalDrag = { _, drag -> swipeAccum += drag },
                )
            },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(2.5.dp).background(LocalPranavColors.current.progressTrack)) {
                Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(LocalPranavColors.current.accentGradient))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AlbumArtwork(track.albumArtUri, track.title, Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                AnimatedEqualizerBars(isPlaying = state.isPlaying, modifier = Modifier.padding(end = 6.dp))
                MorphingPlayPauseButton(
                    isPlaying = state.isPlaying,
                    onClick = onTogglePlayPause,
                    buttonSize = 38.dp,
                )
                PranavIconButton(onClick = onSkipNext, size = 38.dp) { Icon(Icons.Rounded.SkipNext, "Next") }
            }
        }
    }
}

/**
 * Apple Music-Inspired Full-Screen Now Playing:
 * - Ultra-lightweight animated Canvas ambient radial gradient (locked at 120–144Hz on Adreno 619)
 * - Full-screen Interactive Synced .lrc Lyrics (spring-scaled active line, tap any line to seek)
 * - Rust Mid-Side Vocal Attenuation ("Sing" Mode 0–100%)
 * - Tap-able Lossless / Codec Quality Pill
 * - Up Next Queue sheet (reorder + remove) + Rust 10-band EQ / Speed / Sleep Timer
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NowPlayingScreen(
    state: MusicPlayerUiState,
    viewModel: MusicControllerViewModel,
    onCollapse: () -> Unit,
) {
    val track = state.currentTrack ?: return
    var showLyrics by remember { mutableStateOf(false) }
    var artFlipped by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }
    var showAutotuneSheet by remember { mutableStateOf(false) }
    var showSpeedSleepSheet by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showVocalSlider by remember { mutableStateOf(false) }
    var dragDownY by remember { mutableFloatStateOf(0f) }
    val auroraTime by rememberShaderTimeSeconds(active = true, speed = 0.72f)
    val gyroTilt by rememberGyroscopeTilt(enabled = !showLyrics)

    DisposableEffect(Unit) {
        viewModel.setVisualizerVisible(true)
        onDispose { viewModel.setVisualizerVisible(false) }
    }

    BackHandler(enabled = true) {
        when {
            showQueueSheet -> showQueueSheet = false
            showAutotuneSheet -> showAutotuneSheet = false
            showEqSheet -> showEqSheet = false
            showSpeedSleepSheet -> showSpeedSleepSheet = false
            showLyrics -> showLyrics = false
            artFlipped -> artFlipped = false
            else -> onCollapse()
        }
    }

    val lrcPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importLyricsFile(uri)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = dragDownY.coerceAtLeast(0f) }
                        .liquidAuroraShader(
                primaryColor = state.ambientPrimary,
                secondaryColor = state.ambientSecondary,
                baseColor = Color(0xFF07080C),
                timeProvider = { auroraTime },
                audioEnergyProvider = { state.audioEnergy },
            )
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragDownY > 180f) onCollapse()
                        dragDownY = 0f
                    },
                    onDragCancel = { dragDownY = 0f },
                    onVerticalDrag = { _, dy ->
                        if (dy > 0f || dragDownY > 0f) dragDownY = (dragDownY + dy).coerceAtLeast(0f)
                    },
                )
            },
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCollapse) { Icon(Icons.Rounded.KeyboardArrowDown, "Collapse", tint = Color.White, modifier = Modifier.size(30.dp)) }
                Surface(
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { showQualityDialog = !showQualityDialog },
                    color = Color.White.copy(alpha = 0.12f),
                ) {
                    Text(track.qualityBadge, style = TabularLabelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                }
                IconButton(onClick = { showSpeedSleepSheet = true }) { Icon(Icons.Rounded.Timer, "Timer & Speed", tint = Color.White) }
            }

            if (showQualityDialog) {
                Text(
                    "${track.mimeType} · ${FormatUtils.formatBitrate(track.bitrateBps)} · ${FormatUtils.formatFileSize(track.sizeBytes)}",
                    style = TabularLabelSmall,
                    color = Color.White.copy(alpha = 0.8f),
                )
            }

            Spacer(Modifier.height(10.dp))

            // Center Area: Artwork OR Interactive Synced .lrc Lyrics
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (!showLyrics) {
                    FlipCard3D(
                        flipped = artFlipped,
                        gyroTilt = gyroTilt,
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .aspectRatio(1f)
                            .pointerInput(Unit) {
                                detectTapGestures(onDoubleTap = { artFlipped = !artFlipped })
                            },
                        front = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    
                                    .clip(RoundedCornerShape(24.dp))
,
                            ) {
                                AlbumArtwork(track.albumArtUri, track.title, Modifier.fillMaxSize())
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                        .clip(CircleShape)
                                        .clickable { artFlipped = true },
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.62f),
                                ) {
                                    Icon(Icons.Rounded.FlipCameraAndroid, "Flip for Specs", tint = Color.White, modifier = Modifier.padding(8.dp).size(18.dp))
                                }
                            }
                        },
                        back = {
                            Surface(
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).clickable { artFlipped = false },
                                shape = RoundedCornerShape(24.dp),
                                color = Color(0xFF0E131D).copy(alpha = 0.88f),
                                border = BorderStroke(1.dp, LocalPranavColors.current.accentCyan.copy(alpha = 0.35f)),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(18.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Audio Specs & Quick EQ", style = MaterialTheme.typography.titleMedium, color = LocalPranavColors.current.accentCyan)
                                        Icon(Icons.Rounded.FlipCameraAndroid, "Flip back", tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Quality: ${track.qualityBadge}", style = TabularLabelSmall, color = Color.White)
                                        Text("Bitrate: ${FormatUtils.formatBitrate(track.bitrateBps)} · ${FormatUtils.formatFileSize(track.sizeBytes)}", style = TabularLabelSmall, color = Color.White.copy(alpha = 0.82f))
                                        Text("Folder: ${track.folderPath}", style = TabularLabelSmall, color = Color.White.copy(alpha = 0.72f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "Rust DSP: ${if (state.dspSettings.isFlatBypass) "Offload Fast-Path (Flat)" else "${state.eqPreset.label} · Boost ${state.dspSettings.boostPercent}%"}",
                                            style = TabularLabelSmall,
                                            color = LocalPranavColors.current.badgeNew,
                                        )
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(EqPreset.FLAT, EqPreset.CINEMA, EqPreset.DIALOGUE, EqPreset.BASS).forEach { preset ->
                                            FilterChip(
                                                selected = state.eqPreset == preset,
                                                onClick = { viewModel.updateDsp(state.dspSettings.copy(eqBandsDb = preset.bandsDb), preset) },
                                                label = { Text(preset.label, style = TabularLabelSmall) },
                                            )
                                        }
                                    }
                                }
                            }
                        },
                    )
                } else {
                    val lyrics = state.lyrics
                    if (lyrics.lines.isEmpty()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("No Synced Lyrics Found", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text("Place a matching .lrc file in the song folder or pick one now.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f), textAlign = TextAlign.Center)
                            OutlinedButton(onClick = { lrcPicker.launch(arrayOf("*/*")) }) {
                                Icon(Icons.Rounded.FileOpen, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Load .lrc File", color = Color.White)
                            }
                        }
                    } else {
                        val activeIdx = remember(lyrics.lines, state.positionMs) {
                            if (!lyrics.isSynced) -1
                            else lyrics.lines.indexOfLast { it.timestampMs <= state.positionMs }
                        }
                        val lyricListState = rememberLazyListState()
                        LaunchedEffect(activeIdx) {
                            if (activeIdx >= 0) lyricListState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
                        }
                        LazyColumn(
                            state = lyricListState,
                            contentPadding = PaddingValues(vertical = 48.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            itemsIndexed(lyrics.lines) { idx, line ->
                                val isCurrent = idx == activeIdx
                                val scale by animateFloatAsState(if (isCurrent) 1.06f else 0.96f, spring(dampingRatio = 0.75f, stiffness = 320f), label = "lrc_scale")
                                Text(
                                    text = line.text.ifBlank { "• • •" },
                                    color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.42f),
                                    fontSize = if (isCurrent) 24.sp else 20.sp,
                                    lineHeight = 30.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer { scaleX = scale; scaleY = scale }
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = lyrics.isSynced && line.timestampMs >= 0L) { viewModel.seekTo(line.timestampMs) }
                                        .padding(vertical = 4.dp, horizontal = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Real-Time 32-Band Rust FFT Audio Visualizer (0% CPU when Off)
            if (!showLyrics && state.preferences.fftVisualizerMode != FftVisualizerMode.OFF) {
                MusicVisualizerCanvas(
                    mode = state.preferences.fftVisualizerMode,
                    bins = state.fftBins,
                    primaryColor = MaterialTheme.colorScheme.primary,
                    secondaryColor = MaterialTheme.colorScheme.secondary,
                    isPlaying = state.isPlaying,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }

            // Sing / Mid-Side Vocal Reduction Slider (Rust DSP)
            if (showVocalSlider) {
                Surface(shape = RoundedCornerShape(16.dp), color = Color.Black.copy(alpha = 0.42f), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.MicOff, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sing ${state.dspSettings.vocalReductionPercent}%", style = TabularLabelSmall, color = Color.White, modifier = Modifier.width(64.dp))
                        Slider(
                            value = state.dspSettings.vocalReductionPercent.toFloat(),
                            onValueChange = { viewModel.setVocalReductionPercent(it.toInt()) },
                            valueRange = 0f..100f,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Track title + Favorite
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${track.artist} · ${track.album}", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FavoriteHeartBurstButton(isFavorite = track.isFavorite, onClick = { viewModel.toggleFavorite(track) })
            }

            // Expressive Wavy Glowing Audio Seekbar
            WavyAudioSeekbar(
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                isPlaying = state.isPlaying,
                onSeek = viewModel::seekTo,
                modifier = Modifier.padding(vertical = 4.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(FormatUtils.formatDuration(state.positionMs), style = TabularLabelSmall, color = Color.White.copy(alpha = 0.8f))
                Text(FormatUtils.formatDuration(state.durationMs), style = TabularLabelSmall, color = Color.White.copy(alpha = 0.8f))
            }

            Spacer(Modifier.height(10.dp))

            // Transport controls
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = viewModel::toggleShuffle) {
                    Icon(Icons.Rounded.Shuffle, "Shuffle", tint = if (state.shuffleEnabled) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.7f))
                }
                IconButton(onClick = viewModel::skipPrevious, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(34.dp))
                }
                MorphingPlayPauseButton(
                    isPlaying = state.isPlaying,
                    onClick = viewModel::togglePlayPause,
                    buttonSize = 68.dp,
                    containerColor = Color.White,
                    iconColor = Color.Black,
                )
                IconButton(onClick = viewModel::skipNext, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(34.dp))
                }
                IconButton(onClick = viewModel::cycleRepeat) {
                    val icon = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
                    Icon(icon, "Repeat", tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.7f))
                }
            }

            Spacer(Modifier.height(12.dp))

            // Bottom Modern Glass Utility Bar: Lyrics, AutoTune, Sing, FFT Visualizer, Rust EQ, Up Next
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                ModernGlassIconButton(Icons.Rounded.Lyrics, "Lyrics", { showLyrics = !showLyrics }, active = showLyrics, size = 42.dp, iconSize = 19.dp)
                ModernGlassIconButton(Icons.Rounded.AutoFixHigh, "AutoTune", { showAutotuneSheet = true }, active = state.dspSettings.isAutotuneActive, size = 42.dp, iconSize = 19.dp)
                ModernGlassIconButton(Icons.Rounded.MicOff, "Sing Vocal Cut", { showVocalSlider = !showVocalSlider }, active = state.dspSettings.vocalReductionPercent > 0 || showVocalSlider, size = 42.dp, iconSize = 19.dp)
                ModernGlassIconButton(Icons.Rounded.GraphicEq, "FFT Visualizer", viewModel::cycleFftVisualizerMode, active = state.preferences.fftVisualizerMode != FftVisualizerMode.OFF, size = 42.dp, iconSize = 19.dp)
                ModernGlassIconButton(Icons.Rounded.Equalizer, "Rust DSP EQ", { showEqSheet = true }, active = !state.dspSettings.isFlatBypass, size = 42.dp, iconSize = 19.dp)
                ModernGlassIconButton(Icons.AutoMirrored.Rounded.QueueMusic, "Up Next", { showQueueSheet = true }, size = 42.dp, iconSize = 19.dp)
            }
        }
    }

    if (showQueueSheet) {
        ModalBottomSheet(onDismissRequest = { showQueueSheet = false }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Up Next (${state.queue.size})", style = MaterialTheme.typography.titleLarge)
                LazyColumn(Modifier.height(340.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(state.queue, key = { idx, t -> "${idx}_${t.mediaKey}" }) { idx, item ->
                        val active = idx == state.currentQueueIndex
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { viewModel.jumpToQueueIndex(idx) }.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AlbumArtwork(item.albumArtUri, item.title, Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.title, color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.artist, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            if (idx > 0) IconButton(onClick = { viewModel.moveQueueItem(idx, idx - 1) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.ArrowUpward, null, Modifier.size(16.dp)) }
                            if (idx < state.queue.lastIndex) IconButton(onClick = { viewModel.moveQueueItem(idx, idx + 1) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.ArrowDownward, null, Modifier.size(16.dp)) }
                            IconButton(onClick = { viewModel.removeQueueItem(idx) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.DeleteOutline, "Remove", Modifier.size(16.dp)) }
                        }
                    }
                }
            }
        }
    }

    if (showAutotuneSheet) {
        val dsp = state.dspSettings
        ModalBottomSheet(onDismissRequest = { showAutotuneSheet = false }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Rust Real-Time AutoTune", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            if (dsp.isAutotuneActive) "Active · ${dsp.autotuneKey.label} ${dsp.autotuneScale.label} · ${dsp.autotuneStrengthPercent}%" else "Off (0% CPU · Offload Ready)",
                            style = TabularLabelSmall,
                            color = if (dsp.isAutotuneActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (dsp.isAutotuneActive) {
                        OutlinedButton(onClick = { viewModel.updateAutotune(strengthPercent = 0) }) { Text("Off") }
                    }
                }

                Text("Quick Vocal Presets", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = !dsp.isAutotuneActive,
                        onClick = { viewModel.updateAutotune(strengthPercent = 0) },
                        label = { Text("Off") },
                    )
                    FilterChip(
                        selected = dsp.autotuneStrengthPercent in 25..45 && dsp.autotuneRetuneSpeedPercent <= 45,
                        onClick = { viewModel.updateAutotune(strengthPercent = 35, scale = AutotuneScale.CHROMATIC, retuneSpeedPercent = 35) },
                        label = { Text("Natural Polish") },
                    )
                    FilterChip(
                        selected = dsp.autotuneStrengthPercent in 55..75 && dsp.autotuneScale == AutotuneScale.MAJOR,
                        onClick = { viewModel.updateAutotune(strengthPercent = 65, scale = AutotuneScale.MAJOR, retuneSpeedPercent = 68) },
                        label = { Text("Studio Pop") },
                    )
                    FilterChip(
                        selected = dsp.autotuneStrengthPercent >= 90 && dsp.autotuneRetuneSpeedPercent >= 90,
                        onClick = { viewModel.updateAutotune(strengthPercent = 100, scale = AutotuneScale.MINOR, retuneSpeedPercent = 100) },
                        label = { Text("Hard T-Pain") },
                    )
                    FilterChip(
                        selected = dsp.autotuneScale == AutotuneScale.PENTATONIC && dsp.isAutotuneActive,
                        onClick = { viewModel.updateAutotune(strengthPercent = 75, scale = AutotuneScale.PENTATONIC, retuneSpeedPercent = 75) },
                        label = { Text("Pentatonic Vibe") },
                    )
                }

                HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)

                Text("AutoTune Strength: ${dsp.autotuneStrengthPercent}%", style = TabularLabelSmall, color = MaterialTheme.colorScheme.primary)
                Slider(
                    value = dsp.autotuneStrengthPercent.toFloat(),
                    onValueChange = { viewModel.updateAutotune(strengthPercent = it.toInt()) },
                    valueRange = 0f..100f,
                )

                Text(
                    "Retune Speed: ${when { dsp.autotuneRetuneSpeedPercent >= 85 -> "Instant (Robotic)"; dsp.autotuneRetuneSpeedPercent >= 45 -> "Fast (Studio)"; else -> "Natural Glide" }} (${dsp.autotuneRetuneSpeedPercent}%)",
                    style = TabularLabelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Slider(
                    value = dsp.autotuneRetuneSpeedPercent.toFloat(),
                    onValueChange = { viewModel.updateAutotune(retuneSpeedPercent = it.toInt()) },
                    valueRange = 0f..100f,
                )

                HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)

                Text("Musical Key", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AutotuneKey.entries.forEach { k ->
                        FilterChip(
                            selected = dsp.autotuneKey == k,
                            onClick = { viewModel.updateAutotune(key = k, strengthPercent = if (dsp.autotuneStrengthPercent == 0) 65 else dsp.autotuneStrengthPercent) },
                            label = { Text(k.label) },
                        )
                    }
                }

                Text("Scale", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AutotuneScale.entries.forEach { sc ->
                        FilterChip(
                            selected = dsp.autotuneScale == sc,
                            onClick = { viewModel.updateAutotune(scale = sc, strengthPercent = if (dsp.autotuneStrengthPercent == 0) 65 else dsp.autotuneStrengthPercent) },
                            label = { Text(sc.label) },
                        )
                    }
                }
            }
        }
    }

    if (showEqSheet) {
        ModalBottomSheet(onDismissRequest = { showEqSheet = false }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Shared Rust Audio DSP", style = MaterialTheme.typography.titleLarge)
                DspEqSheetContent(
                    dsp = state.dspSettings,
                    activePreset = state.eqPreset,
                    onUpdateDsp = viewModel::updateDsp,
                )
            }
        }
    }

    if (showSpeedSleepSheet) {
        ModalBottomSheet(onDismissRequest = { showSpeedSleepSheet = false }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Playback Speed: %.2f×".format(state.playbackSpeed), style = MaterialTheme.typography.titleMedium)
                Slider(value = state.playbackSpeed, onValueChange = { viewModel.setPlaybackSpeed((it * 20).toInt() / 20f) }, valueRange = 0.5f..2.0f)
                Text("Sleep Timer (5s Fade-Out)", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 15, 30, 45, 60).forEach { m ->
                        FilterChip(selected = false, onClick = { viewModel.setSleepTimerMinutes(m); showSpeedSleepSheet = false }, label = { Text(if (m == 0) "Off" else "$m min") })
                    }
                }
            }
        }
    }
}
