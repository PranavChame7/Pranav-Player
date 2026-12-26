package com.pranavplayer.app.feature.studio

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.pranavplayer.app.core.database.PlaylistDao
import com.pranavplayer.app.core.database.PlaylistEntity
import com.pranavplayer.app.core.database.PlaylistItemEntity
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.MediaStoreRepository
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import com.pranavplayer.core.nativebridge.PlaylistEntry
import com.pranavplayer.core.nativebridge.RustMediaUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import javax.inject.Inject

@Immutable
data class DuplicateMediaGroup(
    val hash: String,
    val sizeBytes: Long,
    val items: List<Pair<String, String>>, // displayName to uri
)

@Immutable
data class OfflineStudioUiState(
    val isBusy: Boolean = false,
    val activeJobLabel: String = "",
    val progressFraction: Float = 0f,
    val duplicateGroups: List<DuplicateMediaGroup> = emptyList(),
    val reclaimableBytes: Long = 0L,
    val statusMessage: String? = null,
)

@OptIn(UnstableApi::class)
@HiltViewModel
class OfflineStudioViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaStoreRepository: MediaStoreRepository,
    private val playlistDao: PlaylistDao,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OfflineStudioUiState())
    val uiState: StateFlow<OfflineStudioUiState> = _uiState.asStateFlow()

    private var activeTransformer: Transformer? = null
    private var activeOutputFile: File? = null

    fun consumeStatus() {
        _uiState.value = _uiState.value.copy(statusMessage = null)
    }

    fun cancelActiveExport() {
        activeTransformer?.cancel()
        activeTransformer = null
        activeOutputFile?.delete()
        activeOutputFile = null
        _uiState.value = _uiState.value.copy(
            isBusy = false,
            activeJobLabel = "",
            progressFraction = 0f,
            statusMessage = "Export cancelled and temporary file cleaned up.",
        )
    }

    fun extractAudioFromVideo(sourceUri: Uri, baseName: String) {
        if (_uiState.value.isBusy) return
        val tmpDir = File(context.cacheDir, "studio_tmp").apply { mkdirs() }
        if (!hasEnoughFreeSpace(tmpDir, 32L * 1024L * 1024L)) {
            _uiState.value = _uiState.value.copy(statusMessage = "Not enough free storage space for audio export.")
            return
        }
        val safeName = baseName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(48).ifBlank { "audio_extract" }
        val fileName = "${safeName}_${System.currentTimeMillis()}.m4a"
        val tempFile = File(tmpDir, fileName)
        activeOutputFile = tempFile

        val editedItem = EditedMediaItem.Builder(MediaItem.fromUri(sourceUri))
            .setRemoveVideo(true)
            .build()

        runTransformer(
            label = "Extracting M4A Audio…",
            editedItem = editedItem,
            tempFile = tempFile,
            finalDisplayName = fileName,
            isVideoExport = false,
            audioMimeType = MimeTypes.AUDIO_AAC,
        )
    }

    fun trimVideoClip(sourceUri: Uri, baseName: String, startMs: Long, endMs: Long) {
        if (_uiState.value.isBusy) return
        if (endMs <= startMs + 500L) {
            _uiState.value = _uiState.value.copy(statusMessage = "Select a trim window longer than 0.5 seconds.")
            return
        }
        val tmpDir = File(context.cacheDir, "studio_tmp").apply { mkdirs() }
        if (!hasEnoughFreeSpace(tmpDir, 64L * 1024L * 1024L)) {
            _uiState.value = _uiState.value.copy(statusMessage = "Not enough free storage space for video clip.")
            return
        }
        val safeName = baseName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(48).ifBlank { "clip" }
        val fileName = "${safeName}_trim_${System.currentTimeMillis()}.mp4"
        val tempFile = File(tmpDir, fileName)
        activeOutputFile = tempFile

        val clippedItem = MediaItem.Builder()
            .setUri(sourceUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs.coerceAtLeast(0L))
                    .setEndPositionMs(endMs)
                    .build()
            )
            .build()
        val editedItem = EditedMediaItem.Builder(clippedItem).build()

        runTransformer(
            label = "Trimming Video Clip…",
            editedItem = editedItem,
            tempFile = tempFile,
            finalDisplayName = fileName,
            isVideoExport = true,
            audioMimeType = null,
        )
    }

    private suspend fun publishExportToMediaStore(tempFile: File, displayName: String, isVideo: Boolean): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val mime = if (isVideo) "video/mp4" else "audio/mp4"
            val relDir = if (isVideo) "${Environment.DIRECTORY_MOVIES}/PranavPlayer" else "${Environment.DIRECTORY_MUSIC}/PranavPlayer"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = if (isVideo) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "$relDir/")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val destUri = context.contentResolver.insert(collection, values)
                    ?: error("Could not create destination in $relDir")
                try {
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        tempFile.inputStream().use { inp -> inp.copyTo(out, 64 * 1024) }
                    } ?: error("Could not open destination stream")
                    context.contentResolver.update(destUri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                } catch (t: Throwable) {
                    runCatching { context.contentResolver.delete(destUri, null, null) }
                    throw t
                }
            } else {
                val baseDir = Environment.getExternalStoragePublicDirectory(if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC)
                val outDir = File(baseDir, "PranavPlayer").apply { mkdirs() }
                val destFile = File(outDir, displayName)
                tempFile.inputStream().use { inp -> destFile.outputStream().use { out -> inp.copyTo(out, 64 * 1024) } }
                MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf(mime), null)
            }
            tempFile.delete()
            "$relDir/$displayName"
        }
    }

    private fun runTransformer(
        label: String,
        editedItem: EditedMediaItem,
        tempFile: File,
        finalDisplayName: String,
        isVideoExport: Boolean,
        audioMimeType: String?,
    ) {
        _uiState.value = _uiState.value.copy(isBusy = true, activeJobLabel = label, progressFraction = 0.05f)
        val builder = Transformer.Builder(context)
        if (audioMimeType != null) builder.setAudioMimeType(audioMimeType)
        val transformer = builder
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    activeTransformer = null
                    activeOutputFile = null
                    viewModelScope.launch {
                        val pub = publishExportToMediaStore(tempFile, finalDisplayName, isVideoExport)
                        tempFile.delete()
                        _uiState.value = _uiState.value.copy(
                            isBusy = false,
                            activeJobLabel = "",
                            progressFraction = if (pub.isSuccess) 1f else 0f,
                            statusMessage = pub.fold(
                                onSuccess = { "Saved to $it" },
                                onFailure = { "Export save failed: ${it.message}" },
                            ),
                        )
                    }
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    tempFile.delete()
                    activeTransformer = null
                    activeOutputFile = null
                    _uiState.value = _uiState.value.copy(
                        isBusy = false,
                        activeJobLabel = "",
                        progressFraction = 0f,
                        statusMessage = "Export failed: ${exportException.errorCodeName}",
                    )
                }
            })
            .build()

        activeTransformer = transformer
        transformer.start(editedItem, tempFile.absolutePath)

        viewModelScope.launch {
            val holder = ProgressHolder()
            while (isActive && activeTransformer === transformer) {
                val state = transformer.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    _uiState.value = _uiState.value.copy(progressFraction = (holder.progress / 100f).coerceIn(0f, 1f))
                }
                delay(250L)
            }
        }
    }

    fun scanForDuplicates() = viewModelScope.launch {
        if (_uiState.value.isBusy) return@launch
        _uiState.value = _uiState.value.copy(isBusy = true, activeJobLabel = "Hashing local media via Rust 64-bit hasher…", progressFraction = 0.2f)
        val result = withContext(Dispatchers.IO) {
            val videos = mediaStoreRepository.queryAllVideos()
            val bySize = videos.filter { it.sizeBytes >= 65_536L }.groupBy { it.sizeBytes }.filterValues { it.size >= 2 }
            val hashed = mutableMapOf<String, MutableList<Pair<String, String>>>()
            val sizes = mutableMapOf<String, Long>()
            for ((size, candidates) in bySize) {
                for (v in candidates) {
                    val hash = runCatching {
                        context.contentResolver.openFileDescriptor(v.uri, "r")?.use { pfd ->
                            FileInputStream(pfd.fileDescriptor).use { fis ->
                                RustMediaUtils.hashFileInputStream(fis)
                            }
                        }
                    }.getOrNull() ?: continue
                    hashed.getOrPut(hash) { mutableListOf() }.add(v.displayName to v.uri.toString())
                    sizes[hash] = size
                }
            }
            val groups = hashed.filterValues { it.size >= 2 }.map { (h, list) ->
                DuplicateMediaGroup(hash = h, sizeBytes = sizes[h] ?: 0L, items = list)
            }.sortedByDescending { it.sizeBytes * (it.items.size - 1) }
            val reclaimable = groups.sumOf { it.sizeBytes * (it.items.size - 1) }
            groups to reclaimable
        }
        _uiState.value = _uiState.value.copy(
            isBusy = false,
            activeJobLabel = "",
            progressFraction = 0f,
            duplicateGroups = result.first,
            reclaimableBytes = result.second,
            statusMessage = if (result.first.isEmpty()) "No duplicate videos found." else "Found ${result.first.size} duplicate group(s) (${FormatUtils.formatFileSize(result.second)} reclaimable).",
        )
    }

    fun importLocalM3u(uri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        val outcome = runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Unable to read M3U file")
            val entries = RustMediaUtils.parseM3u(raw)
            require(entries.isNotEmpty()) { "No local media entries found (remote URLs are blocked offline)." }
            val plName = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.ifBlank { "Imported Playlist" } ?: "Imported Playlist"
            val plId = playlistDao.insertPlaylist(PlaylistEntity(name = plName, mediaType = "VIDEO"))
            entries.forEachIndexed { idx, e ->
                playlistDao.insertItem(
                    PlaylistItemEntity(
                        playlistId = plId,
                        mediaKey = e.url,
                        uri = e.url,
                        displayName = e.title,
                        durationMs = (e.durationSecs.coerceAtLeast(0L)) * 1000L,
                        sortOrder = idx,
                    )
                )
            }
            entries.size to plName
        }
        _uiState.value = _uiState.value.copy(
            statusMessage = outcome.fold(
                onSuccess = { (n, name) -> "Imported $n local item(s) into playlist \"$name\"." },
                onFailure = { "M3U import failed: ${it.message}" },
            )
        )
    }

    fun exportAllPlaylistsToM3u(destUri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        val outcome = runCatching {
            val items = playlistDao.getAllItemsOnce()
            val entries = items.map {
                PlaylistEntry(
                    title = it.displayName,
                    url = it.uri,
                    durationSecs = it.durationMs / 1000L,
                )
            }
            val m3u = RustMediaUtils.exportM3u(entries)
            context.contentResolver.openOutputStream(destUri)?.use { it.write(m3u.toByteArray(Charsets.UTF_8)) }
                ?: error("Unable to write M3U file")
            entries.size
        }
        _uiState.value = _uiState.value.copy(
            statusMessage = outcome.fold(
                onSuccess = { "Exported $it local playlist item(s) to .m3u." },
                onFailure = { "M3U export failed: ${it.message}" },
            )
        )
    }

    private fun hasEnoughFreeSpace(dir: File, minBytes: Long): Boolean {
        val target = if (dir.exists()) dir else Environment.getExternalStorageDirectory()
        return runCatching { StatFs(target.absolutePath).availableBytes >= minBytes }.getOrDefault(true)
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineStudioScreen(
    onBack: () -> Unit,
    viewModel: OfflineStudioViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var trimRangeSec by remember { mutableStateOf(0f..30f) }
    var pickedTrimUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeStatus()
        }
    }

    val extractPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.extractAudioFromVideo(uri, uri.lastPathSegment?.substringAfterLast('/') ?: "extract")
    }
    val trimPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pickedTrimUri = uri
    }
    val m3uImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importLocalM3u(uri)
    }
    val m3uExportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        if (uri != null) viewModel.exportAllPlaylistsToM3u(uri)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Offline Media Studio", fontWeight = FontWeight.SemiBold)
                        Text("100% On-Device · Media3 Transformer + Rust", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.isBusy) {
                item(key = "active_job") {
                    Surface(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(state.activeJobLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            LinearProgressIndicator(progress = { state.progressFraction }, modifier = Modifier.fillMaxWidth())
                            OutlinedButton(onClick = viewModel::cancelActiveExport) {
                                Icon(Icons.Rounded.Stop, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Cancel")
                            }
                        }
                    }
                }
            }

            item(key = "extract_audio") {
                StudioCard(
                    icon = Icons.Rounded.AudioFile,
                    title = "Video-to-Audio Extractor",
                    subtitle = "Export crisp M4A/AAC audio from any local video directly into Music/PranavPlayer/.",
                ) {
                    Button(
                        onClick = { extractPicker.launch(arrayOf("video/*")) },
                        enabled = !state.isBusy,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Pick Video & Extract M4A")
                    }
                }
            }

            item(key = "video_trimmer") {
                StudioCard(
                    icon = Icons.Rounded.ContentCut,
                    title = "Quick Video Clip Trimmer",
                    subtitle = "Trim any local video offline into Movies/PranavPlayer/ with zero cloud upload.",
                ) {
                    Text(
                        "Range: ${trimRangeSec.start.toInt()}s – ${trimRangeSec.endInclusive.toInt()}s",
                        style = TabularLabelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    RangeSlider(
                        value = trimRangeSec,
                        onValueChange = { trimRangeSec = it },
                        valueRange = 0f..300f,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { trimPicker.launch(arrayOf("video/*")) }, enabled = !state.isBusy) {
                            Text(if (pickedTrimUri == null) "Pick Video" else "Change Video")
                        }
                        Button(
                            onClick = {
                                pickedTrimUri?.let { uri ->
                                    viewModel.trimVideoClip(
                                        uri,
                                        uri.lastPathSegment?.substringAfterLast('/') ?: "clip",
                                        (trimRangeSec.start * 1000L).toLong(),
                                        (trimRangeSec.endInclusive * 1000L).toLong(),
                                    )
                                }
                            },
                            enabled = !state.isBusy && pickedTrimUri != null,
                        ) {
                            Text("Export Trim")
                        }
                    }
                }
            }

            item(key = "dup_finder") {
                StudioCard(
                    icon = Icons.Rounded.FindReplace,
                    title = "Offline Duplicate Media Finder",
                    subtitle = "Rust 64-bit head/tail hasher scans 4 GB+ movies in <1 ms to find exact duplicates.",
                ) {
                    Button(onClick = viewModel::scanForDuplicates, enabled = !state.isBusy, shape = RoundedCornerShape(12.dp)) {
                        Text("Scan Local Videos")
                    }
                    if (state.reclaimableBytes > 0L) {
                        Text(
                            "Reclaimable: ${FormatUtils.formatFileSize(state.reclaimableBytes)} across ${state.duplicateGroups.size} group(s)",
                            style = TabularLabelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
            }

            items(state.duplicateGroups, key = { it.hash }) { grp ->
                Surface(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Hash ${grp.hash.take(10)}… · ${FormatUtils.formatFileSize(grp.sizeBytes)} × ${grp.items.size}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        grp.items.forEach { (name, _) ->
                            Text("• $name", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            item(key = "local_m3u") {
                StudioCard(
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    title = "Local .m3u Playlist Import & Export",
                    subtitle = "Import or export offline .m3u/.m3u8 playlists via Rust (remote URLs automatically ignored).",
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { m3uImportPicker.launch(arrayOf("*/*")) }, enabled = !state.isBusy) {
                            Text("Import .m3u")
                        }
                        OutlinedButton(onClick = { m3uExportPicker.launch("PranavPlayer_Playlists.m3u") }, enabled = !state.isBusy) {
                            Text("Export .m3u")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun StudioCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}
