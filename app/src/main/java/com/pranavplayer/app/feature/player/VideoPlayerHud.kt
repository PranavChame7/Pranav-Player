package com.pranavplayer.app.feature.player

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Pinch
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwipeDown
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import com.pranavplayer.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.core.datastore.AspectRatioMode
import com.pranavplayer.app.core.media.ChapterMarker
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.ui.components.GlowingVideoSeekbar
import com.pranavplayer.app.core.ui.components.ModernGlassIconButton
import com.pranavplayer.app.core.ui.components.ModernGlassPillButton
import com.pranavplayer.app.core.ui.components.MorphingPlayPauseButton
import com.pranavplayer.app.core.ui.theme.LocalPranavTokens
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.PranavSpace
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import kotlin.math.abs

/**
 * Clean Phase 4 Video Player Controls Overlay:
 * - Center: Play/Pause and ±10s skips.
 * - Bottom: Seekbar with preview frame + ONLY Lock, Subtitles, Speed, Aspect, and More visible.
 * - Engine choice, Pop-Up, Enhance, Chapters, Sleep Timer, and Rotate live inside More.
 */
@Composable
internal fun VideoPlayerControlsHud(
    visible: Boolean,
    isLocked: Boolean,
    isLandscape: Boolean,
    mediaTitle: String,
    isPlaying: Boolean,
    currentPosMs: Long,
    safeDurationMs: Long,
    showRemainingTime: Boolean,
    chapters: List<ChapterMarker>,
    playbackSpeed: Float,
    aspectRatioMode: AspectRatioMode,
    isZoomedOrPanned: Boolean,
    zoomScale: Float,
    doubleTapSeekSeconds: Int,
    onBack: () -> Unit,
    onUnlock: () -> Unit,
    onLock: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStepSeek: (Long) -> Unit,
    onToggleRemainingTime: () -> Unit,
    onScrubStart: (Long) -> Unit,
    onScrubMove: (Long) -> Unit,
    onScrubEnd: (Long) -> Unit,
    onResetZoom: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSpeed: () -> Unit,
    onCycleAspect: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenMore: () -> Unit,
    onRotate: () -> Unit,
) {
    val tokens = LocalPranavTokens.current

    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
        if (isLocked) {
            Box(Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .displayCutoutPadding()
                        .padding(20.dp)
                        .heightIn(min = PranavSpace.MinTouchTarget)
                        .clickable(onClick = onUnlock),
                    shape = CircleShape,
                    color = tokens.overlayGlassFill,
                    border = BorderStroke(1.dp, tokens.overlayGlassBorder),
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LockOpen, "Unlock screen", tint = tokens.overlayText, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unlock", style = MaterialTheme.typography.labelLarge, color = tokens.overlayText)
                    }
                }
            }
        } else {
            val hSafePad = if (isLandscape) 20.dp else 12.dp
            Box(Modifier.fillMaxSize()) {
                // Top bar: Back + Clean Title + Rotate (quiet chrome)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(tokens.overlayScrimTop, Color.Transparent)))
                        .statusBarsPadding()
                        .displayCutoutPadding()
                        .padding(horizontal = hSafePad, vertical = 8.dp)
                        .heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(PranavSpace.MinTouchTarget)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = tokens.overlayText)
                    }
                    Text(
                        text = mediaTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.overlayText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    ModernGlassIconButton(
                        icon = Icons.Rounded.ScreenRotation,
                        contentDescription = "Rotate orientation",
                        onClick = onRotate,
                        size = PranavSpace.MinTouchTarget,
                        iconSize = 20.dp,
                    )
                }

                // Center: -10s | Play/Pause | +10s
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 44.dp else 28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkipStepGlassButton(
                        seconds = doubleTapSeekSeconds,
                        isForward = false,
                        onClick = { onStepSeek(-doubleTapSeekSeconds * 1000L) },
                    )
                    MorphingPlayPauseButton(
                        isPlaying = isPlaying,
                        onClick = onTogglePlayPause,
                        buttonSize = 68.dp,
                        containerColor = tokens.overlayGlassFill,
                        iconColor = tokens.overlayText,
                    )
                    SkipStepGlassButton(
                        seconds = doubleTapSeekSeconds,
                        isForward = true,
                        onClick = { onStepSeek(doubleTapSeekSeconds * 1000L) },
                    )
                }

                // Bottom bar: Seekbar + ONLY Lock, Subtitles, Speed, Aspect, More
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, tokens.overlayScrimBottom)))
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(horizontal = hSafePad, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (isZoomedOrPanned) {
                        Surface(
                            onClick = onResetZoom,
                            shape = PranavShapes.Pill,
                            color = tokens.overlayGlassFill,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                            modifier = Modifier.padding(bottom = 6.dp),
                        ) {
                            Text(
                                "Reset 100% (${(zoomScale * 100).toInt()}%)",
                                style = TabularLabelSmall,
                                color = tokens.overlayText,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }

                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(FormatUtils.formatDuration(currentPosMs), style = TabularLabelSmall, color = tokens.overlayText)
                        GlowingVideoSeekbar(
                            positionMs = currentPosMs,
                            durationMs = safeDurationMs,
                            chapters = chapters,
                            onScrubStart = onScrubStart,
                            onScrubMove = onScrubMove,
                            onScrubEnd = onScrubEnd,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { contentDescription = "Video playback timeline" },
                        )
                        Text(
                            text = if (showRemainingTime) {
                                "-${FormatUtils.formatDuration((safeDurationMs - currentPosMs).coerceAtLeast(0L))}"
                            } else {
                                FormatUtils.formatDuration(safeDurationMs)
                            },
                            style = TabularLabelSmall,
                            color = tokens.overlayMutedText,
                            modifier = Modifier
                                .clickable(onClick = onToggleRemainingTime)
                                .padding(vertical = 8.dp),
                        )
                    }

                    // Phase 4 Bottom Bar: Lock, Subtitles, Audio, Speed, Aspect, PiP, More
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ModernGlassIconButton(
                            icon = Icons.Rounded.Lock,
                            contentDescription = "Lock controls",
                            onClick = onLock,
                            size = PranavSpace.MinTouchTarget,
                            iconSize = 20.dp,
                        )
                        if (isLandscape) {
                            ModernGlassPillButton(
                                label = "Subtitles",
                                icon = Icons.Rounded.Subtitles,
                                onClick = onOpenSubtitles,
                            )
                            ModernGlassPillButton(
                                label = "Audio",
                                icon = Icons.Rounded.Audiotrack,
                                onClick = onOpenAudio,
                            )
                        } else {
                            ModernGlassIconButton(
                                icon = Icons.Rounded.Subtitles,
                                contentDescription = "Subtitles",
                                onClick = onOpenSubtitles,
                                size = PranavSpace.MinTouchTarget,
                                iconSize = 20.dp,
                            )
                            ModernGlassIconButton(
                                icon = Icons.Rounded.Audiotrack,
                                contentDescription = "Audio tracks",
                                onClick = onOpenAudio,
                                size = PranavSpace.MinTouchTarget,
                                iconSize = 20.dp,
                            )
                        }
                        ModernGlassPillButton(
                            label = "${formatPlaybackSpeed(playbackSpeed)}×",
                            active = abs(playbackSpeed - 1f) > 0.02f,
                            onClick = onOpenSpeed,
                        )
                        if (isLandscape) {
                            ModernGlassPillButton(
                                label = aspectRatioMode.label,
                                icon = Icons.Rounded.AspectRatio,
                                onClick = onCycleAspect,
                            )
                            ModernGlassPillButton(
                                label = "PiP",
                                icon = Icons.Rounded.PictureInPictureAlt,
                                onClick = onEnterPip,
                            )
                        } else {
                            ModernGlassIconButton(
                                icon = Icons.Rounded.AspectRatio,
                                contentDescription = "Aspect ratio: ${aspectRatioMode.label}",
                                onClick = onCycleAspect,
                                size = PranavSpace.MinTouchTarget,
                                iconSize = 20.dp,
                            )
                            ModernGlassIconButton(
                                icon = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = "Picture-in-Picture",
                                onClick = onEnterPip,
                                size = PranavSpace.MinTouchTarget,
                                iconSize = 20.dp,
                            )
                        }
                        ModernGlassIconButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = "More tools",
                            onClick = onOpenMore,
                            size = PranavSpace.MinTouchTarget,
                            iconSize = 20.dp,
                        )
                    }
                }
            }
        }
    }
}

