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
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import com.pranavplayer.app.R
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pranavplayer.app.core.database.BookmarkEntity
import com.pranavplayer.app.core.datastore.SubtitleAppearance
import com.pranavplayer.app.core.media.ChapterMarker
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.ui.motion.PranavMotion
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.LocalPranavTokens
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import com.pranavplayer.core.nativebridge.DownmixMode
import com.pranavplayer.core.nativebridge.DspSettings
import com.pranavplayer.core.nativebridge.EqPreset
import com.pranavplayer.core.nativebridge.SubtitleCue
import com.pranavplayer.app.core.ui.shaders.liquidGlassSheen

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
        val tokens = LocalPranavTokens.current
        AnimatedVisibility(
            visible = entered,
            enter = fadeIn() + slideInHorizontally(PranavMotion.spatialDefault()) { it / 2 },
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
                shape = PranavShapes.SideSheet,
                color = Color(0xE00A0D14),
                border = BorderStroke(1.dp, LocalPranavColors.current.glassHighlightBorder),
                shadowElevation = 16.dp,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Close, stringResource(R.string.action_close)) }
                    }
                    content()
                }
            }
        }
    } else {
        ModalBottomSheet(onDismissRequest = onDismiss, shape = PranavShapes.Sheet, containerColor = LocalPranavColors.current.glassElevatedFill) {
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
    currentPositionMs: Long = 0L,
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
    grantedSubtitleFolderCount: Int = 0,
    allFilesAccessGranted: Boolean = false,
    onOpenAllFilesAccess: () -> Unit = {},
    onGrantSubtitleFolder: () -> Unit = {},
    onAutoMatchLocalSubs: () -> Unit,
    onPickPrimaryExternal: () -> Unit,
    onPickSecondaryExternal: () -> Unit,
    onClearExternal: (Boolean) -> Unit,
    onSubtitleDelayChange: (Long) -> Unit,
    onTapSyncCue: (SubtitleCue) -> Unit = {},
    onApplySubtitleFps: (Double, Double) -> Unit,
    onUpdateAppearance: (SubtitleAppearance) -> Unit,
    onOpenOnScreenSubAdjust: () -> Unit = {},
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
        if (AllFilesAccessHelper.isSupported() && !allFilesAccessGranted) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.all_files_access_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.all_files_access_subtitle), style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = onOpenAllFilesAccess, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
                        Text(stringResource(R.string.all_files_access_action))
                    }
                }
            }
        }
        OutlinedButton(onClick = onGrantSubtitleFolder, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Text(
                if (grantedSubtitleFolderCount == 0) stringResource(R.string.subtitles_grant_subfolder)
                else "Add Subtitles Subfolder ($grantedSubtitleFolderCount granted)",
                maxLines = 1,
            )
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
        InlineDelayStepper(subtitleDelayMs, { delta -> onSubtitleDelayChange((subtitleDelayMs + delta).coerceIn(SubtitleSyncMath.MIN_DELAY_MS, SubtitleSyncMath.MAX_DELAY_MS)) }, { onSubtitleDelayChange(0L) })
        primaryExternal?.cues?.takeIf { it.isNotEmpty() }?.let { allCues ->
            val nearby = remember(allCues, currentPositionMs) {
                val center = allCues.indexOfFirst { it.endMs >= currentPositionMs }.let { if (it < 0) allCues.lastIndex else it }
                val start = (center - 2).coerceAtLeast(0)
                val end = (center + 4).coerceAtMost(allCues.lastIndex)
                allCues.subList(start, end + 1)
            }
            Text(stringResource(R.string.subtitle_tap_sync), style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                nearby.forEach { cue ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().clip(PranavShapes.Thumbnail).clickable { onTapSyncCue(cue) },
                        shape = PranavShapes.Thumbnail,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(FormatUtils.formatDuration(cue.startMs), style = TabularLabelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(cue.text.replace('\n', ' '), style = MaterialTheme.typography.bodySmall, maxLines = 2, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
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
        OutlinedButton(onClick = onOpenOnScreenSubAdjust, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Icon(Icons.Rounded.Tune, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Drag to Move & Pinch to Resize on Screen")
        }
        Text("Font Size: ${appearance.fontSizeSp.toInt()} sp", style = TabularLabelSmall)
        Slider(value = appearance.fontSizeSp, onValueChange = { onUpdateAppearance(appearance.copy(fontSizeSp = it)) }, valueRange = SubtitleGestureMath.MIN_FONT_SP..SubtitleGestureMath.MAX_FONT_SP)
        Text("Pill Backing Opacity: ${(appearance.backgroundAlpha * 100).toInt()}%", style = TabularLabelSmall)
        Slider(value = appearance.backgroundAlpha, onValueChange = { onUpdateAppearance(appearance.copy(backgroundAlpha = it)) }, valueRange = 0f..0.95f)
        Text("Vertical Position: ${appearance.bottomMarginPercent.toInt()}%", style = TabularLabelSmall)
        Slider(value = appearance.bottomMarginPercent, onValueChange = { onUpdateAppearance(appearance.copy(bottomMarginPercent = it)) }, valueRange = SubtitleGestureMath.MIN_BOTTOM_MARGIN_PCT..SubtitleGestureMath.MAX_BOTTOM_MARGIN_PCT)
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
    val clearVoiceOn = dsp.isClearVoiceActive
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PranavShapes.Card,
        color = if (clearVoiceOn) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (clearVoiceOn) MaterialTheme.colorScheme.primary else LocalPranavColors.current.hairlineBorder),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.RecordVoiceOver, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f)) {
                Text("Clear Voice", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("Lifts dialogue and softens loud effects", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
                checked = clearVoiceOn,
                onCheckedChange = { enable ->
                    if (enable) {
                        onUpdateDsp(dsp.withPreset(EqPreset.CLEAR_VOICE), EqPreset.CLEAR_VOICE)
                    } else {
                        onUpdateDsp(dsp.copy(eqBandsDb = EqPreset.FLAT.bandsDb, nightMode = false), EqPreset.FLAT)
                    }
                },
            )
        }
    }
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
            FilterChip(
                selected = activePreset == preset,
                onClick = { onUpdateDsp(dsp.withPreset(preset), preset) },
                label = { Text(preset.label) },
            )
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

/** Canonical 4 groups for the Phase 4 Player More menu icon tiles. */
enum class PlayerMoreGroup(val title: String) {
    PICTURE("Picture"),
    SOUND("Sound"),
    PLAYBACK("Playback"),
    TOOLS("Tools"),
}

private data class MoreTileSpec(
    val icon: ImageVector,
    val label: String,
    val active: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
private fun MoreTileGroup(title: String, tiles: List<MoreTileSpec>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        tiles.chunked(3).forEach { rowTiles ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowTiles.forEach { tile ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 72.dp)
                            .clip(PranavShapes.Card)
                            .clickable(onClick = tile.onClick),
                        shape = PranavShapes.Card,
                        color = if (tile.active) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (tile.active) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else LocalPranavColors.current.hairlineBorder,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                        ) {
                            Icon(
                                imageVector = tile.icon,
                                contentDescription = tile.label,
                                tint = if (tile.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = tile.label,
                                style = TabularLabelSmall,
                                color = if (tile.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                repeat(3 - rowTiles.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * Phase 4 More Menu: Icon tiles cleanly grouped into Picture, Sound, Playback, and Tools.
 */
@Composable
fun ProToolsSheetContent(
    abLoopA: Long?, abLoopB: Long?, repeatMode: Int, ultraDimAlpha: Float, mirrorFlip: Boolean, videoRotationDeg: Int, statsVisible: Boolean,
    decoderBadge: String = "AUTO",
    canOpenPopup: Boolean = true,
    showExperimentalTools: Boolean = false,
    onOpenDecoder: () -> Unit = {},
    onLaunchPopup: () -> Unit = {},
    isClearVoiceActive: Boolean = false,
    canMarkIntroEnd: Boolean = false,
    hasRememberedIntroEnd: Boolean = false,
    onToggleClearVoice: () -> Unit = {},
    onMarkIntroEnd: () -> Unit = {},
    onClearIntroEnd: () -> Unit = {},
    onOpenAudioTracks: () -> Unit = {},
    onOpenDspEq: () -> Unit = {},
    onEnableKidsLock: () -> Unit = {},
    onSetLoopA: () -> Unit, onSetLoopB: () -> Unit, onClearAbLoop: () -> Unit, onCycleRepeat: () -> Unit,
    onFrameStep: () -> Unit, onScreenshot: () -> Unit, onSetFrameAsThumbnail: () -> Unit, onRotate90: () -> Unit,
    onToggleMirror: () -> Unit, onUltraDimChange: (Float) -> Unit, onToggleStats: () -> Unit,
    onOpenColorFilters: () -> Unit, onOpenChapters: () -> Unit, onOpenSleepTimer: () -> Unit, onPlayAsAudio: () -> Unit,
) {
    MoreTileGroup(
        title = PlayerMoreGroup.PICTURE.title,
        tiles = listOf(
            MoreTileSpec(Icons.Rounded.ColorLens, "Enhance", onClick = onOpenColorFilters),
            MoreTileSpec(Icons.Rounded.ScreenRotation, "Rotate ${videoRotationDeg}°", active = videoRotationDeg != 0, onClick = onRotate90),
            MoreTileSpec(Icons.Rounded.Flip, "Mirror", active = mirrorFlip, onClick = onToggleMirror),
            MoreTileSpec(Icons.Rounded.CameraAlt, "Screenshot", onClick = onScreenshot),
            MoreTileSpec(Icons.Rounded.CameraAlt, "Set Cover", onClick = onSetFrameAsThumbnail),
        ),
    )
    Text("Ultra-Dim: ${(ultraDimAlpha * 100).toInt()}%", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Slider(value = ultraDimAlpha, onValueChange = onUltraDimChange, valueRange = 0f..0.75f)

    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
    MoreTileGroup(
        title = PlayerMoreGroup.SOUND.title,
        tiles = listOf(
            MoreTileSpec(Icons.Rounded.RecordVoiceOver, "Clear Voice", active = isClearVoiceActive, onClick = onToggleClearVoice),
            MoreTileSpec(Icons.Rounded.GraphicEq, "Audio & Delay", onClick = onOpenAudioTracks),
            MoreTileSpec(Icons.Rounded.AutoAwesome, "EQ & Boost", onClick = onOpenDspEq),
            MoreTileSpec(Icons.Rounded.Headphones, "Play as Audio", onClick = onPlayAsAudio),
        ),
    )

    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
    MoreTileGroup(
        title = PlayerMoreGroup.PLAYBACK.title,
        tiles = listOf(
            MoreTileSpec(
                Icons.Rounded.RepeatOne,
                when (repeatMode) { 1 -> "Repeat One"; 2 -> "Repeat All"; else -> "Repeat Off" },
                active = repeatMode != 0,
                onClick = onCycleRepeat,
            ),
            MoreTileSpec(Icons.Rounded.Memory, "Decoder ($decoderBadge)", onClick = onOpenDecoder),
            MoreTileSpec(Icons.Rounded.List, "Chapters", onClick = onOpenChapters),
            MoreTileSpec(Icons.Rounded.SkipNext, "Frame Step", onClick = onFrameStep),
            MoreTileSpec(Icons.Rounded.Add, abLoopA?.let { "A: ${FormatUtils.formatDuration(it)}" } ?: "Loop A", active = abLoopA != null, onClick = onSetLoopA),
            MoreTileSpec(Icons.Rounded.Add, abLoopB?.let { "B: ${FormatUtils.formatDuration(it)}" } ?: "Loop B", active = abLoopB != null, onClick = onSetLoopB),
        ) + buildList {
            if (canMarkIntroEnd) {
                add(MoreTileSpec(Icons.Rounded.FastForward, if (hasRememberedIntroEnd) "Update Intro" else "Mark Intro End", active = hasRememberedIntroEnd, onClick = onMarkIntroEnd))
            }
            if (hasRememberedIntroEnd) {
                add(MoreTileSpec(Icons.Rounded.Close, "Reset Intro", onClick = onClearIntroEnd))
            }
        },
    )
    if (abLoopA != null || abLoopB != null) {
        TextButton(onClick = onClearAbLoop) { Text("Clear A-B Loop") }
    }

    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
    MoreTileGroup(
        title = PlayerMoreGroup.TOOLS.title,
        tiles = buildList {
            if (canOpenPopup) add(MoreTileSpec(Icons.Rounded.PictureInPictureAlt, "Pop-Up", onClick = onLaunchPopup))
            add(MoreTileSpec(Icons.Rounded.Timer, "Sleep Timer", onClick = onOpenSleepTimer))
            add(MoreTileSpec(Icons.Rounded.ChildCare, stringResource(R.string.feature_kids_lock), onClick = onEnableKidsLock))
            if (showExperimentalTools) {
                add(MoreTileSpec(Icons.Rounded.Info, "Stats", active = statsVisible, onClick = onToggleStats))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorFiltersSheetContent(
    state: ColorFilterState,
    isHdrVideo: Boolean = false,
    onChange: (ColorFilterState) -> Unit,
) {
    if (isHdrVideo) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
        ) {
            Text(
                text = stringResource(R.string.picture_enhance_hdr_disabled),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(14.dp),
            )
        }
        return
    }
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
