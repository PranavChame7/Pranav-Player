package com.pranavplayer.app.feature.music

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.pranavplayer.app.R
import com.pranavplayer.app.core.datastore.FftVisualizerMode
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.ui.components.AlbumArtwork
import com.pranavplayer.app.core.ui.components.FavoriteHeartBurstButton
import com.pranavplayer.app.core.ui.components.ModernGlassIconButton
import com.pranavplayer.app.core.ui.components.ModernGlassPillButton
import com.pranavplayer.app.core.ui.components.MorphingPlayPauseButton
import com.pranavplayer.app.core.ui.components.WavyAudioSeekbar
import com.pranavplayer.app.core.ui.motion.FlipCard3D
import com.pranavplayer.app.core.ui.motion.LocalPranavMotionConfig
import com.pranavplayer.app.core.ui.motion.PranavMotion
import com.pranavplayer.app.core.ui.motion.rememberShaderTimeSeconds
import com.pranavplayer.app.core.ui.shaders.liquidAuroraShader
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.PranavPalette
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.PranavSpace
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import com.pranavplayer.app.feature.player.DspEqSheetContent
import com.pranavplayer.app.feature.player.formatPlaybackSpeed
import com.pranavplayer.core.nativebridge.AutotuneKey
import com.pranavplayer.core.nativebridge.AutotuneScale
import androidx.compose.foundation.border
import com.pranavplayer.app.core.ui.shaders.prismaticBorderShader

private enum class NowPlayingSwipePage(val label: String) {
    NONE(""),
    LYRICS("Lyrics"),
    QUEUE("Queue"),
}

