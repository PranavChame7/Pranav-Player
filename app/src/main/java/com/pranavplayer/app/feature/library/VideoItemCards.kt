package com.pranavplayer.app.feature.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.R
import com.pranavplayer.app.core.media.DirectoryTreeNode
import com.pranavplayer.app.core.media.FolderItem
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.SeriesGroup
import com.pranavplayer.app.core.media.VideoItem
import com.pranavplayer.app.core.ui.components.FolderCollageThumbnail
import com.pranavplayer.app.core.ui.components.MediaThumbnail
import com.pranavplayer.app.core.ui.components.MetadataPill
import com.pranavplayer.app.core.ui.components.VideoThumbnailBox
import com.pranavplayer.app.core.ui.motion.pressCardScale
import com.pranavplayer.app.core.ui.motion.pressTilt3D
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.PranavSpace
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import androidx.compose.ui.graphics.Brush
import com.pranavplayer.app.core.ui.motion.coverflow3D
import com.pranavplayer.app.core.ui.motion.rememberShaderTimeSeconds
import com.pranavplayer.app.core.ui.shaders.liquidGlassSheen
import com.pranavplayer.app.core.ui.shaders.prismaticBorderShader
import com.pranavplayer.app.core.ui.theme.LocalPranavTokens

/**
 * Phase 4 Home Hero: Large Continue Watching 16:9 card (title, time left, prominent Resume button)
 * followed by a compact horizontal strip for any additional in-progress videos.
 */
