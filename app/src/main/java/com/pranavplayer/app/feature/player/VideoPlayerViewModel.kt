package com.pranavplayer.app.feature.player

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pranavplayer.app.core.database.BookmarkDao
import com.pranavplayer.app.core.database.BookmarkEntity
import com.pranavplayer.app.core.database.PlaybackStateDao
import com.pranavplayer.app.core.database.VideoPlaybackStateEntity
import com.pranavplayer.app.core.database.WatchLogDao
import com.pranavplayer.app.core.database.WatchLogEntity
import com.pranavplayer.app.core.datastore.AspectRatioMode
import com.pranavplayer.app.core.datastore.DecoderMode
import com.pranavplayer.app.core.datastore.SubtitleAppearance
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.core.media.BluetoothAudioMonitor
import com.pranavplayer.app.core.media.ChapterMarker
import com.pranavplayer.app.core.media.MediaInfoExtractor
import com.pranavplayer.app.core.media.SafFolderScanner
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.pranavplayer.app.core.media.ActiveVideoSessionMeta
import com.pranavplayer.app.core.media.PlayerSessionResult
import com.pranavplayer.app.core.media.SharedVideoSessionManager
import com.pranavplayer.app.feature.library.MediaInfoDialogState
import com.pranavplayer.app.core.media.ThumbnailManager
import com.pranavplayer.core.nativebridge.DspSettings
import com.pranavplayer.core.nativebridge.DownmixMode
import com.pranavplayer.core.nativebridge.EqPreset
import com.pranavplayer.core.nativebridge.RustMediaUtils
import com.pranavplayer.core.nativebridge.SubtitleCue
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

enum class CinemaPicturePreset(val label: String, val filter: ColorFilterState) {
    ORIGINAL("Original", ColorFilterState()),
    ULTRA_SHARP("Ultra Sharp", ColorFilterState(sharpness = 0.65f, clarity = 0.45f, contrast = 0.08f)),
    CINEMA_VIVID("Cinema Vivid", ColorFilterState(sharpness = 0.45f, clarity = 0.50f, contrast = 0.14f, saturation = 14f)),
    HDR_POP("HDR Pop", ColorFilterState(sharpness = 0.55f, clarity = 0.70f, brightness = 0.04f, contrast = 0.18f, saturation = 18f)),
    NIGHT_EYECARE("Night Eye-Care", ColorFilterState(sharpness = 0.25f, clarity = 0.20f, brightness = -0.06f, warmTint = 0.35f)),
}

@Immutable
data class ColorFilterState(
    val sharpness: Float = 0f,
    val clarity: Float = 0f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmTint: Float = 0f,
) {
    val isActive: Boolean
        get() = sharpness > 0.01f || clarity > 0.01f || brightness != 0f || contrast != 0f || saturation != 0f || warmTint > 0.01f
}

@Immutable
data class ExternalSubtitleTrack(
    val name: String,
    val uriString: String? = null,
    val format: String,
    val encoding: String,
    val rawBytes: ByteArray,
    val cues: List<SubtitleCue>,
)

