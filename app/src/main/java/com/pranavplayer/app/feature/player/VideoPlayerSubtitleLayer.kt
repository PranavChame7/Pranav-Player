package com.pranavplayer.app.feature.player

import androidx.annotation.OptIn
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.SubtitleView
import com.pranavplayer.app.core.datastore.SubtitleAppearance

/**
 * Combined Phase 2 (#2 & #8) + Phase 5 (#3) Subtitle Layer:
 * - Renders Media3 embedded subtitles lifted cleanly above controls.
 * - Updates external subtitles every display frame via [withFrameNanos] using binary search & overlapping cues.
 * - Supports direct drag-to-move and pinch-to-resize on external subtitles.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun VideoPlayerSubtitleLayer(
    player: ExoPlayer?,
    isPlaying: Boolean,
    isLocked: Boolean,
    viewHeightPx: Float,
    fallbackPositionMs: Long,
    primaryExternalSub: ExternalSubtitleTrack?,
    secondaryExternalSub: ExternalSubtitleTrack?,
    appearance: SubtitleAppearance,
    embeddedBottomFraction: Float,
    externalBottomDp: Dp,
    onSubtitleViewReady: (SubtitleView) -> Unit,
    onSubtitleDraggedOrPinched: (SubtitleAppearance) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestAppearance by rememberUpdatedState(appearance)
    val latestOnAdjust by rememberUpdatedState(onSubtitleDraggedOrPinched)

    val sortedPrimary = remember(primaryExternalSub?.cues) {
        SubtitleCueLookup.sortedForLookup(primaryExternalSub?.cues.orEmpty())
    }
    val sortedSecondary = remember(secondaryExternalSub?.cues) {
        SubtitleCueLookup.sortedForLookup(secondaryExternalSub?.cues.orEmpty())
    }

    var activePrimaryText by remember(sortedPrimary) {
        mutableStateOf(SubtitleCueLookup.activeCueText(sortedPrimary, fallbackPositionMs))
    }
    var activeSecondaryText by remember(sortedSecondary) {
        mutableStateOf(SubtitleCueLookup.activeCueText(sortedSecondary, fallbackPositionMs))
    }

    LaunchedEffect(sortedPrimary, sortedSecondary, fallbackPositionMs, isPlaying) {
        if (!isPlaying) {
            activePrimaryText = SubtitleCueLookup.activeCueText(sortedPrimary, fallbackPositionMs)
            activeSecondaryText = SubtitleCueLookup.activeCueText(sortedSecondary, fallbackPositionMs)
        }
    }

    LaunchedEffect(player, isPlaying, sortedPrimary, sortedSecondary) {
        if (!isPlaying || player == null || (sortedPrimary.isEmpty() && sortedSecondary.isEmpty())) {
            return@LaunchedEffect
        }
        while (true) {
            withFrameNanos {
                val pos = player.currentPosition.coerceAtLeast(0L)
                val nextPrimary = SubtitleCueLookup.activeCueText(sortedPrimary, pos)
                if (nextPrimary != activePrimaryText) activePrimaryText = nextPrimary
                val nextSecondary = SubtitleCueLookup.activeCueText(sortedSecondary, pos)
                if (nextSecondary != activeSecondaryText) activeSecondaryText = nextSecondary
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx -> SubtitleView(ctx).also(onSubtitleViewReady) },
            update = { sv ->
                sv.setFractionalTextSize(appearance.fontSizeSp / 320f)
                sv.setBottomPaddingFraction(embeddedBottomFraction)
                sv.setApplyEmbeddedStyles(!appearance.overrideAssStyles)
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (!activeSecondaryText.isNullOrBlank() || !activePrimaryText.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = externalBottomDp, start = 24.dp, end = 24.dp)
                    .pointerInput(isLocked, viewHeightPx) {
                        if (isLocked) return@pointerInput
                        detectTransformGestures { _, pan, zoom, _ ->
                            val cur = latestAppearance
                            val nextFont = SubtitleGestureMath.applyPinchResize(cur.fontSizeSp, zoom)
                            val nextMargin = SubtitleGestureMath.applyVerticalDrag(cur.bottomMarginPercent, pan.y, viewHeightPx)
                            latestOnAdjust(cur.copy(fontSizeSp = nextFont, bottomMarginPercent = nextMargin))
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!activeSecondaryText.isNullOrBlank()) {
                    SubtitleTextPill(
                        text = activeSecondaryText!!,
                        appearance = appearance.copy(fontSizeSp = (appearance.fontSizeSp * 0.90f).coerceAtLeast(12f)),
                    )
                }
                if (!activePrimaryText.isNullOrBlank()) {
                    SubtitleTextPill(
                        text = activePrimaryText!!,
                        appearance = appearance,
                    )
                }
            }
        }
    }
}
