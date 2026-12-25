package com.pranavplayer.app.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.AutoAwesome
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
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pranavplayer.app.core.database.BookmarkEntity
import com.pranavplayer.app.core.datastore.SubtitleAppearance
import com.pranavplayer.app.core.media.ChapterMarker
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import com.pranavplayer.core.nativebridge.DownmixMode
import com.pranavplayer.core.nativebridge.DspSettings
import com.pranavplayer.core.nativebridge.EqPreset

enum class ActivePlayerSheet {
    NONE, DECODER, AUDIO_AND_SUBS, DSP_EQ, SPEED, TOOLS, CHAPTERS_BOOKMARKS, COLOR_FILTERS, SLEEP_TIMER,
}

data class EmbeddedTrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val selected: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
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
            enter = fadeIn() + slideInHorizontally(spring(dampingRatio = 0.88f, stiffness = 460f)) { it / 2 },
        ) {
            Surface(
                modifier = Modifier
                    .width(340.dp)
                    .padding(12.dp)
                    .graphicsLayer { translationX = dismissDragX.coerceAtLeast(0f) }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = { if (dismissDragX > 110f) onDismiss(); dismissDragX = 0f },
                            onDragCancel = { dismissDragX = 0f },
                            onHorizontalDrag = { _, dx -> dismissDragX = (dismissDragX + dx).coerceAtLeast(0f) },
                        )
                    },
                shape = RoundedCornerShape(18.dp),
                color = Color(0xE6111318),
                border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                shadowElevation = 10.dp,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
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
        ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                content()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AudioAndSubtitlesSheetContent(
    initialTab: Int = 0,
    audioTracks: List<EmbeddedTrackOption>,
    embeddedSubTracks: List<EmbeddedTrackOption>,
    primaryExternal: ExternalSubtitleTrack?,
    secondaryExternal: ExternalSubtitleTrack?,
    audioDelayMs: Long,
    subtitleDelayMs: Long,
    isBluetoothConnected: Boolean,
    autoBtDelayEnabled: Boolean,
    savedBtDelayMs: Long,
    appearance: SubtitleAppearance,
    onSelectAudioTrack: (EmbeddedTrackOption) -> Unit,
    onAudioDelayChange: (Long) -> Unit,
    onToggleAutoBtDelay: (Boolean) -> Unit,
    onSaveBtPreset: (Long) -> Unit,
    onOpenDspEq: () -> Unit,
    onSelectEmbeddedSub: (EmbeddedTrackOption?) -> Unit,
    onAutoMatchLocalSubs: () -> Unit,
    onPickPrimaryExternal: () -> Unit,
    onPickSecondaryExternal: () -> Unit,
    onClearExternal: (Boolean) -> Unit,
    onSubtitleDelayChange: (Long) -> Unit,
    onApplySubtitleFps: (Double, Double) -> Unit,
    onUpdateAppearance: (SubtitleAppearance) -> Unit,
) {
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var dualSubsEnabled by remember(secondaryExternal) { mutableStateOf(secondaryExternal != null) }

    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf("Audio", "Subtitles").forEachIndexed { idx, label ->
            SegmentedButton(
                selected = activeTab == idx,
                onClick = { activeTab = idx },
                shape = SegmentedButtonDefaults.itemShape(idx, 2),
            ) { Text(label, fontWeight = FontWeight.SemiBold) }
        }
    }

    if (activeTab == 0) {
        Text("Audio Tracks", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (audioTracks.isEmpty()) {
            Text("Default audio track active", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                audioTracks.forEach { t -> SelectableTrackRow(t.label, t.selected) { onSelectAudioTrack(t) } }
            }
        }
        HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
        Text("Audio Delay", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        InlineDelayStepper(audioDelayMs, { delta -> onAudioDelayChange((audioDelayMs + delta).coerceIn(-5_000L, 5_000L)) }, { onAudioDelayChange(0L) })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Bluetooth Preset (${savedBtDelayMs} ms)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(if (isBluetoothConnected) "Bluetooth connected · Auto-apply active" else "Auto-applies when Bluetooth connects", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = autoBtDelayEnabled, onCheckedChange = onToggleAutoBtDelay)
        }
        if (isBluetoothConnected && audioDelayMs != savedBtDelayMs) {
            OutlinedButton(onClick = { onSaveBtPreset(audioDelayMs) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Rounded.BluetoothAudio, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save ${audioDelayMs} ms as Bluetooth Preset")
            }
        }
        HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
        FilledTonalButton(onClick = onOpenDspEq, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Icon(Icons.Rounded.GraphicEq, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Equalizer, 200% Boost & Night Mode")
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onAutoMatchLocalSubs, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Auto-Match", maxLines = 1)
            }
            OutlinedButton(onClick = onPickPrimaryExternal, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Rounded.Subtitles, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pick File", maxLines = 1)
            }
        }
        primaryExternal?.let { ext ->
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${ext.name} (${ext.encoding})", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onClearExternal(false) }) { Text("Clear") }
                }
            }
        }
        Text("Subtitle Tracks", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SelectableTrackRow("Off", embeddedSubTracks.none { it.selected } && primaryExternal == null) { onSelectEmbeddedSub(null); onClearExternal(false) }
            embeddedSubTracks.forEach { t -> SelectableTrackRow(t.label, t.selected) { onSelectEmbeddedSub(t) } }
        }
        HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Dual Subtitles", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(secondaryExternal?.name ?: "Show second subtitle track at top", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = dualSubsEnabled, onCheckedChange = { enabled -> dualSubsEnabled = enabled; if (enabled) onPickSecondaryExternal() else onClearExternal(true) })
        }
        Text("Subtitle Sync", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        InlineDelayStepper(subtitleDelayMs, { delta -> onSubtitleDelayChange((subtitleDelayMs + delta).coerceIn(-10_000L, 10_000L)) }, { onSubtitleDelayChange(0L) })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = false, onClick = { onApplySubtitleFps(23.976, 25.0) }, label = { Text("23.976 → 25") })
            FilterChip(selected = false, onClick = { onApplySubtitleFps(25.0, 23.976) }, label = { Text("25 → 23.976") })
        }
        HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
        Text("Live Subtitle Preview", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Box(
            modifier = Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(12.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF334155), Color(0xFF64748B), Color(0xFF475569)))),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(modifier = Modifier.padding(bottom = (appearance.bottomMarginPercent * 0.45f).dp, start = 12.dp, end = 12.dp), shape = RoundedCornerShape(6.dp), color = Color.Black.copy(alpha = appearance.backgroundAlpha)) {
                Text(
                    text = "Do not go gentle into that good night.",
                    style = TextStyle(
                        color = Color(appearance.textColorArgb),
                        fontSize = (appearance.fontSizeSp * 0.78f).sp,
                        fontWeight = if (appearance.bold) FontWeight.Bold else FontWeight.Medium,
                        fontStyle = if (appearance.italic) FontStyle.Italic else FontStyle.Normal,
                        shadow = Shadow(color = Color.Black, offset = Offset(1.5f, 1.5f), blurRadius = 3f),
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Text("Font Size: ${appearance.fontSizeSp.toInt()} sp", style = TabularLabelSmall)
        Slider(value = appearance.fontSizeSp, onValueChange = { onUpdateAppearance(appearance.copy(fontSizeSp = it)) }, valueRange = 14f..32f)
        Text("Pill Backing Opacity: ${(appearance.backgroundAlpha * 100).toInt()}%", style = TabularLabelSmall)
        Slider(value = appearance.backgroundAlpha, onValueChange = { onUpdateAppearance(appearance.copy(backgroundAlpha = it)) }, valueRange = 0f..0.95f)
        Text("Vertical Position: ${appearance.bottomMarginPercent.toInt()}%", style = TabularLabelSmall)
        Slider(value = appearance.bottomMarginPercent, onValueChange = { onUpdateAppearance(appearance.copy(bottomMarginPercent = it)) }, valueRange = 2f..24f)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = appearance.textColorArgb == 0xFFFFFFFF, onClick = { onUpdateAppearance(appearance.copy(textColorArgb = 0xFFFFFFFF)) }, label = { Text("White") })
            FilterChip(selected = appearance.textColorArgb == 0xFFFDE047, onClick = { onUpdateAppearance(appearance.copy(textColorArgb = 0xFFFDE047)) }, label = { Text("Yellow") })
            FilterChip(selected = appearance.bold, onClick = { onUpdateAppearance(appearance.copy(bold = !appearance.bold)) }, label = { Text("Bold") })
            FilterChip(selected = appearance.overrideAssStyles, onClick = { onUpdateAppearance(appearance.copy(overrideAssStyles = !appearance.overrideAssStyles)) }, label = { Text("Override ASS") })
        }
    }
}