/**
 * Phase 4 Now Playing Screen:
 * - Big artwork (flips to Lyrics), title, seek bar, five main controls (Shuffle, Prev, Play/Pause, Next, Repeat)
 * - Lyrics and Queue as swipe-up pages (swipe upward or tap bottom pills)
 * - EQ, Sleep Timer, and Speed combined in ONE Audio Tools sheet (no duplicate controls)
 * - Adaptive side-by-side layout on tablets, foldables, and landscape screens
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NowPlayingScreen(
    state: MusicPlayerUiState,
    viewModel: MusicControllerViewModel,
    onCollapse: () -> Unit,
) {
    val track = state.currentTrack ?: return
    var artFlippedToLyrics by remember { mutableStateOf(false) }
    var swipePage by remember { mutableStateOf(NowPlayingSwipePage.NONE) }
    var showAudioToolsSheet by remember { mutableStateOf(false) }
    var audioToolsTab by remember { mutableIntStateOf(0) } // 0=EQ, 1=Sleep Timer, 2=Speed
    var dragDeltaY by remember { mutableFloatStateOf(0f) }

    val motion = LocalPranavMotionConfig.current
    val auroraTime by rememberShaderTimeSeconds(active = true, speed = 0.65f)
    val animatedPrimary by animateColorAsState(
        targetValue = state.ambientPrimary,
        animationSpec = if (motion.isReduced) snap() else PranavMotion.trackChangeSpec(),
        label = "npAccent1",
    )
    val animatedSecondary by animateColorAsState(
        targetValue = state.ambientSecondary,
        animationSpec = if (motion.isReduced) snap() else PranavMotion.trackChangeSpec(),
        label = "npAccent2",
    )

    DisposableEffect(Unit) {
        viewModel.setVisualizerVisible(true)
        onDispose { viewModel.setVisualizerVisible(false) }
    }

    BackHandler(enabled = true) {
        when {
            showAudioToolsSheet -> showAudioToolsSheet = false
            swipePage != NowPlayingSwipePage.NONE -> swipePage = NowPlayingSwipePage.NONE
            artFlippedToLyrics -> artFlippedToLyrics = false
            else -> onCollapse()
        }
    }

    val lrcPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importLyricsFile(uri)
    }
    val lyricsFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) viewModel.grantLyricsFolder(treeUri)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = dragDeltaY.coerceAtLeast(0f) }
            .liquidAuroraShader(
                primaryColor = animatedPrimary,
                secondaryColor = animatedSecondary,
                baseColor = PranavPalette.MidnightBackground,
                timeProvider = { auroraTime },
                audioEnergyProvider = { state.audioEnergy },
            )
            .pointerInput(swipePage) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        when {
                            dragDeltaY > 160f -> {
                                if (swipePage != NowPlayingSwipePage.NONE) swipePage = NowPlayingSwipePage.NONE
                                else onCollapse()
                            }
                            dragDeltaY < -110f && swipePage == NowPlayingSwipePage.NONE -> {
                                swipePage = NowPlayingSwipePage.QUEUE
                            }
                        }
                        dragDeltaY = 0f
                    },
                    onDragCancel = { dragDeltaY = 0f },
                    onVerticalDrag = { _, dy ->
                        dragDeltaY = (dragDeltaY + dy).coerceIn(-200f, 360f)
                    },
                )
            },
    ) {
        val isWide = maxWidth >= 600.dp && maxWidth > maxHeight

        val artworkSection: @Composable (Modifier) -> Unit = { artMod ->
            Box(modifier = artMod, contentAlignment = Alignment.Center) {
                FlipCard3D(
                    flipped = artFlippedToLyrics,
                    modifier = Modifier
                        .fillMaxWidth(if (isWide) 0.90f else 0.90f)
                        .aspectRatio(1f)
                        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { artFlippedToLyrics = !artFlippedToLyrics }) },
                    front = {
                        AnimatedContent(
                            targetState = track,
                            contentKey = { it.mediaKey },
                            transitionSpec = {
                                if (motion.isReduced) fadeIn(snap()) togetherWith fadeOut(snap())
                                else (slideInHorizontally(PranavMotion.trackChangeSpec()) { it / 3 } + fadeIn(PranavMotion.trackChangeSpec())) togetherWith
                                    (slideOutHorizontally(PranavMotion.trackChangeSpec()) { -it / 3 } + fadeOut(PranavMotion.trackChangeSpec()))
                            },
                            label = "npArtSlide",
                        ) { activeTrack ->
                            val npColors = LocalPranavColors.current
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .clip(PranavShapes.Card)
                                    .prismaticBorderShader(
                                        cornerRadius = 18.dp,
                                        borderWidth = 1.6.dp,
                                        timeProvider = { auroraTime },
                                        cyanColor = animatedPrimary,
                                        violetColor = animatedSecondary,
                                        enabled = state.isPlaying,
                                    )
                                    .border(1.dp, npColors.glassHighlightBorder, PranavShapes.Card)
                            ) {
                                AlbumArtwork(activeTrack.albumArtUri, activeTrack.title, Modifier.fillMaxSize(), customImagePath = activeTrack.customThumbnailPath)
                                ModernGlassIconButton(
                                    icon = Icons.Rounded.Lyrics,
                                    contentDescription = stringResource(R.string.action_flip_lyrics),
                                    onClick = { artFlippedToLyrics = true },
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                                )
                            }
                        }
                    },
                    back = {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            shape = PranavShapes.Card,
                            color = PranavPalette.CinemaBackground.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        ) {
                            Box(Modifier.fillMaxSize().padding(16.dp)) {
                                LyricsPageContent(
                                    state = state,
                                    onSeekTo = viewModel::seekTo,
                                    onGrantFolder = { lyricsFolderPicker.launch(null) },
                                    onPickFile = { lrcPicker.launch(arrayOf("*/*")) },
                                )
                                ModernGlassIconButton(
                                    icon = Icons.Rounded.FlipCameraAndroid,
                                    contentDescription = stringResource(R.string.action_flip_artwork),
                                    onClick = { artFlippedToLyrics = false },
                                    modifier = Modifier.align(Alignment.TopEnd),
                                )
                            }
                        }
                    },
                )
            }
        }

        val controlsSection: @Composable (Modifier) -> Unit = { ctrlMod ->
            Column(modifier = ctrlMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!artFlippedToLyrics && state.preferences.fftVisualizerMode != FftVisualizerMode.OFF) {
                    val npColors = LocalPranavColors.current
                    MusicVisualizerCanvas(
                        mode = state.preferences.fftVisualizerMode,
                        bins = state.fftBins,
                        primaryColor = npColors.accentCyan,
                        secondaryColor = npColors.accentViolet,
                        isPlaying = state.isPlaying,
                    )
                }

                // Title + Favorite
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${track.artist} · ${track.album}", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.74f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FavoriteHeartBurstButton(isFavorite = track.isFavorite, onClick = { viewModel.toggleFavorite(track) })
                }

                // Seek bar
                Column {
                    WavyAudioSeekbar(positionMs = state.positionMs, durationMs = state.durationMs, isPlaying = state.isPlaying, onSeek = viewModel::seekTo)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(FormatUtils.formatDuration(state.positionMs), style = TabularLabelSmall, color = Color.White.copy(alpha = 0.8f))
                        Text(FormatUtils.formatDuration(state.durationMs), style = TabularLabelSmall, color = Color.White.copy(alpha = 0.8f))
                    }
                }

                // Five main controls: Shuffle, Prev, Play/Pause, Next, Repeat
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = viewModel::toggleShuffle, modifier = Modifier.size(PranavSpace.MinTouchTarget)) {
                        Icon(Icons.Rounded.Shuffle, "Shuffle", tint = if (state.shuffleEnabled) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f))
                    }
                    IconButton(onClick = viewModel::skipPrevious, modifier = Modifier.size(PranavSpace.MinTouchTarget)) {
                        Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.action_previous), tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                    MorphingPlayPauseButton(
                        isPlaying = state.isPlaying,
                        onClick = viewModel::togglePlayPause,
                        buttonSize = 68.dp,
                        containerColor = Color.White,
                        iconColor = Color.Black,
                    )
                    IconButton(onClick = viewModel::skipNext, modifier = Modifier.size(PranavSpace.MinTouchTarget)) {
                        Icon(Icons.Rounded.SkipNext, stringResource(R.string.action_next), tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                    IconButton(onClick = viewModel::cycleRepeat, modifier = Modifier.size(PranavSpace.MinTouchTarget)) {
                        val icon = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
                        Icon(icon, "Repeat mode", tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f))
                    }
                }

                // Bottom swipe-up pages switcher + combined EQ/Sleep/Speed sheet trigger
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    ModernGlassPillButton(
                        label = "Lyrics",
                        icon = Icons.Rounded.Lyrics,
                        active = swipePage == NowPlayingSwipePage.LYRICS,
                        onClick = { swipePage = NowPlayingSwipePage.LYRICS },
                    )
                    ModernGlassPillButton(
                        label = "Audio Tools",
                        icon = Icons.Rounded.Tune,
                        active = !state.dspSettings.isFlatBypass || state.sleepTimerEndMs > 0L || kotlin.math.abs(state.playbackSpeed - 1f) > 0.02f,
                        onClick = { showAudioToolsSheet = true },
                    )
                    ModernGlassPillButton(
                        label = "Queue",
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        active = swipePage == NowPlayingSwipePage.QUEUE,
                        onClick = { swipePage = NowPlayingSwipePage.QUEUE },
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            // Top Liquid Glass Bar
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ModernGlassIconButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Collapse Now Playing",
                    onClick = onCollapse,
                    size = 44.dp,
                    iconSize = 26.dp,
                )
                Surface(
                    shape = PranavShapes.Pill,
                    color = Color(0x880A0D14),
                    border = BorderStroke(1.dp, LocalPranavColors.current.glassHighlightBorder),
                ) {
                    Text(
                        track.qualityBadge,
                        style = TabularLabelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.size(44.dp))
            }

            if (isWide) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    artworkSection(Modifier.weight(1f).fillMaxHeight())
                    controlsSection(Modifier.weight(1f).verticalScroll(rememberScrollState()))
                }
            } else {
                artworkSection(Modifier.weight(1f).fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                controlsSection(Modifier.fillMaxWidth())
            }
        }

        // Swipe-Up Full Page for Lyrics & Queue
        AnimatedVisibility(
            visible = swipePage != NowPlayingSwipePage.NONE,
            enter = slideInVertically(PranavMotion.spatialDefault()) { it } + fadeIn(),
            exit = slideOutVertically(PranavMotion.spatialDefault()) { it } + fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                shape = PranavShapes.Sheet,
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.97f),
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        IconButton(onClick = { swipePage = NowPlayingSwipePage.NONE }, modifier = Modifier.size(PranavSpace.MinTouchTarget)) {
                            Icon(Icons.Rounded.Close, "Close page")
                        }
                    }
                    PrimaryTabRow(
                        selectedTabIndex = if (swipePage == NowPlayingSwipePage.QUEUE) 1 else 0,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Tab(selected = swipePage == NowPlayingSwipePage.LYRICS, onClick = { swipePage = NowPlayingSwipePage.LYRICS }, text = { Text("Lyrics") })
                        Tab(selected = swipePage == NowPlayingSwipePage.QUEUE, onClick = { swipePage = NowPlayingSwipePage.QUEUE }, text = { Text("Queue (${state.queue.size})") })
                    }
                    Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp)) {
                        if (swipePage == NowPlayingSwipePage.LYRICS) {
                            LyricsPageContent(
                                state = state,
                                onSeekTo = viewModel::seekTo,
                                onGrantFolder = { lyricsFolderPicker.launch(null) },
                                onPickFile = { lrcPicker.launch(arrayOf("*/*")) },
                                onDarkSurface = false,
                            )
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                                itemsIndexed(state.queue, key = { idx, t -> "${idx}_${t.mediaKey}" }) { idx, item ->
                                    val active = idx == state.currentQueueIndex
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clip(PranavShapes.Card).clickable { viewModel.jumpToQueueIndex(idx) }.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AlbumArtwork(item.albumArtUri, item.title, Modifier.size(44.dp).clip(PranavShapes.Thumbnail))
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(item.title, color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(item.artist, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                        }
                                        if (idx > 0) IconButton(onClick = { viewModel.moveQueueItem(idx, idx - 1) }, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.ArrowUpward, "Move up", Modifier.size(18.dp)) }
                                        if (idx < state.queue.lastIndex) IconButton(onClick = { viewModel.moveQueueItem(idx, idx + 1) }, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.ArrowDownward, "Move down", Modifier.size(18.dp)) }
                                        IconButton(onClick = { viewModel.removeQueueItem(idx) }, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.DeleteOutline, "Remove", Modifier.size(18.dp)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Combined ONE sheet for EQ, Sleep Timer, and Speed (Phase 4 / Section 6)
    if (showAudioToolsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAudioToolsSheet = false },
            shape = PranavShapes.Sheet,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Audio Tools", style = MaterialTheme.typography.titleLarge)
                PrimaryTabRow(
                    selectedTabIndex = audioToolsTab,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Tab(selected = audioToolsTab == 0, onClick = { audioToolsTab = 0 }, text = { Text("EQ") })
                    Tab(selected = audioToolsTab == 1, onClick = { audioToolsTab = 1 }, text = { Text("Sleep Timer") })
                    Tab(selected = audioToolsTab == 2, onClick = { audioToolsTab = 2 }, text = { Text("Speed") })
                }

                when (audioToolsTab) {
                    0 -> {
                        DspEqSheetContent(
                            dsp = state.dspSettings,
                            activePreset = state.eqPreset,
                            onUpdateDsp = viewModel::updateDsp,
                        )
                        if (state.preferences.experimentalFeaturesEnabled) {
                            HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                            Text("Experimental: AutoTune (${state.dspSettings.autotuneStrengthPercent}%)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            Slider(
                                value = state.dspSettings.autotuneStrengthPercent.toFloat(),
                                onValueChange = { viewModel.updateAutotune(strengthPercent = it.toInt()) },
                                valueRange = 0f..100f,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                AutotuneKey.entries.forEach { k ->
                                    FilterChip(selected = state.dspSettings.autotuneKey == k, onClick = { viewModel.updateAutotune(key = k) }, label = { Text(k.label) })
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                AutotuneScale.entries.forEach { sc ->
                                    FilterChip(selected = state.dspSettings.autotuneScale == sc, onClick = { viewModel.updateAutotune(scale = sc) }, label = { Text(sc.label) })
                                }
                            }
                        }
                    }
                    1 -> {
                        val remMin = ((state.sleepTimerEndMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L)
                        Text(
                            if (state.sleepTimerEndMs > System.currentTimeMillis()) "Active: ~${remMin + 1} min remaining (5s fade-out)" else "Sleep Timer Off (5s smooth fade-out)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 15, 30, 45, 60, 90).forEach { m ->
                                FilterChip(
                                    selected = false,
                                    onClick = { viewModel.setSleepTimerMinutes(m); showAudioToolsSheet = false },
                                    label = { Text(if (m == 0) "Off" else "$m min") },
                                )
                            }
                        }
                    }
                    else -> {
                        Text("Playback Speed: ${formatPlaybackSpeed(state.playbackSpeed)}×", style = MaterialTheme.typography.titleMedium)
                        Slider(
                            value = state.playbackSpeed,
                            onValueChange = { viewModel.setPlaybackSpeed((it * 20).toInt() / 20f) },
                            valueRange = 0.5f..2.0f,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { sp ->
                                FilterChip(
                                    selected = kotlin.math.abs(state.playbackSpeed - sp) < 0.02f,
                                    onClick = { viewModel.setPlaybackSpeed(sp) },
                                    label = { Text("${formatPlaybackSpeed(sp)}×") },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsPageContent(
    state: MusicPlayerUiState,
    onSeekTo: (Long) -> Unit,
    onGrantFolder: () -> Unit,
    onPickFile: () -> Unit,
    onDarkSurface: Boolean = true,
) {
    val lyrics = state.lyrics
    val motion = LocalPranavMotionConfig.current
    val fg = if (onDarkSurface) Color.White else MaterialTheme.colorScheme.onSurface
    val mutedFg = if (onDarkSurface) Color.White.copy(alpha = 0.48f) else MaterialTheme.colorScheme.onSurfaceVariant

    if (lyrics.lines.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.lyrics_empty_title), style = MaterialTheme.typography.titleMedium, color = fg)
                Text(stringResource(R.string.lyrics_empty_subtitle), style = MaterialTheme.typography.bodySmall, color = mutedFg, textAlign = TextAlign.Center)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onGrantFolder) {
                        Icon(Icons.Rounded.Folder, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.lyrics_grant_folder))
                    }
                    OutlinedButton(onClick = onPickFile) {
                        Icon(Icons.Rounded.FileOpen, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.lyrics_load_file))
                    }
                }
            }
        }
    } else {
        val activeIdx = remember(lyrics.lines, state.positionMs) {
            if (!lyrics.isSynced) -1 else lyrics.lines.indexOfLast { it.timestampMs <= state.positionMs }
        }
        val lyricListState = rememberLazyListState()
        LaunchedEffect(activeIdx) {
            if (activeIdx >= 0) lyricListState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
        }
        LazyColumn(
            state = lyricListState,
            contentPadding = PaddingValues(vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(lyrics.lines) { idx, line ->
                val isCurrent = idx == activeIdx
                val scale by animateFloatAsState(
                    targetValue = if (isCurrent) 1.04f else 0.96f,
                    animationSpec = if (motion.isReduced) snap() else PranavMotion.spatialDefault(),
                    label = "lrc_scale",
                )
                Text(
                    text = line.text.ifBlank { "• • •" },
                    color = if (isCurrent) fg else mutedFg,
                    fontSize = if (isCurrent) 20.sp else 16.sp,
                    lineHeight = 28.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                        .clip(PranavShapes.Thumbnail)
                        .clickable(enabled = lyrics.isSynced && line.timestampMs >= 0L) { onSeekTo(line.timestampMs) }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                )
            }
        }
    }
}