/** One-time interactive Gesture Guide shown on first video playback (Phase 4 / Section 6). */
@Composable
internal fun PlayerGestureGuideOverlay(
    doubleTapSec: Int,
    holdSpeed: Float,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            shape = PranavShapes.SideSheet,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Player Gestures", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Each gesture can be turned on or off anytime in Settings → Playback.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                GestureGuideRow(Icons.Rounded.Brightness6, "Swipe Left Edge", "Adjust screen brightness")
                GestureGuideRow(Icons.Rounded.VolumeUp, "Swipe Right Edge", "Adjust volume (up to 200% boost)")
                GestureGuideRow(Icons.Rounded.SwapHoriz, "Swipe Horizontally", "Scrub with frame preview")
                GestureGuideRow(Icons.Rounded.TouchApp, "Double-Tap Sides", "Skip ±${doubleTapSec}s")
                GestureGuideRow(Icons.Rounded.FastForward, "Press & Hold", "${formatPlaybackSpeed(holdSpeed)}× fast-forward while held")
                GestureGuideRow(Icons.Rounded.Pinch, "Pinch & Drag", "Zoom video 25%–400%")
                GestureGuideRow(Icons.Rounded.SwipeDown, "Swipe Down Center", "Enter Picture-in-Picture")
                GestureGuideRow(Icons.Rounded.TouchApp, "Two-Finger Tap", "Instant Play / Pause")
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().heightIn(min = PranavSpace.MinTouchTarget),
                    shape = PranavShapes.Card,
                ) {
                    Text("Got it")
                }
            }
        }
    }
}