@HiltViewModel
class VideoPlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playbackStateDao: PlaybackStateDao,
    private val watchLogDao: WatchLogDao,
    private val bookmarkDao: BookmarkDao,
    private val prefsRepo: UserPreferencesRepository,
    private val mediaInfoExtractor: MediaInfoExtractor,
    private val bluetoothAudioMonitor: BluetoothAudioMonitor,
    val sessionManager: SharedVideoSessionManager,
    private val thumbnailManager: ThumbnailManager,
) : ViewModel() {

    val loadedPreferences: StateFlow<UserPreferences?> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    private val _activePlayer = MutableStateFlow<ExoPlayer?>(null)
    val activePlayer: StateFlow<ExoPlayer?> = _activePlayer.asStateFlow()

    private val _resolvedDecoderMode = MutableStateFlow(DecoderMode.AUTO)
    val resolvedDecoderMode: StateFlow<DecoderMode> = _resolvedDecoderMode.asStateFlow()

    @OptIn(UnstableApi::class)
    fun acquirePlayerSession(
        meta: ActiveVideoSessionMeta,
        initialDsp: DspSettings,
        initialAudioDelayMs: Long,
        exactFrameSeek: Boolean,
        forceRecreate: Boolean,
    ): PlayerSessionResult {
        val res = sessionManager.acquireOrCreatePlayer(
            meta = meta,
            initialDsp = initialDsp,
            initialAudioDelayMs = initialAudioDelayMs,
            exactFrameSeek = exactFrameSeek,
            forceRecreate = forceRecreate,
        )
        _activePlayer.value = res.player
        _resolvedDecoderMode.value = res.resolvedDecoderMode
        return res
    }

    @OptIn(UnstableApi::class)
    fun clearActivePlayerForUnsupportedFormat() {
        sessionManager.forceReleaseAll()
        _activePlayer.value = null
    }

    @OptIn(UnstableApi::class)
    fun reconfigureAudioForDownmix(fallbackPosMs: Long): Long =
        sessionManager.reconfigureAudioPipelinePreservingPosition(fallbackPosMs)

    val isBluetoothConnected: StateFlow<Boolean> = bluetoothAudioMonitor.observeBluetoothAudioConnected()
        .stateIn(viewModelScope, SharingStarted.Eagerly, bluetoothAudioMonitor.isBluetoothOutputConnected())

    private val _subtitleMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val subtitleMessages: SharedFlow<String> = _subtitleMessages.asSharedFlow()

    private val _chapters = MutableStateFlow<List<ChapterMarker>>(emptyList())
    val chapters: StateFlow<List<ChapterMarker>> = _chapters.asStateFlow()

    private val _primaryExternalSub = MutableStateFlow<ExternalSubtitleTrack?>(null)
    val primaryExternalSub: StateFlow<ExternalSubtitleTrack?> = _primaryExternalSub.asStateFlow()

    private val _secondaryExternalSub = MutableStateFlow<ExternalSubtitleTrack?>(null)
    val secondaryExternalSub: StateFlow<ExternalSubtitleTrack?> = _secondaryExternalSub.asStateFlow()

    private val _scrubPreviewBitmap = MutableStateFlow<Bitmap?>(null)
    val scrubPreviewBitmap: StateFlow<Bitmap?> = _scrubPreviewBitmap.asStateFlow()

    private val _fileInfoState = MutableStateFlow(MediaInfoDialogState())
    val fileInfoState: StateFlow<MediaInfoDialogState> = _fileInfoState.asStateFlow()

    private var scrubJob: Job? = null
    private var lastRequestedScrubBucket: Long = -1L

    suspend fun loadSavedState(mediaKey: String): VideoPlaybackStateEntity? =
        if (mediaKey.isBlank()) null else playbackStateDao.getByKey(mediaKey)

    fun observeBookmarks(mediaKey: String): Flow<List<BookmarkEntity>> =
        bookmarkDao.observeForVideo(mediaKey)

    fun addBookmark(mediaKey: String, positionMs: Long, label: String) = viewModelScope.launch {
        bookmarkDao.insert(BookmarkEntity(mediaKey = mediaKey, positionMs = positionMs, label = label))
    }

    fun deleteBookmark(id: Long) = viewModelScope.launch { bookmarkDao.deleteById(id) }

    /**
     * Throttled async seekbar frame preview extractor (cancels previous request on fast scrub
     * so Adreno 619 / Snapdragon 6s Gen 3 never lags playback or spikes CPU).
     */
    fun requestSeekPreview(uri: Uri, targetMs: Long) {
        val bucket = targetMs / 1_000L
        if (bucket == lastRequestedScrubBucket && _scrubPreviewBitmap.value != null) return
        lastRequestedScrubBucket = bucket
        scrubJob?.cancel()
        scrubJob = viewModelScope.launch(Dispatchers.IO) {
            delay(85L)
            val bmp = thumbnailManager.extractSeekPreviewFrame(uri, targetMs)
            if (bmp != null) _scrubPreviewBitmap.value = bmp
        }
    }

    fun clearSeekPreview() {
        scrubJob?.cancel()
        lastRequestedScrubBucket = -1L
        _scrubPreviewBitmap.value = null
    }

    fun clearScrubPreviewCache() {
        clearSeekPreview()
        thumbnailManager.clearScrubPreviewCache()
    }

    suspend fun extractFrameForCapture(uri: Uri, timeMs: Long): Bitmap? =
        thumbnailManager.extractSeekPreviewFrame(uri, timeMs)

    suspend fun saveFrameAsVideoThumbnail(mediaKey: String, bitmap: Bitmap): Boolean {
        if (mediaKey.isBlank()) return false
        return thumbnailManager.saveCustomThumbnailBitmap(mediaKey, "VIDEO", bitmap).isSuccess
    }

    fun loadChaptersAndSubtitles(
        uri: Uri,
        absolutePath: String?,
        savedExternalSubUri: String?,
        savedSubDelayMs: Long,
        mediaKey: String = "",
    ) {
        viewModelScope.launch {
            _chapters.value = runCatching { mediaInfoExtractor.extractChapters(uri) }.getOrDefault(emptyList())
        }
        if (!savedExternalSubUri.isNullOrBlank()) {
            loadExternalSubtitleFromUri(
                uri = Uri.parse(savedExternalSubUri),
                isSecondary = false,
                delayMs = savedSubDelayMs,
                mediaKey = mediaKey,
            )
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            if (!absolutePath.isNullOrBlank()) {
                val videoFile = File(absolutePath)
                val matched = SubtitleFileMatcher.findSidecarInFilesystem(videoFile)
                if (matched != null) {
                    val bytes = runCatching { matched.readBytes() }.getOrNull() ?: return@launch
                    val parsed = runCatching { RustMediaUtils.parseSubtitle(bytes, matched.extension, savedSubDelayMs) }.getOrNull() ?: return@launch
                    val sortedCues = SubtitleCueLookup.sortedForLookup(parsed.cues)
                    val track = ExternalSubtitleTrack(matched.name, Uri.fromFile(matched).toString(), parsed.format, parsed.detectedEncoding, bytes, sortedCues)
                    _primaryExternalSub.value = track
                    sessionManager.updateExternalSubCues(sortedCues)
                    return@launch
                }
            }
            // Scoped Storage fallback: search user-granted SAF subtitle folders (no MANAGE_EXTERNAL_STORAGE required)
            val grantedTrees = preferences.value.subtitleFolderUris
            if (grantedTrees.isNotEmpty()) {
                val videoPathHint = absolutePath?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment.orEmpty()
                val safCands = SafFolderScanner.collectSubtitleCandidates(context, grantedTrees)
                if (safCands.isNotEmpty() && videoPathHint.isNotBlank()) {
                    val best = runCatching {
                        RustMediaUtils.matchLocalSubtitles(videoPathHint, safCands.map { it.syntheticPath })
                    }.getOrDefault(emptyList()).firstOrNull()
                    val doc = best?.let { m -> safCands.firstOrNull { it.syntheticPath == m.path } }
                    if (doc != null) {
                        val bytes = runCatching { context.contentResolver.openInputStream(doc.uri)?.use { it.readBytes() } }.getOrNull() ?: return@launch
                        val parsed = runCatching { RustMediaUtils.parseSubtitle(bytes, doc.extension, savedSubDelayMs) }.getOrNull() ?: return@launch
                        val track = ExternalSubtitleTrack(doc.name, doc.uri.toString(), parsed.format, parsed.detectedEncoding, bytes, parsed.cues)
                        _primaryExternalSub.value = track
                        sessionManager.updateExternalSubCues(parsed.cues)
                    }
                }
            }
        }
    }

    fun loadExternalSubtitleFromUri(
        uri: Uri,
        isSecondary: Boolean,
        delayMs: Long = 0L,
        srcFps: Double = 0.0,
        dstFps: Double = 0.0,
        mediaKey: String = "",
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes == null) {
                onSubtitleMissing(mediaKey, isSecondary)
                return@launch
            }
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "Subtitle"
            val ext = name.substringAfterLast('.', "")
            val parsed = runCatching { RustMediaUtils.parseSubtitle(bytes, ext, delayMs, srcFps, dstFps) }.getOrNull()
            if (parsed == null) {
                _subtitleMessages.tryEmit("Could not parse subtitle file")
                return@launch
            }
            val track = ExternalSubtitleTrack(name, uri.toString(), parsed.format, parsed.detectedEncoding, bytes, parsed.cues)
            if (isSecondary) {
                _secondaryExternalSub.value = track
            } else {
                _primaryExternalSub.value = track
                sessionManager.updateExternalSubCues(parsed.cues)
                if (mediaKey.isNotBlank()) {
                    val updated = runCatching { playbackStateDao.updateExternalSubtitleUri(mediaKey, uri.toString()) }.getOrDefault(0)
                    if (updated == 0) {
                        runCatching {
                            playbackStateDao.upsert(
                                VideoPlaybackStateEntity(
                                    mediaKey = mediaKey,
                                    uri = mediaKey,
                                    displayName = name,
                                    folderPath = "Local",
                                    durationMs = 0L,
                                    externalSubtitleUri = uri.toString(),
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun onSubtitleMissing(mediaKey: String, isSecondary: Boolean) {
        if (!isSecondary) {
            _primaryExternalSub.value = null
            sessionManager.updateExternalSubCues(emptyList())
            if (mediaKey.isNotBlank()) {
                runCatching { playbackStateDao.clearExternalSubtitleUri(mediaKey) }
            }
        } else {
            _secondaryExternalSub.value = null
        }
        _subtitleMessages.tryEmit("Saved subtitle file not found — cleared")
    }

    fun reapplySubtitleTiming(delayMs: Long, srcFps: Double, dstFps: Double) {
        viewModelScope.launch(Dispatchers.Default) {
            _primaryExternalSub.value?.let { cur ->
                val p = runCatching { RustMediaUtils.parseSubtitle(cur.rawBytes, cur.format, delayMs, srcFps, dstFps) }.getOrNull()
                if (p != null) {
                    _primaryExternalSub.value = cur.copy(cues = p.cues)
                    sessionManager.updateExternalSubCues(p.cues)
                }
            }
            _secondaryExternalSub.value?.let { cur ->
                val p = runCatching { RustMediaUtils.parseSubtitle(cur.rawBytes, cur.format, delayMs, srcFps, dstFps) }.getOrNull()
                if (p != null) {
                    _secondaryExternalSub.value = cur.copy(cues = p.cues)
                }
            }
        }
    }

    fun clearExternalSubtitle(isSecondary: Boolean, mediaKey: String = "") {
        if (isSecondary) _secondaryExternalSub.value = null
        else {
            _primaryExternalSub.value = null
            sessionManager.updateExternalSubCues(emptyList())
            if (mediaKey.isNotBlank()) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { playbackStateDao.clearExternalSubtitleUri(mediaKey) }
                }
            }
        }
    }

    fun persistProgressAndWatchLog(
        mediaKey: String,
        uri: String,
        rawTitle: String,
        isVaultItem: Boolean,
        positionMs: Long,
        durationMs: Long,
        audioDelayMs: Long,
        subtitleDelayMs: Long,
        aspectMode: AspectRatioMode,
        decoderMode: DecoderMode,
        audioTrackLang: String? = null,
        subtitleTrackLang: String? = null,
        playbackSpeed: Float = 1.0f,
        zoomScale: Float = 1.0f,
        folderPath: String = "",
        volumeName: String = "",
    ) {
        if (mediaKey.isBlank() || isVaultItem) return
        val safeDur = durationMs.coerceAtLeast(0L)
        val safePos = positionMs.coerceAtLeast(0L)
        val pct = if (safeDur > 0L) ((safePos * 100L) / safeDur).toInt().coerceIn(0, 100) else 0
        val isWatched = safeDur > 0L && pct >= 95
        val now = System.currentTimeMillis()
        val extSubUri = _primaryExternalSub.value?.uriString

        viewModelScope.launch(Dispatchers.IO) {
            val parsed = runCatching { RustMediaUtils.parseFilename(rawTitle) }.getOrNull()
            val cleanTitle = parsed?.cleanTitle?.takeIf { it.isNotBlank() } ?: rawTitle.substringBeforeLast('.')
            val displayTitle = parsed?.displayTitle?.takeIf { it.isNotBlank() } ?: cleanTitle

            val resolvedFolder = folderPath.ifBlank { "Local" }
            val updated = playbackStateDao.updateProgress(mediaKey, if (isWatched) 0L else safePos, safeDur, now, isWatched)
            if (updated == 0) {
                playbackStateDao.upsert(
                    VideoPlaybackStateEntity(
                        mediaKey = mediaKey,
                        uri = uri,
                        displayName = rawTitle,
                        cleanTitle = cleanTitle,
                        showName = parsed?.showName,
                        season = parsed?.season,
                        episode = parsed?.episode,
                        year = parsed?.year,
                        folderPath = resolvedFolder,
                        volumeName = volumeName,
                        durationMs = safeDur,
                        positionMs = if (isWatched) 0L else safePos,
                        lastPlayedAt = now,
                        isWatched = isWatched,
                        audioDelayMs = audioDelayMs,
                        subtitleDelayMs = subtitleDelayMs,
                        aspectRatioMode = aspectMode.name,
                        decoderMode = decoderMode.name,
                        audioTrackLang = audioTrackLang,
                        subtitleTrackLang = subtitleTrackLang,
                        externalSubtitleUri = extSubUri,
                        playbackSpeed = playbackSpeed,
                        zoomScale = zoomScale,
                    )
                )
            } else {
                playbackStateDao.updatePerVideoSettings(
                    mediaKey = mediaKey,
                    audioDelayMs = audioDelayMs,
                    subtitleDelayMs = subtitleDelayMs,
                    aspectMode = aspectMode.name,
                    decoderMode = decoderMode.name,
                    audioTrackLang = audioTrackLang,
                    subtitleTrackLang = subtitleTrackLang,
                    externalSubUri = extSubUri,
                    playbackSpeed = playbackSpeed,
                    zoomScale = zoomScale,
                )
                if (volumeName.isNotBlank()) {
                    playbackStateDao.updateVolumeAndFolder(mediaKey, volumeName, folderPath)
                }
            }

            if (safePos >= 10_000L || isWatched) {
                watchLogDao.upsert(
                    WatchLogEntity(
                        mediaKey = mediaKey,
                        uri = uri,
                        cleanTitle = cleanTitle,
                        displayTitle = displayTitle,
                        showName = parsed?.showName,
                        season = parsed?.season,
                        episode = parsed?.episode,
                        year = parsed?.year,
                        isSeries = parsed?.showName != null || parsed?.season != null || parsed?.episode != null,
                        durationMs = safeDur,
                        positionMs = safePos,
                        completionPercent = if (isWatched) 100 else pct,
                        isCompleted = isWatched,
                        watchedAt = now,
                    )
                )
            }
        }
    }

    fun saveDspSettings(preset: EqPreset, bands: List<Float>, bassDb: Float, night: Boolean, downmix: DownmixMode) {
        viewModelScope.launch { prefsRepo.setDsp(preset, bands, bassDb, night, downmix) }
    }

    fun saveSubtitleAppearance(style: SubtitleAppearance) {
        viewModelScope.launch { prefsRepo.setSubtitleAppearance(style) }
    }

    fun saveSeriesPlaybackPref(
        showName: String?,
        audioLang: String? = null,
        subtitleLang: String? = null,
        playbackSpeed: Float? = null,
        aspectRatioMode: String? = null,
        introEndMs: Long? = null,
        clearIntroEnd: Boolean = false,
    ) {
        if (showName.isNullOrBlank()) return
        viewModelScope.launch {
            prefsRepo.setSeriesLanguagePref(
                showName = showName,
                audioLang = audioLang,
                subtitleLang = subtitleLang,
                playbackSpeed = playbackSpeed,
                aspectRatioMode = aspectRatioMode,
                introEndMs = introEndMs,
                clearIntroEnd = clearIntroEnd,
            )
        }
    }

    fun recordVideoPlayStarted(
        mediaKey: String,
        isVaultItem: Boolean,
        uri: String = "",
        rawTitle: String = "",
        folderPath: String = "",
        volumeName: String = "",
        durationMs: Long = 0L,
        sizeBytes: Long = 0L,
        width: Int = 0,
        height: Int = 0,
    ) {
        if (mediaKey.isBlank() || isVaultItem) return
        viewModelScope.launch(Dispatchers.IO) {
            val updated = playbackStateDao.incrementPlayCount(mediaKey)
            if (updated == 0) {
                val parsed = runCatching { RustMediaUtils.parseFilename(rawTitle) }.getOrNull()
                val cleanTitle = parsed?.cleanTitle?.takeIf { it.isNotBlank() } ?: rawTitle.substringBeforeLast('.')
                playbackStateDao.upsert(
                    VideoPlaybackStateEntity(
                        mediaKey = mediaKey,
                        uri = uri.ifBlank { mediaKey },
                        displayName = rawTitle.ifBlank { cleanTitle },
                        cleanTitle = cleanTitle,
                        showName = parsed?.showName,
                        season = parsed?.season,
                        episode = parsed?.episode,
                        year = parsed?.year,
                        folderPath = folderPath.ifBlank { "Local" },
                        volumeName = volumeName,
                        durationMs = durationMs.coerceAtLeast(0L),
                        sizeBytes = sizeBytes.coerceAtLeast(0L),
                        width = width,
                        height = height,
                        playCount = 1,
                    )
                )
            }
        }
    }

    fun grantSubtitleFolder(treeUri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        prefsRepo.addSubtitleFolderUri(treeUri.toString())
        _subtitleMessages.tryEmit("Subtitles folder granted: ${SafFolderScanner.friendlyFolderLabel(context, treeUri.toString())}")
    }

    fun autoMatchLocalSubtitles(absolutePath: String?, rawFileName: String, delayMs: Long, onResult: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val videoPathHint = absolutePath?.takeIf { it.isNotBlank() } ?: rawFileName
            val safCands = SafFolderScanner.collectSubtitleCandidates(context, preferences.value.subtitleFolderUris)
            val safBySynth = safCands.associateBy { it.syntheticPath }

            val localCandidates = if (!absolutePath.isNullOrBlank()) {
                val videoFile = File(absolutePath)
                val parent = videoFile.parentFile
                val stem = videoFile.nameWithoutExtension
                val dirs = listOfNotNull(
                    parent,
                    parent?.let { File(it, "Subs") },
                    parent?.let { File(it, "Subtitles") },
                    parent?.let { File(File(it, "Subs"), stem) },
                    parent?.let { File(File(it, "Subtitles"), stem) },
                ).filter { it.exists() && it.isDirectory && it.canRead() }
                dirs.flatMap { dir ->
                    dir.listFiles()?.filter { it.isFile && it.canRead() && SafFolderScanner.isSubtitleFilename(it.name) }?.map { it.absolutePath }.orEmpty()
                }
            } else emptyList()

            val allCandidatePaths = (localCandidates + safCands.map { it.syntheticPath }).distinct()
            if (allCandidatePaths.isEmpty()) {
                val msg = if (preferences.value.subtitleFolderUris.isEmpty()) {
                    "Grant a Subtitles folder to auto-match local .srt/.ass files"
                } else {
                    "No subtitle files found in granted folders"
                }
                kotlinx.coroutines.withContext(Dispatchers.Main) { onResult(msg) }
                return@launch
            }
            val best = runCatching { RustMediaUtils.matchLocalSubtitles(videoPathHint, allCandidatePaths) }.getOrDefault(emptyList()).firstOrNull()
            if (best == null) {
                kotlinx.coroutines.withContext(Dispatchers.Main) { onResult("No matching subtitle found") }
                return@launch
            }
            val safDoc = safBySynth[best.path]
            val (name, uriStr, ext, bytes) = if (safDoc != null) {
                val b = runCatching { context.contentResolver.openInputStream(safDoc.uri)?.use { it.readBytes() } }.getOrNull()
                listOf(safDoc.name, safDoc.uri.toString(), safDoc.extension, b)
            } else {
                val file = File(best.path)
                val b = runCatching { file.readBytes() }.getOrNull()
                listOf(file.name, Uri.fromFile(file).toString(), file.extension, b)
            }
            val rawBytes = bytes as? ByteArray
            val parsed = rawBytes?.let { runCatching { RustMediaUtils.parseSubtitle(it, ext as String, delayMs) }.getOrNull() }
            if (rawBytes != null && parsed != null) {
                _primaryExternalSub.value = ExternalSubtitleTrack(name as String, uriStr as String, parsed.format, parsed.detectedEncoding, rawBytes, parsed.cues)
                sessionManager.updateExternalSubCues(parsed.cues)
                kotlinx.coroutines.withContext(Dispatchers.Main) { onResult("Matched: $name") }
            } else {
                kotlinx.coroutines.withContext(Dispatchers.Main) { onResult("Could not load matched subtitle") }
            }
        }
    }

    fun loadFileInfo(
        uri: Uri,
        rawFileName: String,
        filePath: String,
        sizeBytes: Long,
        durationMs: Long,
        width: Int,
        height: Int,
        mimeType: String,
        videoCodecBadge: String?,
        bitDepth: Int?,
    ) = viewModelScope.launch {
        _fileInfoState.value = MediaInfoDialogState(isLoading = true, info = null)
        val info = mediaInfoExtractor.extractFromUri(
            uri = uri,
            displayName = rawFileName.ifBlank { uri.lastPathSegment ?: "Video" },
            filePath = filePath.ifBlank { uri.toString() },
            sizeBytes = sizeBytes,
            durationMs = durationMs,
            width = width,
            height = height,
            mimeType = mimeType.ifBlank { "video/*" },
            bitDepth = bitDepth,
            videoCodecBadge = videoCodecBadge,
        )
        _fileInfoState.value = MediaInfoDialogState(isLoading = false, info = info)
    }

    fun clearFileInfo() {
        _fileInfoState.value = MediaInfoDialogState()
    }

    fun saveBluetoothDelay(delayMs: Long) {
        viewModelScope.launch { prefsRepo.setBluetoothDelayMs(delayMs) }
    }

    fun markGestureGuideShown() {
        viewModelScope.launch { prefsRepo.setPlayerGestureGuideShown(true) }
    }
}
