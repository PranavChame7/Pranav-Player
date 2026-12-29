package com.pranavplayer.app.core.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.pranavplayer.app.core.database.PlaylistWithCount
import com.pranavplayer.app.core.datastore.FolderSortField
import com.pranavplayer.app.core.datastore.SortDirection
import com.pranavplayer.app.core.datastore.SortSpec
import com.pranavplayer.app.core.datastore.VideoFilter
import com.pranavplayer.app.core.datastore.VideoSortField
import com.pranavplayer.app.core.media.DetailedMediaInfo
import com.pranavplayer.app.core.media.FormatUtils
import androidx.compose.ui.res.stringResource
import com.pranavplayer.app.NextLibFallbackRequest
import com.pranavplayer.app.R
import com.pranavplayer.app.SmartVideoThumbRequest
import com.pranavplayer.app.core.media.VideoItem
import java.io.File
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.PranavSpace
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.draw.shadow

fun Modifier.shimmerPlaceholder(): Modifier = composed {
    val colors = LocalPranavColors.current
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translate by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(tween(1150, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmer_x",
    )
    background(
        Brush.linearGradient(
            listOf(colors.shimmerBase, colors.shimmerHighlight, colors.shimmerBase),
            start = Offset(translate, 0f),
            end = Offset(translate + 240f, 160f),
        )
    )
}

@Composable
fun MediaThumbnail(
    uri: Uri?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    fallbackIcon: ImageVector = Icons.Rounded.VideoLibrary,
    customImagePath: String? = null,
    videoDurationMs: Long = 0L,
) {
    val context = LocalContext.current
    val customFile = remember(customImagePath) {
        customImagePath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
    }
    if (customFile != null) {
        val req = remember(customFile.absolutePath, customFile.lastModified()) {
            ImageRequest.Builder(context).data(customFile).crossfade(true).build()
        }
        SubcomposeAsyncImage(
            model = req,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier,
            loading = { Box(Modifier.fillMaxSize().shimmerPlaceholder()) },
        )
        return
    }
    if (uri == null || uri == Uri.EMPTY) {
        Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            Icon(fallbackIcon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f), modifier = Modifier.size(26.dp))
        }
        return
    }
    var useNextLibFallback by remember(uri) { mutableStateOf(false) }
    val isVideoThumb = fallbackIcon == Icons.Rounded.VideoLibrary
    val modelData: Any = when {
        useNextLibFallback -> NextLibFallbackRequest(uri)
        isVideoThumb -> SmartVideoThumbRequest(uri, videoDurationMs)
        else -> uri
    }
    val request = remember(modelData) { ImageRequest.Builder(context).data(modelData).crossfade(true).build() }
    SubcomposeAsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier,
        loading = { Box(Modifier.fillMaxSize().shimmerPlaceholder()) },
        error = {
            if (!useNextLibFallback && fallbackIcon == Icons.Rounded.VideoLibrary) {
                useNextLibFallback = true
                Box(Modifier.fillMaxSize().shimmerPlaceholder())
            } else {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                    Icon(fallbackIcon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f), modifier = Modifier.size(26.dp))
                }
            }
        },
    )
}

@Composable
fun AlbumArtwork(uri: Uri?, title: String, modifier: Modifier = Modifier, customImagePath: String? = null) {
    MediaThumbnail(
        uri = uri,
        contentDescription = title,
        modifier = modifier,
        fallbackIcon = Icons.Rounded.MusicNote,
        customImagePath = customImagePath,
    )
}