/**
 * Phase 5 (Item 9) Kids Lock Overlay:
 * Blocks all gestures, controls, and Back navigation.
 * Unlock via clockwise 4-corner tap sequence (TL -> TR -> BR -> BL) OR holding the Kids Lock badge for 3 seconds.
 */
@Composable
internal fun KidsLockOverlay(
    onUnlocked: () -> Unit,
) {
    var progress by remember { mutableStateOf(KidsLockProgress()) }
    var showHint by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun handleCorner(corner: KidsLockCorner) {
        val next = progress.onCornerTap(corner, System.currentTimeMillis())
        progress = next
        showHint = true
        if (next.unlocked) onUnlocked()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { showHint = !showHint })
            },
    ) {
        val cornerSize = 72.dp
        // 4 invisible corner tap targets for parent clockwise unlock
        Box(Modifier.align(Alignment.TopStart).statusBarsPadding().size(cornerSize).clickable { handleCorner(KidsLockCorner.TOP_LEFT) })
        Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().size(cornerSize).clickable { handleCorner(KidsLockCorner.TOP_RIGHT) })
        Box(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().size(cornerSize).clickable { handleCorner(KidsLockCorner.BOTTOM_RIGHT) })
        Box(Modifier.align(Alignment.BottomStart).navigationBarsPadding().size(cornerSize).clickable { handleCorner(KidsLockCorner.BOTTOM_LEFT) })

        if (showHint) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 16.dp)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                val holdJob = scope.launch {
                                    delay(3_000L)
                                    onUnlocked()
                                }
                                tryAwaitRelease()
                                holdJob.cancel()
                            },
                        )
                    },
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.ChildCare, contentDescription = "Kids Lock active", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text(
                        text = if (progress.nextExpectedIndex > 0) "${stringResource(R.string.feature_kids_lock)} (${progress.nextExpectedIndex}/4)" else "${stringResource(R.string.feature_kids_lock)} · ${stringResource(R.string.kids_lock_hint)}",
                        style = TabularLabelSmall,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
internal fun VideoPlaybackErrorOverlay(
    mediaTitle: String,
    failure: PlaybackFailureInfo,
    canOpenInAnotherApp: Boolean,
    onTrySwDecoder: () -> Unit,
    onOpenInAnotherApp: () -> Unit,
    onShowFileInfo: () -> Unit,
    onBack: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.92f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = PranavShapes.Card,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(failure.title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = mediaTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Text(
                    text = failure.reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = PranavShapes.Thumbnail,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = failure.codecSummary,
                            style = TabularLabelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        failure.errorCodeName?.let { code ->
                            Text(
                                text = "Code: $code",
                                style = TabularLabelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (failure.canTrySwDecoder) {
                    Button(
                        onClick = onTrySwDecoder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = PranavSpace.MinTouchTarget),
                        shape = PranavShapes.Card,
                    ) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Try SW decoder")
                    }
                }

                if (canOpenInAnotherApp) {
                    OutlinedButton(
                        onClick = onOpenInAnotherApp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = PranavSpace.MinTouchTarget),
                        shape = PranavShapes.Card,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open in another app")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onShowFileInfo,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = PranavSpace.MinTouchTarget),
                        shape = PranavShapes.Card,
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("File info")
                    }
                    TextButton(
                        onClick = onBack,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = PranavSpace.MinTouchTarget),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Back")
                    }
                }
            }
        }
    }
}