@Composable
private fun SelectableTrackRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else LocalPranavColors.current.hairlineBorder),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            if (selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun InlineDelayStepper(delayMs: Long, onStep: (Long) -> Unit, onReset: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { onStep(-50L) }, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Remove, "-50ms", Modifier.size(16.dp))
            Spacer(Modifier.width(2.dp))
            Text("50ms", style = TabularLabelSmall)
        }
        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text("%+d ms".format(delayMs), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
        }
        OutlinedButton(onClick = { onStep(50L) }, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Add, "+50ms", Modifier.size(16.dp))
            Spacer(Modifier.width(2.dp))
            Text("50ms", style = TabularLabelSmall)
        }
        TextButton(onClick = onReset) { Text("Reset") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DspEqSheetContent(dsp: DspSettings, activePreset: EqPreset, onUpdateDsp: (DspSettings, EqPreset) -> Unit) {
    val freqLabels = listOf("31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K")
    Text("Software Volume Boost: ${dsp.boostPercent}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    Slider(value = dsp.boostPercent.toFloat(), onValueChange = { onUpdateDsp(dsp.copy(boostPercent = it.toInt()), activePreset) }, valueRange = 100f..200f)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Night Mode (DRC)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text("Lifts quiet dialogue, tames explosions", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = dsp.nightMode, onCheckedChange = { onUpdateDsp(dsp.copy(nightMode = it), activePreset) })
    }
    Text("Bass Boost: +${dsp.bassBoostDb.toInt()} dB", style = TabularLabelSmall)
    Slider(value = dsp.bassBoostDb, onValueChange = { onUpdateDsp(dsp.copy(bassBoostDb = it), activePreset) }, valueRange = 0f..12f)
    Text("Channel Downmix", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DownmixMode.entries.forEach { dm -> FilterChip(selected = dsp.downmixMode == dm, onClick = { onUpdateDsp(dsp.copy(downmixMode = dm), activePreset) }, label = { Text(dm.label) }) }
    }
    Text("10-Band Parametric EQ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EqPreset.entries.forEach { preset ->
            FilterChip(selected = activePreset == preset, onClick = { onUpdateDsp(dsp.copy(eqBandsDb = if (preset == EqPreset.CUSTOM) dsp.eqBandsDb else preset.bandsDb), preset) }, label = { Text(preset.label) })
        }
    }
    dsp.eqBandsDb.forEachIndexed { idx, gain ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(freqLabels[idx], style = TabularLabelSmall, modifier = Modifier.width(34.dp))
            Slider(value = gain, onValueChange = { newVal -> onUpdateDsp(dsp.copy(eqBandsDb = dsp.eqBandsDb.toMutableList().apply { this[idx] = newVal }), EqPreset.CUSTOM) }, valueRange = -12f..12f, modifier = Modifier.weight(1f))
            Text("%+.0f".format(gain), style = TabularLabelSmall, modifier = Modifier.width(30.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProToolsSheetContent(
    abLoopA: Long?, abLoopB: Long?, repeatMode: Int, ultraDimAlpha: Float, mirrorFlip: Boolean, videoRotationDeg: Int, statsVisible: Boolean,
    onSetLoopA: () -> Unit, onSetLoopB: () -> Unit, onClearAbLoop: () -> Unit, onCycleRepeat: () -> Unit,
    onFrameStep: () -> Unit, onScreenshot: () -> Unit, onSetFrameAsThumbnail: () -> Unit, onRotate90: () -> Unit,
    onToggleMirror: () -> Unit, onUltraDimChange: (Float) -> Unit, onToggleStats: () -> Unit,
    onOpenColorFilters: () -> Unit, onOpenChapters: () -> Unit, onOpenSleepTimer: () -> Unit, onPlayAsAudio: () -> Unit,
) {
    Text("A-B Loop", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onSetLoopA, modifier = Modifier.weight(1f)) { Text(abLoopA?.let { "A: ${FormatUtils.formatDuration(it)}" } ?: "Set A") }
        OutlinedButton(onClick = onSetLoopB, modifier = Modifier.weight(1f)) { Text(abLoopB?.let { "B: ${FormatUtils.formatDuration(it)}" } ?: "Set B") }
        if (abLoopA != null || abLoopB != null) TextButton(onClick = onClearAbLoop) { Text("Clear") }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = false, onClick = onScreenshot, leadingIcon = { Icon(Icons.Rounded.CameraAlt, null, Modifier.size(16.dp)) }, label = { Text("Screenshot") })
        FilterChip(selected = false, onClick = onSetFrameAsThumbnail, leadingIcon = { Icon(Icons.Rounded.CameraAlt, null, Modifier.size(16.dp)) }, label = { Text("Set Cover Frame") })
        FilterChip(selected = false, onClick = onFrameStep, leadingIcon = { Icon(Icons.Rounded.SkipNext, null, Modifier.size(16.dp)) }, label = { Text("Frame Step") })
        FilterChip(selected = videoRotationDeg != 0, onClick = onRotate90, leadingIcon = { Icon(Icons.Rounded.ScreenRotation, null, Modifier.size(16.dp)) }, label = { Text("Rotate ${videoRotationDeg}°") })
        FilterChip(selected = mirrorFlip, onClick = onToggleMirror, leadingIcon = { Icon(Icons.Rounded.Flip, null, Modifier.size(16.dp)) }, label = { Text("Mirror") })
        FilterChip(selected = repeatMode != 0, onClick = onCycleRepeat, leadingIcon = { Icon(Icons.Rounded.RepeatOne, null, Modifier.size(16.dp)) }, label = { Text(when (repeatMode) { 1 -> "Repeat One"; 2 -> "Repeat Folder"; else -> "Repeat Off" }) })
        FilterChip(selected = false, onClick = onOpenColorFilters, leadingIcon = { Icon(Icons.Rounded.ColorLens, null, Modifier.size(16.dp)) }, label = { Text("Sharpness & Picture") })
        FilterChip(selected = false, onClick = onOpenChapters, leadingIcon = { Icon(Icons.Rounded.List, null, Modifier.size(16.dp)) }, label = { Text("Chapters & Bookmarks") })
        FilterChip(selected = false, onClick = onOpenSleepTimer, leadingIcon = { Icon(Icons.Rounded.Timer, null, Modifier.size(16.dp)) }, label = { Text("Sleep Timer") })
        FilterChip(selected = false, onClick = onPlayAsAudio, leadingIcon = { Icon(Icons.Rounded.Headphones, null, Modifier.size(16.dp)) }, label = { Text("Play as Audio") })
        FilterChip(selected = statsVisible, onClick = onToggleStats, leadingIcon = { Icon(Icons.Rounded.Info, null, Modifier.size(16.dp)) }, label = { Text("Stats for Nerds") })
    }
    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
    Text("Ultra-Dim Dark Room: ${(ultraDimAlpha * 100).toInt()}%", style = TabularLabelSmall)
    Slider(value = ultraDimAlpha, onValueChange = onUltraDimChange, valueRange = 0f..0.75f)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorFiltersSheetContent(state: ColorFilterState, onChange: (ColorFilterState) -> Unit) {
    Text("Real-Time GPU Cinema Enhancer (0% GPU when Original)", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text("Quick Cinema Presets", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CinemaPicturePreset.entries.forEach { preset ->
            val selected = state == preset.filter
            FilterChip(
                selected = selected,
                onClick = { onChange(preset.filter) },
                label = { Text(preset.label) },
            )
        }
    }
    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
    Text("Sharpness (Detail Unsharp Mask): ${(state.sharpness * 100).toInt()}%", style = TabularLabelSmall, color = MaterialTheme.colorScheme.primary)
    Slider(value = state.sharpness, onValueChange = { onChange(state.copy(sharpness = it)) }, valueRange = 0f..1.0f)
    Text("Clarity (Local Micro-Contrast): ${(state.clarity * 100).toInt()}%", style = TabularLabelSmall, color = MaterialTheme.colorScheme.primary)
    Slider(value = state.clarity, onValueChange = { onChange(state.copy(clarity = it)) }, valueRange = 0f..1.0f)
    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
    Text("Brightness: %+.2f".format(state.brightness), style = TabularLabelSmall)
    Slider(value = state.brightness, onValueChange = { onChange(state.copy(brightness = it)) }, valueRange = -0.35f..0.35f)
    Text("Contrast: %+.2f".format(state.contrast), style = TabularLabelSmall)
    Slider(value = state.contrast, onValueChange = { onChange(state.copy(contrast = it)) }, valueRange = -0.35f..0.45f)
    Text("Saturation: %+.0f".format(state.saturation), style = TabularLabelSmall)
    Slider(value = state.saturation, onValueChange = { onChange(state.copy(saturation = it)) }, valueRange = -50f..50f)
    Text("Warm Eye-Comfort Tint: ${(state.warmTint * 100).toInt()}%", style = TabularLabelSmall)
    Slider(value = state.warmTint, onValueChange = { onChange(state.copy(warmTint = it)) }, valueRange = 0f..0.6f)
    TextButton(onClick = { onChange(ColorFilterState()) }) { Text("Reset to Original") }
}

@Composable
fun ChaptersAndBookmarksSheetContent(
    chapters: List<ChapterMarker>, bookmarks: List<BookmarkEntity>, currentPositionMs: Long,
    onSeekTo: (Long) -> Unit, onAddBookmark: (Long) -> Unit, onDeleteBookmark: (Long) -> Unit,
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
        Text("Chapters (${chapters.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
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
