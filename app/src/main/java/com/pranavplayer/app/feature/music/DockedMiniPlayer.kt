package com.pranavplayer.app.feature.music

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.R
import com.pranavplayer.app.core.ui.components.AlbumArtwork
import com.pranavplayer.app.core.ui.components.MorphingPlayPauseButton
import com.pranavplayer.app.core.ui.components.PranavIconButton
import com.pranavplayer.app.core.ui.motion.LocalPranavMotionConfig
import com.pranavplayer.app.core.ui.motion.PranavMotion
import com.pranavplayer.app.core.ui.motion.pressCardScale
import com.pranavplayer.app.core.ui.theme.AnimatedEqualizerBars
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.PranavSpace
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import com.pranavplayer.app.core.ui.motion.pressTilt3D
import com.pranavplayer.app.core.ui.motion.rememberShaderTimeSeconds
import com.pranavplayer.app.core.ui.shaders.liquidGlassSheen
import com.pranavplayer.app.core.ui.shaders.prismaticBorderShader
import com.pranavplayer.app.core.ui.theme.LocalPranavTokens

/**
 * Docked Mini-Player staying above the bottom navigation across all main destinations.
 * Follows the finger on vertical drag-up to expand Now Playing; horizontal swipe skips track.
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
    val motion = LocalPranavMotionConfig.current
    var swipeAccum by remember { mutableFloatStateOf(0f) }
    var dragUpY by remember { mutableFloatStateOf(0f) }
    val animatedDragY by animateFloatAsState(
        targetValue = dragUpY,
        animationSpec = if (motion.isReduced) snap() else PranavMotion.spatialSnappy(),
        label = "miniDragY",
    )
    val expandFraction = (-animatedDragY / 140f).coerceIn(0f, 1f)
    val progress = if (state.durationMs > 0L) (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val colors = LocalPranavColors.current
    val tokens = LocalPranavTokens.current
    val borderTime by rememberShaderTimeSeconds(active = state.isPlaying, speed = 0.85f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .graphicsLayer {
                translationY = animatedDragY
                val liftScale = 1f + 0.025f * expandFraction
                scaleX = liftScale
                scaleY = liftScale
            }
            .pressTilt3D(maxTiltDeg = 4f, pressedScale = 0.98f)
            .clip(PranavShapes.Card)
            .prismaticBorderShader(
                cornerRadius = 18.dp,
                borderWidth = 1.3.dp,
                timeProvider = { borderTime },
                cyanColor = colors.accentCyan,
                violetColor = colors.accentViolet,
                enabled = state.isPlaying,
            )
            .liquidGlassSheen(cornerRadius = 18.dp, isLight = tokens.isLightTheme)
            .clickable(onClick = onExpand)
            .semantics { contentDescription = "Now playing ${track.title} by ${track.artist}. Tap or swipe up to expand." }
            .pointerInput(track.mediaKey) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (swipeAccum < -90f) onSkipNext()
                        else if (swipeAccum > 90f) onSkipPrev()
                        swipeAccum = 0f
                    },
                    onHorizontalDrag = { _, drag -> swipeAccum += drag },
                )
            }
            .pointerInput(track.mediaKey) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragUpY < -72f) onExpand()
                        dragUpY = 0f
                    },
                    onDragCancel = { dragUpY = 0f },
                    onVerticalDrag = { _, dy -> dragUpY = (dragUpY + dy).coerceIn(-160f, 0f) },
                )
            },
        shape = PranavShapes.Card,
        color = colors.glassElevatedFill,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, colors.glassHighlightBorder),
        shadowElevation = 10.dp,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(2.8.dp).background(colors.progressTrack)) {
                Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(colors.accentGradient))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AlbumArtwork(track.albumArtUri, track.title, Modifier.size(44.dp).clip(PranavShapes.Thumbnail), customImagePath = track.customThumbnailPath)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                AnimatedEqualizerBars(isPlaying = state.isPlaying, modifier = Modifier.padding(end = 6.dp))
                MorphingPlayPauseButton(
                    isPlaying = state.isPlaying,
                    onClick = onTogglePlayPause,
                    buttonSize = PranavSpace.MinTouchTarget,
                )
                PranavIconButton(onClick = onSkipNext, size = PranavSpace.MinTouchTarget) {
                    Icon(Icons.Rounded.SkipNext, stringResource(R.string.action_next))
                }
            }
        }
    }
}
