package com.pranavplayer.app.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.core.database.BookmarkEntity
import com.pranavplayer.app.core.datastore.DecoderMode
import com.pranavplayer.app.core.datastore.SubtitleAppearance
import com.pranavplayer.app.core.media.ChapterMarker
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import com.pranavplayer.core.nativebridge.DownmixMode
import com.pranavplayer.core.nativebridge.DspSettings
import com.pranavplayer.core.nativebridge.EqPreset

enum class ActivePlayerSheet {
    NONE,
    DECODER,
    AUDIO_AND_DSP,
    SUBTITLES,
    SPEED,
    SYNC,
    TOOLS,
    CHAPTERS_BOOKMARKS,
    COLOR_FILTERS,
    SLEEP_TIMER,
}

data class EmbeddedTrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val selected: Boolean,
)

@Composable
fun AdaptivePlayerSheet(
    isLandscape: Boolean,
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (isLandscape) {
        var entered by remember { mutableStateOf(false) }
        var dismissDragX by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) { entered = true }
        AnimatedVisibility(
            visible = entered,
            enter = fadeIn() + slideInHorizontally(spring(dampingRatio = 0.84f, stiffness = 420f)) { it / 2 },
        ) {
        // Translucent glassmorphic non-pausing landscape side-sheet (zero GPU blur stall)
        Surface(
            modifier = Modifier
                .width(364.dp)
                .padding(12.dp)
                .graphicsLayer { translationX = dismissDragX.coerceAtLeast(0f) }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = { if (dismissDragX > 110f) onDismiss(); dismissDragX = 0f },
                        onDragCancel = { dismissDragX = 0f },
                        onHorizontalDrag = { _, dx -> dismissDragX = (dismissDragX + dx).coerceAtLeast(0f) },
                    )
                },
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, LocalPranavColors.current.accentCyan.copy(alpha = 0.20f)),
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Close, "Close") }
                }
                content()
            }
        }
        }
    } else {
        @OptIn(ExperimentalMaterial3Api::class)
        ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                content()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioAndDspSheetContent(
    audioTracks: List<EmbeddedTrackOption>,
    dsp: DspSettings,
    activePreset: EqPreset,
    onSelectAudioTrack: (EmbeddedTrackOption) -> Unit,
    onUpdateDsp: (DspSettings, EqPreset) -> Unit,
) {
    val freqLabels = listOf("31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K")

    if (audioTracks.isNotEmpty()) {
        Text("Audio Tracks", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        audioTracks.forEach { t ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onSelectAudioTrack(t) }.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t.label, style = MaterialTheme.typography.bodyMedium, color = if (t.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                if (t.selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            }
        }
        HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
    }

    Text("Rust Audio DSP · Boost ${dsp.boostPercent}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    Slider(
        value = dsp.boostPercent.toFloat(),
        onValueChange = { onUpdateDsp(dsp.copy(boostPercent = it.toInt()), activePreset) },
        valueRange = 100f..200f,
    )

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Night Mode (DRC)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text("Lifts quiet dialogue, tames explosions", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = dsp.nightMode, onCheckedChange = { onUpdateDsp(dsp.copy(nightMode = it), activePreset) })
    }

    Text("Bass Boost: +${dsp.bassBoostDb.toInt()} dB", style = MaterialTheme.typography.bodySmall)
    Slider(
        value = dsp.bassBoostDb,
        onValueChange = { onUpdateDsp(dsp.copy(bassBoostDb = it), activePreset) },
        valueRange = 0f..12f,
    )

    Text("Channel Downmix", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DownmixMode.entries.forEach { dm ->
            FilterChip(
                selected = dsp.downmixMode == dm,
                onClick = { onUpdateDsp(dsp.copy(downmixMode = dm), activePreset) },
                label = { Text(dm.label) },
            )
        }
    }

    Text("10-Band Parametric EQ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EqPreset.entries.forEach { preset ->
            FilterChip(
                selected = activePreset == preset,
                onClick = {
                    val bands = if (preset == EqPreset.CUSTOM) dsp.eqBandsDb else preset.bandsDb
                    onUpdateDsp(dsp.copy(eqBandsDb = bands), preset)
                },
                label = { Text(preset.label) },
            )
        }
    }

    dsp.eqBandsDb.forEachIndexed { idx, gain ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(freqLabels[idx], style = TabularLabelSmall, modifier = Modifier.width(34.dp))
            Slider(
                value = gain,
                onValueChange = { newVal ->
                    val updated = dsp.eqBandsDb.toMutableList().apply { this[idx] = newVal }
                    onUpdateDsp(dsp.copy(eqBandsDb = updated), EqPreset.CUSTOM)
                },
                valueRange = -12f..12f,
                modifier = Modifier.weight(1f),
            )
            Text("%+.0f".format(gain), style = TabularLabelSmall, modifier = Modifier.width(30.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubtitlesSheetContent(
    embeddedTracks: List<EmbeddedTrackOption>,
    primaryExternal: ExternalSubtitleTrack?,
    secondaryExternal: ExternalSubtitleTrack?,
    appearance: SubtitleAppearance,
    onSelectEmbedded: (EmbeddedTrackOption?) -> Unit,
    onPickPrimaryExternal: () -> Unit,
    onPickSecondaryExternal: () -> Unit,
    onClearExternal: (Boolean) -> Unit,
    onUpdateAppearance: (SubtitleAppearance) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onPickPrimaryExternal, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
            Icon(Icons.Rounded.Subtitles, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Primary File", maxLines = 1)
        }
        OutlinedButton(onClick = onPickSecondaryExternal, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
            Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Dual Top Sub", maxLines = 1)
        }
    }

    primaryExternal?.let { ext ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Primary: ${ext.name} (${ext.encoding})", style = TabularLabelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            TextButton(onClick = { onClearExternal(false) }) { Text("Clear") }
        }
    }
    secondaryExternal?.let { ext ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Top Dual: ${ext.name}", style = TabularLabelSmall, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
            TextButton(onClick = { onClearExternal(true) }) { Text("Clear") }
        }
    }

    if (embeddedTracks.isNotEmpty()) {
        Text("Embedded Subtitles", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Row(Modifier.fillMaxWidth().clickable { onSelectEmbedded(null) }.padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Off (Disable Embedded)", style = MaterialTheme.typography.bodyMedium)
            if (embeddedTracks.none { it.selected }) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        embeddedTracks.forEach { t ->
            Row(Modifier.fillMaxWidth().clickable { onSelectEmbedded(t) }.padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(t.label, style = MaterialTheme.typography.bodyMedium, color = if (t.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                if (t.selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            }
        }
    }

    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
    Text("Appearance & Styling", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

    Text("Font Size: ${appearance.fontSizeSp.toInt()} sp", style = TabularLabelSmall)
    Slider(value = appearance.fontSizeSp, onValueChange = { onUpdateAppearance(appearance.copy(fontSizeSp = it)) }, valueRange = 13f..34f)

    Text("Background Opacity: ${(appearance.backgroundAlpha * 100).toInt()}%", style = TabularLabelSmall)
    Slider(value = appearance.backgroundAlpha, onValueChange = { onUpdateAppearance(appearance.copy(backgroundAlpha = it)) }, valueRange = 0f..0.9f)

    Text("Bottom Position: ${appearance.bottomMarginPercent.toInt()}%", style = TabularLabelSmall)
    Slider(value = appearance.bottomMarginPercent, onValueChange = { onUpdateAppearance(appearance.copy(bottomMarginPercent = it)) }, valueRange = 2f..28f)

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = appearance.bold, onClick = { onUpdateAppearance(appearance.copy(bold = !appearance.bold)) }, label = { Text("Bold") })
        FilterChip(selected = appearance.italic, onClick = { onUpdateAppearance(appearance.copy(italic = !appearance.italic)) }, label = { Text("Italic") })
        FilterChip(selected = appearance.overrideAssStyles, onClick = { onUpdateAppearance(appearance.copy(overrideAssStyles = !appearance.overrideAssStyles)) }, label = { Text("Override ASS") })
        FilterChip(selected = appearance.textColorArgb == 0xFFFFFFFF, onClick = { onUpdateAppearance(appearance.copy(textColorArgb = 0xFFFFFFFF)) }, label = { Text("White") })
        FilterChip(selected = appearance.textColorArgb == 0xFFFDE047, onClick = { onUpdateAppearance(appearance.copy(textColorArgb = 0xFFFDE047)) }, label = { Text("Yellow") })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SyncSheetContent(
    audioDelayMs: Long,
    subtitleDelayMs: Long,
    isBluetoothConnected: Boolean,
    savedBtDelayMs: Long,
    onAudioDelayChange: (Long) -> Unit,
    onSaveBtPreset: (Long) -> Unit,
    onSubtitleDelayChange: (Long) -> Unit,
    onApplySubtitleFps: (Double, Double) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Audio Delay (Bidirectional)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text("%+d ms".format(audioDelayMs), style = TabularLabelSmall, fontWeight = FontWeight.Bold)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onAudioDelayChange((audioDelayMs - 50L).coerceIn(-5000L, 5000L)) }) { Icon(Icons.Rounded.Remove, "-50ms") }
        Slider(value = audioDelayMs.toFloat(), onValueChange = { onAudioDelayChange((it.toLong() / 25L) * 25L) }, valueRange = -2500f..2500f, modifier = Modifier.weight(1f))
        IconButton(onClick = { onAudioDelayChange((audioDelayMs + 50L).coerceIn(-5000L, 5000L)) }) { Icon(Icons.Rounded.Add, "+50ms") }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { onAudioDelayChange(0L) }) { Text("Reset 0ms") }
        if (isBluetoothConnected) {
            OutlinedButton(onClick = { onSaveBtPreset(audioDelayMs) }, shape = RoundedCornerShape(10.dp)) {
                Icon(Icons.Rounded.BluetoothAudio, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save BT Preset (${savedBtDelayMs}ms)")
            }
        }
    }

    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Subtitle Delay", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text("%+d ms".format(subtitleDelayMs), style = TabularLabelSmall, fontWeight = FontWeight.Bold)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onSubtitleDelayChange(subtitleDelayMs - 50L) }) { Icon(Icons.Rounded.Remove, "-50ms") }
        Slider(value = subtitleDelayMs.toFloat().coerceIn(-5000f, 5000f), onValueChange = { onSubtitleDelayChange((it.toLong() / 50L) * 50L) }, valueRange = -5000f..5000f, modifier = Modifier.weight(1f))
        IconButton(onClick = { onSubtitleDelayChange(subtitleDelayMs + 50L) }) { Icon(Icons.Rounded.Add, "+50ms") }
    }

    Text("Rust Subtitle FPS Conversion", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = false, onClick = { onApplySubtitleFps(23.976, 25.0) }, label = { Text("23.976 → 25 fps") })
        FilterChip(selected = false, onClick = { onApplySubtitleFps(25.0, 23.976) }, label = { Text("25 → 23.976 fps") })
        FilterChip(selected = false, onClick = { onApplySubtitleFps(24.0, 23.976) }, label = { Text("24 → 23.976 fps") })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProToolsSheetContent(
    abLoopA: Long?,
    abLoopB: Long?,
    repeatMode: Int,
    ultraDimAlpha: Float,
    mirrorFlip: Boolean,
    videoRotationDeg: Int,
    statsVisible: Boolean,
    onSetLoopA: () -> Unit,
    onSetLoopB: () -> Unit,
    onClearAbLoop: () -> Unit,
    onCycleRepeat: () -> Unit,
    onFrameStep: () -> Unit,
    onScreenshot: () -> Unit,
    onSetFrameAsThumbnail: () -> Unit,
    onRotate90: () -> Unit,
    onToggleMirror: () -> Unit,
    onUltraDimChange: (Float) -> Unit,
    onToggleStats: () -> Unit,
    onOpenColorFilters: () -> Unit,
    onOpenChapters: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onPlayAsAudio: () -> Unit,
) {
    Text("A-B Loop", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onSetLoopA, modifier = Modifier.weight(1f)) { Text(abLoopA?.let { "A: ${FormatUtils.formatDuration(it)}" } ?: "Set A") }
        OutlinedButton(onClick = onSetLoopB, modifier = Modifier.weight(1f)) { Text(abLoopB?.let { "B: ${FormatUtils.formatDuration(it)}" } ?: "Set B") }
        if (abLoopA != null || abLoopB != null) TextButton(onClick = onClearAbLoop) { Text("Clear") }
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = false, onClick = onScreenshot, leadingIcon = { Icon(Icons.Rounded.CameraAlt, null, Modifier.size(16.dp)) }, label = { Text("Screenshot") })
        FilterChip(selected = false, onClick = onSetFrameAsThumbnail, leadingIcon = { Icon(Icons.Rounded.CameraAlt, null, Modifier.size(16.dp)) }, label = { Text("Set Frame as Thumbnail") })
        FilterChip(selected = false, onClick = onFrameStep, leadingIcon = { Icon(Icons.Rounded.SkipNext, null, Modifier.size(16.dp)) }, label = { Text("Frame Step") })
        FilterChip(selected = videoRotationDeg != 0, onClick = onRotate90, leadingIcon = { Icon(Icons.Rounded.ScreenRotation, null, Modifier.size(16.dp)) }, label = { Text("Rotate ${videoRotationDeg}°") })
        FilterChip(selected = mirrorFlip, onClick = onToggleMirror, leadingIcon = { Icon(Icons.Rounded.Flip, null, Modifier.size(16.dp)) }, label = { Text("Mirror Flip") })
        FilterChip(selected = repeatMode != 0, onClick = onCycleRepeat, leadingIcon = { Icon(Icons.Rounded.RepeatOne, null, Modifier.size(16.dp)) }, label = { Text(when (repeatMode) { 1 -> "Repeat One"; 2 -> "Repeat Folder"; else -> "Repeat Off" }) })
        FilterChip(selected = false, onClick = onOpenColorFilters, leadingIcon = { Icon(Icons.Rounded.ColorLens, null, Modifier.size(16.dp)) }, label = { Text("Color Filters") })
        FilterChip(selected = false, onClick = onOpenChapters, leadingIcon = { Icon(Icons.Rounded.List, null, Modifier.size(16.dp)) }, label = { Text("Chapters & Bookmarks") })
        FilterChip(selected = false, onClick = onOpenSleepTimer, leadingIcon = { Icon(Icons.Rounded.Timer, null, Modifier.size(16.dp)) }, label = { Text("Sleep Timer") })
        FilterChip(selected = false, onClick = onPlayAsAudio, leadingIcon = { Icon(Icons.Rounded.Headphones, null, Modifier.size(16.dp)) }, label = { Text("Play as Audio") })
        FilterChip(selected = statsVisible, onClick = onToggleStats, leadingIcon = { Icon(Icons.Rounded.Info, null, Modifier.size(16.dp)) }, label = { Text("Stats for Nerds") })
    }

    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
    Text("Ultra-Dim Dark Room Overlay: ${(ultraDimAlpha * 100).toInt()}%", style = TabularLabelSmall)
    Slider(value = ultraDimAlpha, onValueChange = onUltraDimChange, valueRange = 0f..0.75f)
}

@Composable
fun ColorFiltersSheetContent(
    state: ColorFilterState,
    onChange: (ColorFilterState) -> Unit,
) {
    Text("Real-Time GPU Video Filters (media3-effect)", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text("Brightness: %+.2f".format(state.brightness), style = TabularLabelSmall)
    Slider(value = state.brightness, onValueChange = { onChange(state.copy(brightness = it)) }, valueRange = -0.35f..0.35f)
    Text("Contrast: %+.2f".format(state.contrast), style = TabularLabelSmall)
    Slider(value = state.contrast, onValueChange = { onChange(state.copy(contrast = it)) }, valueRange = -0.35f..0.45f)
    Text("Saturation: %+.0f".format(state.saturation), style = TabularLabelSmall)
    Slider(value = state.saturation, onValueChange = { onChange(state.copy(saturation = it)) }, valueRange = -50f..50f)
    Text("Warm Eye-Comfort Tint: ${(state.warmTint * 100).toInt()}%", style = TabularLabelSmall)
    Slider(value = state.warmTint, onValueChange = { onChange(state.copy(warmTint = it)) }, valueRange = 0f..0.6f)
    TextButton(onClick = { onChange(ColorFilterState()) }) { Text("Reset Filters") }
}

@Composable
fun ChaptersAndBookmarksSheetContent(
    chapters: List<ChapterMarker>,
    bookmarks: List<BookmarkEntity>,
    currentPositionMs: Long,
    onSeekTo: (Long) -> Unit,
    onAddBookmark: (Long) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
) {
    Button(onClick = { onAddBookmark(currentPositionMs) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Icon(Icons.Rounded.Bookmark, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Add Bookmark at ${FormatUtils.formatDuration(currentPositionMs)}")
    }
    if (bookmarks.isNotEmpty()) {
        Text("Custom Bookmarks", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        bookmarks.forEach { bm ->
            Row(Modifier.fillMaxWidth().clickable { onSeekTo(bm.positionMs) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(FormatUtils.formatDuration(bm.positionMs), style = TabularLabelSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(bm.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { onDeleteBookmark(bm.id) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.DeleteOutline, "Delete", Modifier.size(16.dp)) }
            }
        }
    }
    if (chapters.isNotEmpty()) {
        HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
        Text("MKV Chapters (${chapters.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        chapters.forEach { ch ->
            Row(Modifier.fillMaxWidth().clickable { onSeekTo(ch.startMs) }.padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(ch.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(FormatUtils.formatDuration(ch.startMs), style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    } else if (bookmarks.isEmpty()) {
        Text("No embedded chapters detected. Tap above to save custom timestamp bookmarks.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