@Composable
fun ContinueWatchingCarousel(
    items: List<VideoItem>,
    cleanTitleMode: Boolean,
    onResume: (VideoItem) -> Unit,
    onDismiss: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val hero = items.first()
    val others = items.drop(1)
    val heroTitle = hero.effectiveTitle(cleanTitleMode)
    val heroRemaining = FormatUtils.formatRemaining(hero.durationMs, hero.positionMs)
    val colors = LocalPranavColors.current
    val tokens = LocalPranavTokens.current
    val heroShaderTime by rememberShaderTimeSeconds(active = true, speed = 0.75f)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.continue_watching_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.in_progress_count, items.size), style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // V10 Full-Bleed Cinematic Liquid Glass Continue Watching Hero Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .pressTilt3D(maxTiltDeg = 6f)
                .clip(PranavShapes.Card)
                .prismaticBorderShader(
                    cornerRadius = 18.dp,
                    borderWidth = 1.4.dp,
                    timeProvider = { heroShaderTime },
                    cyanColor = colors.accentCyan,
                    violetColor = colors.accentViolet,
                    enabled = true,
                )
                .clickable { onResume(hero) }
                .semantics { contentDescription = "Resume $heroTitle, $heroRemaining" },
            shape = PranavShapes.Card,
            color = colors.glassCardFill,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, colors.glassHighlightBorder),
            shadowElevation = 12.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9.5f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                MediaThumbnail(hero.uri, heroTitle, Modifier.fillMaxSize(), customImagePath = hero.customThumbnailPath, videoDurationMs = hero.durationMs)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.34f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.88f),
                                )
                            )
                        )
                )

                // Top-left frosted glass quality + remaining badges
                Row(
                    modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    hero.resolutionBadge?.let { qual ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.56f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                        ) {
                            Text(
                                text = if (!hero.hdrBadge.isNullOrBlank()) "$qual ${hero.hdrBadge}" else qual,
                                style = TabularLabelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.56f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                    ) {
                        Text(
                            text = heroRemaining,
                            style = TabularLabelSmall,
                            color = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                // Top-right dismiss button
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f))
                        .clickable { onDismiss(hero) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, "Dismiss $heroTitle from Continue Watching", tint = Color.White, modifier = Modifier.size(16.dp))
                }

                // Center frosted glass Play circle
                Surface(
                    modifier = Modifier.align(Alignment.Center).size(54.dp),
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.42f),
                    border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.48f)),
                    shadowElevation = 6.dp,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }

                // Bottom title, tabular timestamp, and glowing Aurora progress track
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = heroTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${FormatUtils.formatDuration(hero.positionMs)} / ${FormatUtils.formatDuration(hero.durationMs)} · ${hero.folderName}",
                        style = TabularLabelSmall,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.24f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(hero.progressFraction.coerceIn(0.03f, 1f))
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(colors.accentGradient),
                        )
                    }
                }
            }
        }

        if (others.isNotEmpty()) {
            val rowState = rememberLazyListState()
            val snapFling = rememberSnapFlingBehavior(lazyListState = rowState)
            LazyRow(
                state = rowState,
                flingBehavior = snapFling,
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(others, key = { it.mediaKey }) { video ->
                    val title = video.effectiveTitle(cleanTitleMode)
                    Column(
                        modifier = Modifier
                            .width(232.dp)
                            .coverflow3D(rowState, video.mediaKey, maxRotationY = 10f)
                            .pressTilt3D(maxTiltDeg = 6f)
                            .clip(PranavShapes.Card)
                            .clickable { onResume(video) }
                            .semantics { contentDescription = "Resume $title, ${FormatUtils.formatRemaining(video.durationMs, video.positionMs)}" },
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(PranavShapes.Card)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            MediaThumbnail(video.uri, title, Modifier.fillMaxSize(), customImagePath = video.customThumbnailPath, videoDurationMs = video.durationMs)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .clickable { onDismiss(video) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Close, "Dismiss $title", tint = Color.White, modifier = Modifier.size(15.dp))
                            }
                            MetadataPill(
                                text = FormatUtils.formatRemaining(video.durationMs, video.positionMs),
                                containerColor = Color.Black.copy(alpha = 0.74f),
                                contentColor = Color.White,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(horizontal = 6.dp, vertical = 7.dp),
                            )
                            Box(Modifier.fillMaxWidth().height(3.dp).align(Alignment.BottomCenter).background(colors.progressTrack)) {
                                Box(Modifier.fillMaxWidth(video.progressFraction.coerceIn(0.02f, 1f)).fillMaxHeight().background(colors.accentGradient))
                            }
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Phase 3: New Downloads row on Home — newest first, "NEW" badge, file size, quality badge, one tap to play.
 */
@Composable
fun NewDownloadsCarousel(
    items: List<VideoItem>,
    cleanTitleMode: Boolean,
    onPlay: (VideoItem) -> Unit,
    onOpenCleaner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val rowState = rememberLazyListState()
    val snapFling = rememberSnapFlingBehavior(lazyListState = rowState)
    val colors = LocalPranavColors.current

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("New Downloads", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Clean Storage",
                style = TabularLabelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(PranavShapes.Pill).clickable(onClick = onOpenCleaner).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        LazyRow(
            state = rowState,
            flingBehavior = snapFling,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { "dl_${it.mediaKey}" }) { video ->
                val title = video.effectiveTitle(cleanTitleMode)
                Surface(
                    modifier = Modifier
                        .width(226.dp)
                        .coverflow3D(rowState, "dl_${video.mediaKey}", maxRotationY = 9f)
                        .pressTilt3D(maxTiltDeg = 6f)
                        .clip(PranavShapes.Card)
                        .liquidGlassSheen(cornerRadius = 18.dp, isLight = LocalPranavTokens.current.isLightTheme)
                        .clickable { onPlay(video) }
                        .semantics { contentDescription = "Play $title, ${FormatUtils.formatFileSize(video.sizeBytes)}" },
                    shape = PranavShapes.Card,
                    color = colors.glassCardFill,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, colors.glassHighlightBorder),
                    shadowElevation = 6.dp,
                ) {
                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(PranavShapes.Thumbnail)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            MediaThumbnail(video.uri, title, Modifier.fillMaxSize(), customImagePath = video.customThumbnailPath, videoDurationMs = video.durationMs)
                            if (video.isNew) {
                                MetadataPill(
                                    text = "NEW",
                                    containerColor = colors.badgeNew,
                                    contentColor = Color(0xFF022C22),
                                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                                )
                            }
                            video.resolutionBadge?.let { qual ->
                                MetadataPill(
                                    text = qual,
                                    containerColor = Color.Black.copy(alpha = 0.78f),
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                                )
                            }
                            MetadataPill(
                                text = FormatUtils.formatDuration(video.durationMs),
                                containerColor = Color.Black.copy(alpha = 0.78f),
                                contentColor = Color.White,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                            )
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = FormatUtils.formatFileSize(video.sizeBytes),
                                style = TabularLabelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (video.hasAttachedSubtitle) {
                                MetadataPill(
                                    text = "SUB",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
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
internal fun DirectoryBreadcrumbBar(currentPath: String, onNavigateTo: (String) -> Unit, modifier: Modifier = Modifier) {
    val segs = remember(currentPath) { currentPath.split('/').filter { it.isNotBlank() } }
    Surface(modifier = modifier.fillMaxWidth(), shape = PranavShapes.Card, color = MaterialTheme.colorScheme.surfaceContainer, border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder)) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Storage", style = MaterialTheme.typography.labelLarge, color = if (segs.isEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clickable { onNavigateTo("") }.padding(6.dp))
            var acc = ""
            segs.forEachIndexed { idx, s ->
                acc = if (acc.isEmpty()) s else "$acc/$s"
                val target = acc
                Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Text(s, style = MaterialTheme.typography.labelLarge, color = if (idx == segs.lastIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clickable { onNavigateTo(target) }.padding(6.dp))
            }
        }
    }
}

@Composable
fun FolderCard(
    folder: FolderItem,
    onClick: () -> Unit,
    onHide: () -> Unit,
    onHideToVault: () -> Unit,
    onPickThumbnail: () -> Unit = {},
    onResetThumbnail: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LocalPranavColors.current
    var menu by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressTilt3D(maxTiltDeg = 3.5f)
            .clip(PranavShapes.Card)
            .liquidGlassSheen(cornerRadius = 18.dp, isLight = LocalPranavTokens.current.isLightTheme)
            .clickable(onClick = onClick),
        shape = PranavShapes.Card,
        color = colors.glassCardFill,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, colors.glassHighlightBorder),
        shadowElevation = 4.dp,
    ) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            FolderCollageThumbnail(folder.previewUris, Modifier.size(width = 88.dp, height = 64.dp), customImagePath = folder.customThumbnailPath)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(folder.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                    if (folder.unwatchedCount > 0) MetadataPill("${folder.unwatchedCount} NEW", colors.badgeNew.copy(alpha = 0.18f), colors.badgeNew)
                }
                Text(folder.relativePath, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${folder.videoCount} ${if (folder.videoCount == 1) "video" else "videos"} · ${FormatUtils.formatFileSize(folder.totalSizeBytes)}", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(PranavSpace.MinTouchTarget)) {
                    Icon(Icons.Rounded.MoreVert, "Folder options for ${folder.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Hide Folder from Library") }, leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) }, onClick = { menu = false; onHide() })
                    DropdownMenuItem(text = { Text("Use Custom Cover") }, leadingIcon = { Icon(Icons.Rounded.VideoLibrary, null) }, onClick = { menu = false; onPickThumbnail() })
                    if (!folder.customThumbnailPath.isNullOrBlank()) {
                        DropdownMenuItem(text = { Text("Reset Auto Cover") }, leadingIcon = { Icon(Icons.Rounded.History, null) }, onClick = { menu = false; onResetThumbnail() })
                    }
                    DropdownMenuItem(text = { Text("Move Folder to Vault") }, leadingIcon = { Icon(Icons.Rounded.Lock, null) }, onClick = { menu = false; onHideToVault() })
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DetailedVideoRow(
    video: VideoItem,
    cleanTitleMode: Boolean,
    isSelected: Boolean,
    selectionMode: Boolean,
    highlightQuery: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressTilt3D(maxTiltDeg = 3f)
            .clip(PranavShapes.Card)
            .combinedClickable(
                onClick = onClick,
                onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() },
            ),
        shape = PranavShapes.Card,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else LocalPranavColors.current.glassCardFill,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = if (isSelected) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, LocalPranavColors.current.glassHighlightBorder),
        shadowElevation = 3.dp,
    ) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selectionMode) {
                Icon(if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (isSelected) "Selected" else "Not selected", tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 10.dp).size(22.dp))
            }
            VideoThumbnailBox(video, Modifier.width(126.dp), showBadges = true, isSelected = isSelected)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(highlightedText(video.effectiveTitle(cleanTitleMode), highlightQuery, MaterialTheme.colorScheme.primary), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    video.episodePill?.let { MetadataPill(it, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer) }
                    Text(FormatUtils.formatFileSize(video.sizeBytes), style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(video.folderName, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!selectionMode) {
                IconButton(onClick = onMoreClick, modifier = Modifier.size(PranavSpace.MinTouchTarget)) {
                    Icon(Icons.Rounded.MoreVert, "More actions for ${video.effectiveTitle(cleanTitleMode)}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CompactVideoRow(
    video: VideoItem,
    cleanTitleMode: Boolean,
    isSelected: Boolean,
    selectionMode: Boolean,
    highlightQuery: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = Modifier.fillMaxWidth().pressCardScale().clip(PranavShapes.Card).combinedClickable(
            onClick = onClick,
            onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() },
        ),
        shape = PranavShapes.Card,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else LocalPranavColors.current.glassCardFill,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = if (isSelected) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, LocalPranavColors.current.glassHighlightBorder),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selectionMode) {
                Icon(if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 8.dp).size(20.dp))
            }
            VideoThumbnailBox(video, Modifier.width(84.dp), showBadges = true, isSelected = isSelected)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(highlightedText(video.effectiveTitle(cleanTitleMode), highlightQuery, MaterialTheme.colorScheme.primary), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(video.resolutionBadge, FormatUtils.formatFileSize(video.sizeBytes), video.folderName).joinToString(" · "), style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!selectionMode) IconButton(onClick = onMoreClick, modifier = Modifier.size(PranavSpace.MinTouchTarget)) { Icon(Icons.Rounded.MoreVert, "Actions", Modifier.size(20.dp)) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GridVideoCard(
    video: VideoItem,
    cleanTitleMode: Boolean,
    isSelected: Boolean,
    selectionMode: Boolean,
    highlightQuery: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .pressTilt3D(maxTiltDeg = 3f)
            .clip(PranavShapes.Card)
            .combinedClickable(
                onClick = onClick,
                onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() },
            ),
        shape = PranavShapes.Card,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else LocalPranavColors.current.glassCardFill,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = if (isSelected) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, LocalPranavColors.current.glassHighlightBorder),
        shadowElevation = 4.dp,
    ) {
        Column(Modifier.padding(8.dp)) {
            VideoThumbnailBox(video = video, modifier = Modifier.fillMaxWidth(), showBadges = true, isSelected = isSelected)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(highlightedText(video.effectiveTitle(cleanTitleMode), highlightQuery, MaterialTheme.colorScheme.primary), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(FormatUtils.formatFileSize(video.sizeBytes), style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!selectionMode) IconButton(onClick = onMoreClick, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.MoreVert, "Actions", Modifier.size(18.dp)) }
            }
        }
    }
}