/**
 * Phase 3: After a standalone movie ends — Keep / Move to Movies / Delete (always confirms) + Replay.
 */
@Composable
internal fun MovieFinishedActionOverlay(
    mediaTitle: String,
    fileSizeBytes: Long,
    canMoveToMovies: Boolean,
    canDelete: Boolean,
    onKeep: () -> Unit,
    onMoveToMovies: () -> Unit,
    onDeleteConfirmed: () -> Unit,
    onReplay: () -> Unit,
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.86f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = PranavShapes.Card,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Movie Finished", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = if (fileSizeBytes > 0L) "$mediaTitle · ${FormatUtils.formatFileSize(fileSizeBytes)}" else mediaTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Button(
                    onClick = onKeep,
                    modifier = Modifier.fillMaxWidth().heightIn(min = PranavSpace.MinTouchTarget),
                    shape = PranavShapes.Card,
                ) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Keep")
                }

                if (canMoveToMovies) {
                    OutlinedButton(
                        onClick = onMoveToMovies,
                        modifier = Modifier.fillMaxWidth().heightIn(min = PranavSpace.MinTouchTarget),
                        shape = PranavShapes.Card,
                    ) {
                        Icon(Icons.Rounded.DriveFileMove, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Move to Movies")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onReplay,
                        modifier = Modifier.weight(1f).heightIn(min = PranavSpace.MinTouchTarget),
                        shape = PranavShapes.Card,
                    ) {
                        Icon(Icons.Rounded.Replay, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Replay")
                    }
                    if (canDelete) {
                        OutlinedButton(
                            onClick = { showDeleteConfirm = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
                            modifier = Modifier.weight(1f).heightIn(min = PranavSpace.MinTouchTarget),
                            shape = PranavShapes.Card,
                        ) {
                            Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete")
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete movie?") },
            text = {
                Text(
                    if (fileSizeBytes > 0L) {
                        "\"$mediaTitle\" will be permanently removed and you will free ${FormatUtils.formatFileSize(fileSizeBytes)}."
                    } else {
                        "\"$mediaTitle\" will be permanently removed from storage."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteConfirmed()
                }) { Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

/**
 * Phase 5 (#3): On-screen quick subtitle delay (−50 ms / Reset / +50 ms) and drag-move / pinch-resize toggle bar.
 */
@Composable
internal fun QuickSubtitleControlBar(
    subtitleDelayMs: Long,
    isAdjustMode: Boolean,
    fontSizeSp: Float,
    bottomMarginPercent: Float,
    onStepDelay: (Long) -> Unit,
    onResetDelay: () -> Unit,
    onToggleAdjustMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalPranavTokens.current
    Surface(
        modifier = modifier,
        shape = PranavShapes.Pill,
        color = tokens.overlayGlassFill.copy(alpha = 0.88f),
        border = BorderStroke(
            1.dp,
            if (isAdjustMode) MaterialTheme.colorScheme.primary else tokens.overlayGlassBorder,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = { onStepDelay(-50L) },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(Icons.Rounded.Remove, "Subtitle delay -50ms", tint = tokens.overlayText, modifier = Modifier.size(18.dp))
            }
            Text(
                text = "Sub %+dms".format(subtitleDelayMs),
                style = TabularLabelSmall,
                color = if (subtitleDelayMs != 0L) MaterialTheme.colorScheme.primary else tokens.overlayText,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clickable(onClick = onResetDelay)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            )
            IconButton(
                onClick = { onStepDelay(50L) },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(Icons.Rounded.Add, "Subtitle delay +50ms", tint = tokens.overlayText, modifier = Modifier.size(18.dp))
            }
            Surface(
                onClick = onToggleAdjustMode,
                shape = PranavShapes.Pill,
                color = if (isAdjustMode) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.12f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (isAdjustMode) Icons.Rounded.Close else Icons.Rounded.OpenWith,
                        contentDescription = if (isAdjustMode) "Done moving subtitles" else "Move or resize subtitles",
                        tint = if (isAdjustMode) MaterialTheme.colorScheme.onPrimary else tokens.overlayText,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (isAdjustMode) "Done (${fontSizeSp.toInt()}sp · ${bottomMarginPercent.toInt()}%)" else "Move / Size",
                        style = TabularLabelSmall,
                        color = if (isAdjustMode) MaterialTheme.colorScheme.onPrimary else tokens.overlayText,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/** Phase 2 (#21): Matches the skip button icon/badge to the configured step (5, 10, 15, 30, etc.). */
@Composable
private fun SkipStepGlassButton(
    seconds: Int,
    isForward: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalPranavTokens.current
    val exactIcon = when (seconds) {
        5 -> if (isForward) Icons.Rounded.Forward5 else Icons.Rounded.Replay5
        10 -> if (isForward) Icons.Rounded.Forward10 else Icons.Rounded.Replay10
        30 -> if (isForward) Icons.Rounded.Forward30 else Icons.Rounded.Replay30
        else -> null
    }
    val desc = if (isForward) "Forward $seconds seconds" else "Rewind $seconds seconds"
    if (exactIcon != null) {
        ModernGlassIconButton(
            icon = exactIcon,
            contentDescription = desc,
            onClick = onClick,
            size = 56.dp,
            iconSize = 28.dp,
        )
    } else {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = tokens.overlayGlassFill,
            border = BorderStroke(1.dp, tokens.overlayGlassBorder),
            modifier = Modifier
                .size(56.dp)
                .semantics { contentDescription = desc },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isForward) Icons.Rounded.Refresh else Icons.Rounded.Replay,
                    contentDescription = null,
                    tint = tokens.overlayText.copy(alpha = 0.85f),
                    modifier = Modifier.size(30.dp),
                )
                Text(
                    text = seconds.toString(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.overlayText,
                )
            }
        }
    }
}

@Composable
private fun GestureGuideRow(icon: ImageVector, title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