@Composable
fun FolderCollageThumbnail(previewUris: List<Uri>, modifier: Modifier = Modifier, customImagePath: String? = null) {
    val colors = LocalPranavColors.current
    Box(
        modifier = modifier
            .clip(PranavShapes.Thumbnail)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, colors.hairlineBorder, PranavShapes.Thumbnail),
    ) {
        when {
            !customImagePath.isNullOrBlank() -> MediaThumbnail(null, null, Modifier.fillMaxSize(), customImagePath = customImagePath)
            previewUris.size >= 4 -> {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        MediaThumbnail(previewUris[0], null, Modifier.weight(1f).fillMaxHeight())
                        Spacer(Modifier.width(1.dp))
                        MediaThumbnail(previewUris[1], null, Modifier.weight(1f).fillMaxHeight())
                    }
                    Spacer(Modifier.height(1.dp))
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        MediaThumbnail(previewUris[2], null, Modifier.weight(1f).fillMaxHeight())
                        Spacer(Modifier.width(1.dp))
                        MediaThumbnail(previewUris[3], null, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
            previewUris.isNotEmpty() -> MediaThumbnail(previewUris.first(), null, Modifier.fillMaxSize())
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), modifier = Modifier.size(30.dp))
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(5.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(4.dp),
        ) {
            Icon(Icons.Rounded.FolderOpen, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
        }
    }
}

@Composable
fun MetadataPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier, shape = RoundedCornerShape(6.dp), color = containerColor, contentColor = contentColor) {
        Text(
            text = text,
            style = TabularLabelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/**
 * Phase 4 Video Thumbnail:
 * - 8 dp corners, duration chip, thin 3 dp amber progress bar, quality badge, NEW dot, and clear selected state.
 */
@Composable
fun VideoThumbnailBox(
    video: VideoItem,
    modifier: Modifier = Modifier,
    aspectRatio: Float = 16f / 9f,
    showBadges: Boolean = true,
    isSelected: Boolean = false,
) {
    val colors = LocalPranavColors.current
    Box(
        modifier = modifier
            .aspectRatio(aspectRatio)
            .clip(PranavShapes.Thumbnail)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else colors.hairlineBorder,
                shape = PranavShapes.Thumbnail,
            ),
    ) {
        MediaThumbnail(video.uri, video.cleanTitle, Modifier.fillMaxSize(), customImagePath = video.customThumbnailPath, videoDurationMs = video.durationMs)

        // NEW dot (top-start) for unwatched new videos
        if (showBadges && video.isNew && !isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(1.5.dp, Color.Black.copy(alpha = 0.72f), CircleShape),
            )
        }

        // Quality badge (top-end: 4K / 1080p / 720p / HDR)
        if (showBadges) {
            val qualityText = video.hdrBadge?.let {
                if (video.resolutionBadge != null) "${video.resolutionBadge} · HDR" else "HDR"
            } ?: video.resolutionBadge
            if (!qualityText.isNullOrBlank()) {
                MetadataPill(
                    text = qualityText,
                    containerColor = Color.Black.copy(alpha = 0.76f),
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                )
            }
        }

        // Duration chip (bottom-right)
        MetadataPill(
            text = FormatUtils.formatDuration(video.durationMs),
            containerColor = Color.Black.copy(alpha = 0.78f),
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(horizontal = 6.dp, vertical = if (video.progressFraction > 0.01f && !video.isWatched) 7.dp else 6.dp),
        )

        // Thin 3 dp single-accent progress bar
        if (video.progressFraction > 0.01f && !video.isWatched) {
            Box(Modifier.fillMaxWidth().height(3.dp).align(Alignment.BottomCenter).background(colors.progressTrack)) {
                Box(Modifier.fillMaxWidth(video.progressFraction).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
            }
        }

        // Clear selected state overlay
        if (isSelected) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)))
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Check, "Selected", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(15.dp))
            }
        }
    }
}

/** Proper error state view with retry action (Phase 4). */
@Composable
fun ErrorStateView(
    title: String,
    subtitle: String,
    actionLabel: String = "Try Again",
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    EmptyStateView(
        icon = Icons.Rounded.ErrorOutline,
        title = title,
        subtitle = subtitle,
        actionLabel = actionLabel,
        onAction = onRetry,
        modifier = modifier,
    )
}