@Composable
fun SeriesCard(
    series: SeriesGroup,
    onOpenSeries: () -> Unit,
    onResumeEpisode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressTilt3D(maxTiltDeg = 4f)
            .clip(PranavShapes.Card)
            .liquidGlassSheen(cornerRadius = 18.dp, isLight = LocalPranavTokens.current.isLightTheme)
            .clickable(onClick = onOpenSeries),
        shape = PranavShapes.Card,
        color = LocalPranavColors.current.glassCardFill,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, LocalPranavColors.current.glassHighlightBorder),
        shadowElevation = 5.dp,
    ) {
        val colors = LocalPranavColors.current
        val watchFrac = if (series.totalEpisodes > 0) (series.watchedCount.toFloat() / series.totalEpisodes.toFloat()).coerceIn(0f, 1f) else 0f
        val seasonLabel = if (series.seasons.size > 1) "${series.seasons.size} Seasons" else "Season ${series.seasons.firstOrNull() ?: 1}"
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(modifier = Modifier.width(132.dp).aspectRatio(16f / 9f).clip(PranavShapes.Thumbnail).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                MediaThumbnail(series.posterUri, series.showName, Modifier.fillMaxSize(), customImagePath = series.customThumbnailPath)
                MetadataPill("${series.totalEpisodes} Ep", Color.Black.copy(alpha = 0.78f), Color.White, Modifier.align(Alignment.BottomEnd).padding(6.dp))
                if (watchFrac > 0f) {
                    Box(Modifier.fillMaxWidth().height(3.dp).align(Alignment.BottomCenter).background(colors.progressTrack)) {
                        Box(Modifier.fillMaxWidth(watchFrac).fillMaxHeight().background(colors.accentGradient))
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(series.showName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("$seasonLabel · ${series.watchedCount} / ${series.totalEpisodes} watched", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(
                    onClick = onResumeEpisode,
                    shape = PranavShapes.Pill,
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, colors.glassHighlightBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .background(colors.accentGradient)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = colors.onAccent, modifier = Modifier.size(16.dp))
                        Text("Resume ${series.resumeLabel}", style = TabularLabelSmall, color = colors.onAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

fun highlightedText(text: String, query: String, highlightColor: Color): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(text)
    val start = text.indexOf(query.trim(), ignoreCase = true)
    if (start < 0) return AnnotatedString(text)
    val end = (start + query.trim().length).coerceAtMost(text.length)
    return buildAnnotatedString {
        append(text.substring(0, start))
        withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold)) { append(text.substring(start, end)) }
        append(text.substring(end))
    }
}

internal fun findTreeNode(root: DirectoryTreeNode, target: String): DirectoryTreeNode? {
    if (target.isBlank() || root.path == target) return root
    for (c in root.subFolders) if (target == c.path || target.startsWith("${c.path}/")) return findTreeNode(c, target)
    return null
}
