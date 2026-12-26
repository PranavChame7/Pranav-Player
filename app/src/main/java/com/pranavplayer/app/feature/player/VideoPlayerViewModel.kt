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
import com.pranavplayer.app.core.datastore.VideoPlaybackEngine
import com.pranavplayer.app.core.datastore.SubtitleAppearance
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.core.media.BluetoothAudioMonitor
import com.pranavplayer.app.core.media.ChapterMarker
import com.pranavplayer.app.core.media.MediaInfoExtractor
import com.pranavplayer.app.core.media.SharedVideoSessionManager
import com.pranavplayer.app.core.media.VlcNativeSessionManager
import com.pranavplayer.app.core.media.ThumbnailManager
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
    val vlcSessionManager: VlcNativeSessionManager,
    private val thumbnailManager: ThumbnailManager,
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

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
        if (!absolutePath.isNullOrBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                val videoFile = File(absolutePath)
                val stem = videoFile.nameWithoutExtension
                val parent = videoFile.parentFile ?: return@launch
                val matched = listOf("srt", "ass", "ssa", "vtt").firstNotNullOfOrNull { ext ->
                    File(parent, "$stem.$ext").takeIf { it.exists() && it.canRead() }
                }
                if (matched != null) {
                    val bytes = runCatching { matched.readBytes() }.getOrNull() ?: return@launch
                    val parsed = runCatching { RustMediaUtils.parseSubtitle(bytes, matched.extension, savedSubDelayMs) }.getOrNull() ?: return@launch
                    val track = ExternalSubtitleTrack(matched.name, Uri.fromFile(matched).toString(), parsed.format, parsed.detectedEncoding, bytes, parsed.cues)
                    _primaryExternalSub.value = track
                    sessionManager.updateExternalSubCues(parsed.cues)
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

    fun clearExternalSubtitle(isSecondary: Boolean) {
        if (isSecondary) _secondaryExternalSub.value = null
        else {
            _primaryExternalSub.value = null
            sessionManager.updateExternalSubCues(emptyList())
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
                        folderPath = "Local",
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

    fun saveSeriesLanguagePref(showName: String?, audioLang: String?, subtitleLang: String?) {
        if (showName.isNullOrBlank()) return
        viewModelScope.launch { prefsRepo.setSeriesLanguagePref(showName, audioLang, subtitleLang) }
    }

    fun autoMatchLocalSubtitles(absolutePath: String?, delayMs: Long, onResult: (String) -> Unit) {
        if (absolutePath.isNullOrBlank()) {
            onResult("No local path available for auto-matching")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val videoFile = File(absolutePath)
            val parent = videoFile.parentFile
            val subExts = setOf("srt", "ass", "ssa", "vtt", "sub")
            val dirs = listOfNotNull(
                parent,
                parent?.let { File(it, "Subs") },
                parent?.let { File(it, "Subtitles") },
                android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),
            ).filter { it.exists() && it.isDirectory }
            val candidates = dirs.flatMap { dir ->
                dir.listFiles()?.filter { it.isFile && it.extension.lowercase() in subExts }?.map { it.absolutePath }.orEmpty()
            }.distinct()
            if (candidates.isEmpty()) {
                kotlinx.coroutines.withContext(Dispatchers.Main) { onResult("No local subtitle files found nearby") }
                return@launch
            }
            val best = runCatching { RustMediaUtils.matchLocalSubtitles(absolutePath, candidates) }.getOrDefault(emptyList()).firstOrNull()
            if (best == null) {
                kotlinx.coroutines.withContext(Dispatchers.Main) { onResult("No matching subtitle found") }
                return@launch
            }
            val file = File(best.path)
            val bytes = runCatching { file.readBytes() }.getOrNull()
            val parsed = bytes?.let { runCatching { RustMediaUtils.parseSubtitle(it, file.extension, delayMs) }.getOrNull() }
            if (bytes != null && parsed != null) {
                _primaryExternalSub.value = ExternalSubtitleTrack(file.name, Uri.fromFile(file).toString(), parsed.format, parsed.detectedEncoding, bytes, parsed.cues)
                sessionManager.updateExternalSubCues(parsed.cues)
                kotlinx.coroutines.withContext(Dispatchers.Main) { onResult("Matched: ${file.name}") }
            } else {
                kotlinx.coroutines.withContext(Dispatchers.Main) { onResult("Could not load matched subtitle") }
            }
        }
    }

    fun saveVideoPlaybackEngine(engine: VideoPlaybackEngine) {
        viewModelScope.launch { prefsRepo.setVideoPlaybackEngine(engine) }
    }

    fun saveBluetoothDelay(delayMs: Long) {
        viewModelScope.launch { prefsRepo.setBluetoothDelayMs(delayMs) }
    }
}