/** Proper loading shimmer skeleton for Home & Video lists (Phase 4). */
@Composable
fun VideoHomeLoadingSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Large Continue Watching 16:9 hero skeleton
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(PranavShapes.Card)
                .shimmerPlaceholder(),
        )
        // New Downloads row skeleton
        Box(Modifier.width(140.dp).height(18.dp).clip(PranavShapes.Thumbnail).shimmerPlaceholder())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(2) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(16f / 9f)
                        .clip(PranavShapes.Card)
                        .shimmerPlaceholder(),
                )
            }
        }
        // Folders / videos rows skeleton
        Box(Modifier.width(100.dp).height(18.dp).clip(PranavShapes.Thumbnail).shimmerPlaceholder())
        repeat(4) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(width = 112.dp, height = 64.dp).clip(PranavShapes.Thumbnail).shimmerPlaceholder())
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth(0.75f).height(16.dp).clip(PranavShapes.Thumbnail).shimmerPlaceholder())
                    Box(Modifier.fillMaxWidth(0.45f).height(12.dp).clip(PranavShapes.Thumbnail).shimmerPlaceholder())
                }
            }
        }
    }
}

@Composable
fun ResumeLastVideoFab(
    video: VideoItem?,
    cleanTitleMode: Boolean,
    expanded: Boolean,
    onClick: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = video != null,
        enter = fadeIn() + scaleIn(initialScale = 0.85f),
        exit = fadeOut() + scaleOut(targetScale = 0.85f),
        modifier = modifier,
    ) {
        if (video != null) {
            val haptics = LocalHapticFeedback.current
            val colors = LocalPranavColors.current
            Surface(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick(video)
                },
                shape = CircleShape,
                color = Color.Transparent,
                border = BorderStroke(1.2.dp, colors.glassHighlightBorder),
                shadowElevation = 12.dp,
                modifier = Modifier.size(58.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.accentGradient),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "${stringResource(R.string.action_resume)} ${video.effectiveTitle(cleanTitleMode)}",
                        tint = colors.onAccent,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun FastScroller(
    itemCount: Int,
    firstVisibleIndex: Int,
    onScrollToIndex: suspend (Int) -> Unit,
    labelForIndex: (Int) -> String,
    modifier: Modifier = Modifier,
) {
    if (itemCount < 16) return
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val activeFraction = if (isDragging) dragFraction else (firstVisibleIndex.toFloat() / (itemCount - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
    val currentIndex = ((activeFraction * (itemCount - 1)).roundToInt()).coerceIn(0, itemCount - 1)
    val bubbleLabel = remember(currentIndex, itemCount) { labelForIndex(currentIndex) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .width(34.dp)
            .padding(vertical = 12.dp)
            .pointerInput(itemCount) {
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        scope.launch { onScrollToIndex((dragFraction * (itemCount - 1)).roundToInt().coerceIn(0, itemCount - 1)) }
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        scope.launch { onScrollToIndex((dragFraction * (itemCount - 1)).roundToInt().coerceIn(0, itemCount - 1)) }
                    },
                )
            },
    ) {
        val trackHeightPx = with(density) { maxHeight.toPx() }
        val thumbHeightPx = with(density) { 44.dp.toPx() }
        val thumbY = ((trackHeightPx - thumbHeightPx) * activeFraction).roundToInt().coerceAtLeast(0)

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 4.dp)
                .offset { IntOffset(0, thumbY) }
                .width(if (isDragging) 8.dp else 4.dp)
                .height(44.dp)
                .clip(CircleShape)
                .background(if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
        )
        if (isDragging && bubbleLabel.isNotBlank()) {
            Surface(
                modifier = Modifier.align(Alignment.TopEnd).offset { IntOffset(-with(density) { 26.dp.roundToPx() }, thumbY) },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 6.dp,
            ) {
                Text(bubbleLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
    }
}

@Composable
fun ListFastScroller(listState: LazyListState, itemCount: Int, labelForIndex: (Int) -> String, modifier: Modifier = Modifier) {
    FastScroller(itemCount, listState.firstVisibleItemIndex, { listState.scrollToItem(it) }, labelForIndex, modifier)
}

@Composable
fun GridFastScroller(gridState: LazyGridState, itemCount: Int, labelForIndex: (Int) -> String, modifier: Modifier = Modifier) {
    FastScroller(itemCount, gridState.firstVisibleItemIndex, { gridState.scrollToItem(it) }, labelForIndex, modifier)
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
            modifier = Modifier.size(72.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = onAction, shape = RoundedCornerShape(14.dp)) { Text(actionLabel) }
        }
    }
}

@Composable
fun PermissionGateView(
    title: String,
    subtitle: String,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.PermMedia, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
                Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Button(onClick = onRequestPermission, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Text(stringResource(R.string.permission_allow_media))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SortAndFilterBottomSheet(
    currentSort: SortSpec,
    activeFilter: VideoFilter,
    folderScopeName: String? = null,
    isUsingFolderOverride: Boolean = false,
    onSelectSort: (SortSpec, Boolean) -> Unit,
    onSelectFilter: (VideoFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    var applyToFolderOnly by remember(folderScopeName, isUsingFolderOverride) {
        mutableStateOf(folderScopeName != null && isUsingFolderOverride)
    }
    ModalBottomSheet(onDismissRequest = onDismiss, shape = PranavShapes.Sheet, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Sort & Filter", style = MaterialTheme.typography.titleLarge)
            if (folderScopeName != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Override sort for \"$folderScopeName\"", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("Off applies sort globally", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = applyToFolderOnly, onCheckedChange = { applyToFolderOnly = it; onSelectSort(currentSort, it) })
                }
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SortDirection.entries.forEachIndexed { idx, dir ->
                    SegmentedButton(
                        selected = currentSort.direction == dir,
                        onClick = { onSelectSort(currentSort.copy(direction = dir), applyToFolderOnly) },
                        shape = SegmentedButtonDefaults.itemShape(idx, SortDirection.entries.size),
                        icon = { Icon(if (dir == SortDirection.ASC) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward, null, Modifier.size(16.dp)) },
                    ) { Text(dir.label) }
                }
            }
            Text("Sort By", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            VideoSortField.entries.forEach { field ->
                val selected = currentSort.field == field
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onSelectSort(currentSort.copy(field = field), applyToFolderOnly) }.padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(field.label, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                    if (selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
            HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
            Text("Quick Filter", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoFilter.entries.forEach { f ->
                    FilterChip(selected = activeFilter == f, onClick = { onSelectFilter(f) }, label = { Text(f.label) })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderSortBottomSheet(
    currentField: FolderSortField,
    currentDirection: SortDirection,
    onSelect: (FolderSortField, SortDirection) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, shape = PranavShapes.Sheet, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Sort Folders", style = MaterialTheme.typography.titleLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SortDirection.entries.forEachIndexed { idx, dir ->
                    SegmentedButton(
                        selected = currentDirection == dir,
                        onClick = { onSelect(currentField, dir) },
                        shape = SegmentedButtonDefaults.itemShape(idx, SortDirection.entries.size),
                    ) { Text(dir.label) }
                }
            }
            FolderSortField.entries.forEach { field ->
                val selected = currentField == field
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onSelect(field, currentDirection) }.padding(vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(field.label, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                    if (selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

/**
 * Phase 4 Long-Press Video Details Sheet:
 * Large 16:9 still, title, year, size, audio & subtitle tracks, Resume, Start over, and all file actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoActionsBottomSheet(
    video: VideoItem,
    cleanTitleMode: Boolean,
    detailsInfo: DetailedMediaInfo? = null,
    isLoadingDetails: Boolean = false,
    onPlay: () -> Unit,
    onPlayFromStart: () -> Unit,
    onSelectMultiple: () -> Unit = {},
    onPlayAsAudio: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleWatched: () -> Unit,
    onEditTitle: () -> Unit = {},
    onAttachSubtitle: () -> Unit = {},
    onClearAttachedSubtitle: () -> Unit = {},
    onMoveToMovies: () -> Unit = {},
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onHideToVault: () -> Unit,
    onPickCustomThumbnail: () -> Unit,
    onResetCustomThumbnail: () -> Unit,
    onMediaInfo: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, shape = PranavShapes.Sheet, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp).verticalScroll(rememberScrollState())) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Large 16:9 still
                VideoThumbnailBox(video = video, modifier = Modifier.fillMaxWidth(), showBadges = true)

                // Title, Year, Size, Folder
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = video.effectiveTitle(cleanTitleMode),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val metaLine = buildList {
                        video.year?.let { add(it.toString()) }
                        add(FormatUtils.formatFileSize(video.sizeBytes))
                        video.resolutionBadge?.let { add(it) }
                        add(video.folderName)
                    }.joinToString(" · ")
                    Text(metaLine, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                // Audio & Subtitle tracks summary
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = PranavShapes.Card,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (isLoadingDetails && detailsInfo == null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Text("Reading audio & subtitle tracks…", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            val audioSummary = detailsInfo?.audioTracks?.takeIf { it.isNotEmpty() }?.joinToString(" · ") { t ->
                                listOfNotNull(t.language, t.codec, t.details.substringBefore(" ·")).joinToString(" ")
                            } ?: video.audioCodecBadge ?: "Default audio"
                            val subSummary = buildList {
                                if (video.hasAttachedSubtitle) add("Attached external sub")
                                detailsInfo?.subtitleTracks?.forEach { s ->
                                    add(listOfNotNull(s.language, s.codec).joinToString(" ").ifBlank { "Embedded" })
                                }
                            }.distinct().take(4).joinToString(" · ").ifBlank { "No embedded subtitles" }

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Audiotrack, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                Text(audioSummary, style = TabularLabelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Subtitles, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                Text(subSummary, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // Primary action buttons: Resume (or Play) + Start over
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onPlay,
                        modifier = Modifier.weight(1f).heightIn(min = PranavSpace.MinTouchTarget),
                        shape = PranavShapes.Card,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (video.isInProgress) "Resume" else "Play", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onPlayFromStart,
                        modifier = Modifier.weight(1f).heightIn(min = PranavSpace.MinTouchTarget),
                        shape = PranavShapes.Card,
                    ) {
                        Icon(Icons.Rounded.Replay, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Start over", maxLines = 1)
                    }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = LocalPranavColors.current.hairlineBorder)
            SheetActionRow(Icons.Rounded.CheckBox, "Select Multiple", onSelectMultiple)
            SheetActionRow(Icons.Rounded.Edit, "Edit Title", onEditTitle)
            SheetActionRow(
                Icons.Rounded.Subtitles,
                if (video.hasAttachedSubtitle) "Change Attached Subtitle" else "Attach Subtitle",
                onAttachSubtitle,
            )
            if (video.hasAttachedSubtitle) {
                SheetActionRow(Icons.Rounded.Replay, "Remove Attached Subtitle", onClearAttachedSubtitle)
            }
            if (!video.isInMovies && !video.isVaultItem) {
                SheetActionRow(Icons.Rounded.DriveFileMove, "Move to Movies", onMoveToMovies)
            }
            SheetActionRow(Icons.Rounded.Headphones, "Play as Background Audio", onPlayAsAudio)
            SheetActionRow(if (video.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (video.isFavorite) "Remove from Favorites" else "Add to Favorites", onToggleFavorite)
            SheetActionRow(Icons.Rounded.PlaylistAdd, "Add to Playlist", onAddToPlaylist)
            SheetActionRow(if (video.isWatched) Icons.Rounded.RadioButtonUnchecked else Icons.Rounded.CheckCircle, if (video.isWatched) "Mark as Unwatched" else "Mark as Watched", onToggleWatched)
            SheetActionRow(Icons.Rounded.DriveFileRenameOutline, "Rename File", onRename)
            SheetActionRow(Icons.Rounded.Share, "Share", onShare)
            SheetActionRow(Icons.Rounded.Lock, "Hide to Vault", onHideToVault)
            SheetActionRow(Icons.Rounded.PermMedia, "Use Custom Thumbnail", onPickCustomThumbnail)
            if (!video.customThumbnailPath.isNullOrBlank()) {
                SheetActionRow(Icons.Rounded.Replay, "Reset to Auto Thumbnail", onResetCustomThumbnail)
            }
            SheetActionRow(Icons.Rounded.Info, "Full Media Info", onMediaInfo)
            SheetActionRow(Icons.Rounded.Delete, "Delete Video", onDelete, isDestructive = true)
        }
    }
}

@Composable
fun SheetActionRow(icon: ImageVector, label: String, onClick: () -> Unit, isDestructive: Boolean = false) {
    val tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaInfoBottomSheet(
    info: DetailedMediaInfo?,
    isLoading: Boolean,
    onHashCopied: () -> Unit,
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    ModalBottomSheet(onDismissRequest = onDismiss, shape = PranavShapes.Sheet, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Detailed Media Info", style = MaterialTheme.typography.titleLarge)
            if (isLoading || info == null) {
                Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
            } else {
                InfoCard("File & Container") {
                    InfoPair("Raw Filename", info.fileName)
                    InfoPair("Container", info.containerFormat)
                    InfoPair("Size", FormatUtils.formatFileSize(info.fileSizeBytes))
                    InfoPair("Duration", FormatUtils.formatDuration(info.durationMs))
                    InfoPair("Path", info.filePath)
                }
                InfoCard("Video Stream") {
                    InfoPair("Codec", info.videoCodec)
                    InfoPair("Resolution", if (info.width > 0) "${info.width} × ${info.height}" else "Unknown")
                    InfoPair("Frame Rate", info.frameRate?.let { "%.3f fps".format(it) } ?: "Unknown")
                    InfoPair("Bitrate", FormatUtils.formatBitrate(info.videoBitrate))
                    InfoPair("Color / HDR", info.colorHdr)
                }
                if (info.audioTracks.isNotEmpty()) {
                    InfoCard("Audio Tracks (${info.audioTracks.size})") {
                        info.audioTracks.forEachIndexed { i, t -> InfoPair("#${i + 1} ${t.codec}${t.language?.let { " [$it]" }.orEmpty()}", t.details) }
                    }
                }
                if (info.subtitleTracks.isNotEmpty()) {
                    InfoCard("Embedded Subtitles (${info.subtitleTracks.size})") {
                        info.subtitleTracks.forEachIndexed { i, s -> InfoPair("#${i + 1} ${s.codec}${s.language?.let { " [$it]" }.orEmpty()}", s.details) }
                    }
                }
                InfoCard("OpenSubtitles 64-bit Hash (Rust)") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(info.openSubtitlesHash ?: "Unavailable (< 64 KB)", fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                        if (!info.openSubtitlesHash.isNullOrBlank()) {
                            IconButton(onClick = { clipboard.setText(AnnotatedString(info.openSubtitlesHash)); onHashCopied() }) {
                                Icon(Icons.Rounded.ContentCopy, "Copy hash")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun InfoPair(k: String, v: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(k, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.38f))
        Spacer(Modifier.width(8.dp))
        Text(v, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.62f))
    }
}

@Composable
fun EditTitleDialog(
    initialTitle: String,
    hasCustomTitle: Boolean,
    onConfirm: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Title") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    label = { Text("Display title") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hasCustomTitle) {
                    TextButton(onClick = onReset) { Text("Reset to auto-cleaned title") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(title.trim()) }, enabled = title.isNotBlank()) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun RenameDialog(initialName: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename File") },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("File name") }, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank() && name != initialName) { Text(stringResource(R.string.action_rename)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun DeleteConfirmDialog(count: Int, singleName: String? = null, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (count == 1) "Delete Item?" else "Delete $count Items?") },
        text = { Text(if (count == 1 && singleName != null) "\"$singleName\" will be permanently removed." else "$count items will be permanently removed from storage.") },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun AddToPlaylistDialog(
    playlists: List<PlaylistWithCount>,
    onSelectPlaylist: (Long) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to Playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = newName, onValueChange = { newName = it }, singleLine = true, label = { Text("New playlist") }, modifier = Modifier.fillMaxWidth())
                if (newName.isNotBlank()) {
                    TextButton(onClick = { onCreatePlaylist(newName.trim()); newName = "" }) { Text("Create & Add \"${newName.trim()}\"") }
                }
                if (playlists.isNotEmpty()) {
                    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                    playlists.forEach { pl ->
                        Row(Modifier.fillMaxWidth().clickable { onSelectPlaylist(pl.id) }.padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(pl.name, style = MaterialTheme.typography.bodyLarge)
                            Text("${pl.itemCount} items", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
