package com.pranavplayer.app.feature.library

import android.content.IntentSender
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.pranavplayer.app.core.database.BookmarkDao
import com.pranavplayer.app.core.database.HiddenFolderDao
import com.pranavplayer.app.core.database.VaultItemEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import com.pranavplayer.app.core.database.HiddenFolderEntity
import com.pranavplayer.app.core.database.PlaybackStateDao
import com.pranavplayer.app.core.database.PlaylistDao
import com.pranavplayer.app.core.database.PlaylistEntity
import com.pranavplayer.app.core.database.PlaylistItemEntity
import com.pranavplayer.app.core.database.PlaylistWithCount
import com.pranavplayer.app.core.database.RecentSearchEntity
import com.pranavplayer.app.core.database.SearchHistoryDao
import com.pranavplayer.app.core.database.VideoPlaybackStateEntity
import com.pranavplayer.app.core.database.WatchLogDao
import com.pranavplayer.app.core.database.WatchLogEntity
import com.pranavplayer.app.core.datastore.FolderSortField
import com.pranavplayer.app.core.datastore.FolderViewMode
import com.pranavplayer.app.core.datastore.SortDirection
import com.pranavplayer.app.core.datastore.SortSpec
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.core.datastore.VideoFilter
import com.pranavplayer.app.core.datastore.VideoLayoutMode
import com.pranavplayer.app.core.datastore.VideoSortField
import com.pranavplayer.app.core.media.CleanerDuplicateGroup
import com.pranavplayer.app.core.media.DetailedMediaInfo
import com.pranavplayer.app.core.media.DirectoryTreeNode
import com.pranavplayer.app.core.media.DownloadedLibraryHelper
import com.pranavplayer.core.nativebridge.RustMediaUtils
import java.io.FileInputStream
import com.pranavplayer.app.core.media.FolderItem
import com.pranavplayer.app.core.media.MediaInfoExtractor
import com.pranavplayer.app.core.media.MediaStoreRepository
import com.pranavplayer.app.core.media.ScopedStorageActionResult
import com.pranavplayer.app.core.media.StealthVaultManager
import com.pranavplayer.app.core.media.VaultTransferProgress
import com.pranavplayer.app.core.media.ThumbnailManager
import kotlinx.coroutines.flow.flowOn
import kotlin.math.abs
import com.pranavplayer.app.core.media.SeriesGroup
import com.pranavplayer.app.core.media.VideoItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class MediaInfoDialogState(
    val isLoading: Boolean = false,
    val info: DetailedMediaInfo? = null,
)

/**
 * Pure JVM-testable MediaStore pruning guard (Phase 1, 3.3):
 * - Prunes only MediaStore rows whose real volumeName is known AND currently mounted.
 * - Never prunes unmounted SD/USB volumes or legacy `"Local"` / blank-volume rows until their volume is known.
 */
data class MovedVideoRelocation(
    val oldRow: VideoPlaybackStateEntity,
    val newVideo: VideoItem,
)

object MediaStorePruner {
    fun selectKeysToPrune(
        storedRows: List<VideoPlaybackStateEntity>,
        presentKeys: Set<String>,
        mountedVolumes: Set<String>,
    ): List<String> = storedRows.mapNotNull { row ->
        if (!row.uri.startsWith("content://media/")) return@mapNotNull null
        if (row.mediaKey in presentKeys) return@mapNotNull null
        if (row.volumeName.isBlank() || row.folderPath == "Local") return@mapNotNull null
        if (row.volumeName !in mountedVolumes) return@mapNotNull null
        row.mediaKey
    }

    fun findMovedFileRelocations(
        missingRows: List<VideoPlaybackStateEntity>,
        presentVideos: List<VideoItem>,
        existingStoredKeys: Set<String>,
    ): List<MovedVideoRelocation> {
        if (missingRows.isEmpty() || presentVideos.isEmpty()) return emptyList()
        val claimedNewKeys = HashSet<String>()
        val relocations = mutableListOf<MovedVideoRelocation>()
        for (row in missingRows) {
            if (row.displayName.isBlank() || row.sizeBytes <= 0L || row.durationMs <= 0L) continue
            val matches = presentVideos.filter { v ->
                v.mediaKey !in existingStoredKeys &&
                    v.mediaKey !in claimedNewKeys &&
                    v.displayName.equals(row.displayName, ignoreCase = true) &&
                    v.sizeBytes == row.sizeBytes &&
                    abs(v.durationMs - row.durationMs) <= 1_500L
            }
            if (matches.size == 1) {
                val target = matches.first()
                claimedNewKeys.add(target.mediaKey)
                relocations.add(MovedVideoRelocation(oldRow = row, newVideo = target))
            }
        }
        return relocations
    }
}

sealed interface LibraryEvent {
    data class Snackbar(val message: String) : LibraryEvent
    data class LaunchIntentSender(
        val intentSender: IntentSender,
        val pendingRenameUri: Uri? = null,
        val pendingRenameName: String? = null,
        val pendingMoveToMoviesUri: Uri? = null,
        val pendingMoveToMoviesKey: String? = null,
    ) : LibraryEvent
    data class ShareVideos(val uris: List<Uri>) : LibraryEvent
}

@Immutable
data class LibraryUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val hasPermission: Boolean = false,
    val isPartialVideoAccess: Boolean = false,
    val preferences: UserPreferences = UserPreferences(),
    val continueWatching: List<VideoItem> = emptyList(),
    val newDownloads: List<VideoItem> = emptyList(),
    val lastPlayedVideo: VideoItem? = null,
    val folders: List<FolderItem> = emptyList(),
    val directoryTree: DirectoryTreeNode = DirectoryTreeNode("", "Storage", emptyList(), emptyList(), 0, 0L, 0, emptyList()),
    val allVideos: List<VideoItem> = emptyList(),
    val filteredVideos: List<VideoItem> = emptyList(),
    val webSeries: List<SeriesGroup> = emptyList(),
    val standaloneMovies: List<VideoItem> = emptyList(),
    val watchLog: List<WatchLogEntity> = emptyList(),
    val playlists: List<PlaylistWithCount> = emptyList(),
    val searchQuery: String = "",
    val recentSearches: List<String> = emptyList(),
    val selectedMediaKeys: Set<String> = emptySet(),
) {
    val isSelectionMode: Boolean get() = selectedMediaKeys.isNotEmpty()

    fun videosInFolder(folderPath: String): List<VideoItem> {
        val sort = preferences.sortForFolder(folderPath)
        return LibrarySorter.applyFilterAndSort(allVideos.filter { it.folderPath == folderPath }, preferences.activeFilter, sort)
    }

    fun seriesByName(showName: String): SeriesGroup? =
        webSeries.firstOrNull { it.showName.equals(showName, ignoreCase = true) }

    /** Phase 2 (#5): Only series episodes have auto-play sibling queues; standalone movies never auto-queue unrelated movies. */
    fun orderedSiblingsFor(mediaKey: String): List<VideoItem> {
        val current = allVideos.firstOrNull { it.mediaKey == mediaKey } ?: return emptyList()
        if (current.isSeriesEpisode) {
            val grp = seriesByName(current.showName ?: current.cleanTitle)
            if (grp != null) return grp.episodes
        }
        return emptyList()
    }

    fun nextVideoAfter(mediaKey: String): VideoItem? {
        val siblings = orderedSiblingsFor(mediaKey)
        val idx = siblings.indexOfFirst { it.mediaKey == mediaKey }
        return if (idx in 0 until siblings.lastIndex) siblings[idx + 1] else null
    }
}

object LibrarySorter {
    fun applyFilterAndSort(videos: List<VideoItem>, filter: VideoFilter, sort: SortSpec, query: String = ""): List<VideoItem> {
        val filtered = videos.filter { v ->
            val okFilter = when (filter) {
                VideoFilter.ALL -> true
                VideoFilter.UNWATCHED -> !v.isWatched
                VideoFilter.IN_PROGRESS -> v.isInProgress
                VideoFilter.UHD_HD -> v.isHdOr4k
                VideoFilter.HDR -> v.isHdr
                VideoFilter.MOVIES -> v.isMovieLength
            }
            if (!okFilter) return@filter false
            if (query.isBlank()) return@filter true
            val q = query.trim()
            v.cleanTitle.contains(q, true) || v.cinemaTitle.contains(q, true) || v.displayName.contains(q, true) ||
                v.folderName.contains(q, true) || (v.showName?.contains(q, true) == true) || (v.year?.toString()?.contains(q) == true)
        }
        val cmp: Comparator<VideoItem> = when (sort.field) {
            VideoSortField.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.cleanTitle }
            VideoSortField.DATE_ADDED -> compareBy { it.dateAddedSec }
            VideoSortField.DATE_MODIFIED -> compareBy { it.dateModifiedSec }
            VideoSortField.SIZE -> compareBy { it.sizeBytes }
            VideoSortField.DURATION -> compareBy { it.durationMs }
            VideoSortField.RESOLUTION -> compareBy<VideoItem> { it.resolutionSortScore }.thenBy { it.height }
            VideoSortField.PROGRESS -> compareBy { it.progressFraction }
        }
        return if (sort.direction == SortDirection.ASC) filtered.sortedWith(cmp) else filtered.sortedWith(cmp.reversed())
    }

    fun sortFolders(folders: List<FolderItem>, field: FolderSortField, dir: SortDirection): List<FolderItem> {
        val cmp: Comparator<FolderItem> = when (field) {
            FolderSortField.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            FolderSortField.VIDEO_COUNT -> compareBy { it.videoCount }
            FolderSortField.TOTAL_SIZE -> compareBy { it.totalSizeBytes }
            FolderSortField.LATEST_MODIFIED -> compareBy { it.latestModifiedSec }
        }
        return if (dir == SortDirection.ASC) folders.sortedWith(cmp) else folders.sortedWith(cmp.reversed())
    }

    fun buildDirectoryTree(videos: List<VideoItem>): DirectoryTreeNode {
        class Node(val path: String, val name: String) {
            val children = linkedMapOf<String, Node>()
            val direct = mutableListOf<VideoItem>()
        }
        val root = Node("", "Internal Storage")
        for (v in videos) {
            val segs = v.folderPath.split('/').filter { it.isNotBlank() && it != "Root" }
            var cur = root
            var acc = ""
            for (s in segs) {
                acc = if (acc.isEmpty()) s else "$acc/$s"
                cur = cur.children.getOrPut(s) { Node(acc, s) }
            }
            cur.direct.add(v)
        }
        fun freeze(n: Node): DirectoryTreeNode {
            val subs = n.children.values.map(::freeze).sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            val direct = n.direct.sortedByDescending { it.dateModifiedSec }
            val previews = buildList {
                direct.forEach { if (size < 4) add(it.uri) }
                subs.forEach { c -> c.previewUris.forEach { if (size < 4) add(it) } }
            }
            return DirectoryTreeNode(
                path = n.path,
                name = n.name,
                subFolders = subs,
                directVideos = direct,
                totalVideoCount = direct.size + subs.sumOf { it.totalVideoCount },
                totalSizeBytes = direct.sumOf { it.sizeBytes } + subs.sumOf { it.totalSizeBytes },
                unwatchedCount = direct.count { !it.isWatched } + subs.sumOf { it.unwatchedCount },
                previewUris = previews,
            )
        }
        return freeze(root)
    }

    /**
     * Groups Web Series episodes cleanly by normalized show name, ordering episodes by (season, episode),
     * computing watched progress, and selecting the best 1-tap resume episode.
     */
    fun groupWebSeries(videos: List<VideoItem>): List<SeriesGroup> {
        val seriesVideos = videos.filter { it.isSeriesEpisode }
        return seriesVideos
            .groupBy { (it.showName ?: it.cleanTitle).trim().lowercase() }
            .values
            .mapNotNull { rawEps ->
                val sorted = rawEps.sortedWith(
                    compareBy<VideoItem>({ it.season ?: 1 }, { it.episode ?: Int.MAX_VALUE }, { it.displayName.lowercase() })
                )
                val displayShow = sorted.firstNotNullOfOrNull { it.showName?.takeIf(String::isNotBlank) }
                    ?: sorted.firstOrNull()?.cleanTitle.orEmpty()
                val seasons = sorted.map { it.season ?: 1 }.distinct().sorted()
                val watchedCount = sorted.count { it.isWatched }
                val resumeEp = sorted.filter { it.isInProgress }.maxByOrNull { it.lastPlayedAt }
                    ?: sorted.firstOrNull { !it.isWatched }
                    ?: sorted.firstOrNull() ?: return@mapNotNull null
                SeriesGroup(
                    showName = displayShow,
                    episodes = sorted,
                    seasons = seasons,
                    watchedCount = watchedCount,
                    resumeEpisode = resumeEp,
                    posterUri = resumeEp.uri,
                    customThumbnailPath = resumeEp.customThumbnailPath,
                )
            }
            .sortedWith(compareByDescending<SeriesGroup> { g -> g.episodes.maxOfOrNull { it.lastPlayedAt } ?: 0L }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.showName })
    }
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val mediaStoreRepository: MediaStoreRepository,
    private val bookmarkDao: BookmarkDao,
    private val playbackStateDao: PlaybackStateDao,
    private val watchLogDao: WatchLogDao,
    private val hiddenFolderDao: HiddenFolderDao,
    private val playlistDao: PlaylistDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val prefsRepo: UserPreferencesRepository,
    private val mediaInfoExtractor: MediaInfoExtractor,
    private val stealthVaultManager: StealthVaultManager,
    private val thumbnailManager: ThumbnailManager,
) : ViewModel() {

    private val hasPermissionFlow = MutableStateFlow(false)
    private val isPartialVideoAccessFlow = MutableStateFlow(false)
    private val refreshTrigger = MutableStateFlow(0L)
    private val isRefreshingFlow = MutableStateFlow(false)
    private val searchQueryFlow = MutableStateFlow("")
    private val selectedKeysFlow = MutableStateFlow<Set<String>>(emptySet())

    val vaultTransferProgress: StateFlow<VaultTransferProgress> = stealthVaultManager.transferProgress

    private val _mediaInfoState = MutableStateFlow(MediaInfoDialogState())
    val mediaInfoState: StateFlow<MediaInfoDialogState> = _mediaInfoState.asStateFlow()

    private val _duplicateGroups = MutableStateFlow<List<CleanerDuplicateGroup>>(emptyList())
    val duplicateGroups: StateFlow<List<CleanerDuplicateGroup>> = _duplicateGroups.asStateFlow()

    private val _isScanningDuplicates = MutableStateFlow(false)
    val isScanningDuplicates: StateFlow<Boolean> = _isScanningDuplicates.asStateFlow()

    private val _events = MutableSharedFlow<LibraryEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<LibraryEvent> = _events.asSharedFlow()

    // Phase 2 (#10 & #11): Always observe MediaStore even while music plays, debounced to 1s
    private val rawVideosFlow: StateFlow<List<VideoItem>?> = combine(
        hasPermissionFlow,
        refreshTrigger,
    ) { g, _ -> g }
        .flatMapLatest { granted ->
            if (!granted) flowOf(null)
            else mediaStoreRepository.observeVideoChanges().debounce(1_000L).mapLatest {
                val list = mediaStoreRepository.queryAllVideos()
                if (list.isNotEmpty() && hasFullVideoAccess()) {
                    runCatching {
                        val byKey = list.associateBy { it.mediaKey }
                        val allStored = playbackStateDao.getAllOnce()
                        val storedByKey = allStored.associateBy { it.mediaKey }
                        allStored.forEach { row ->
                            val live = byKey[row.mediaKey] ?: return@forEach
                            if (row.volumeName.isBlank() || row.folderPath == "Local") {
                                playbackStateDao.updateVolumeAndFolder(row.mediaKey, live.volumeName, live.folderPath)
                            }
                        }
                        val mountedVolumes: Set<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            runCatching { MediaStore.getExternalVolumeNames(appContext) }.getOrDefault(setOf(MediaStore.VOLUME_EXTERNAL_PRIMARY))
                        } else {
                            setOf("external_primary")
                        }
                        val missingKeys = MediaStorePruner.selectKeysToPrune(
                            storedRows = allStored,
                            presentKeys = byKey.keys,
                            mountedVolumes = mountedVolumes,
                        )
                        // Phase 2 (#19): Match moved files by (displayName + sizeBytes + durationMs) before pruning
                        val missingRows = missingKeys.mapNotNull { storedByKey[it] }
                        val relocations = MediaStorePruner.findMovedFileRelocations(
                            missingRows = missingRows,
                            presentVideos = list,
                            existingStoredKeys = storedByKey.keys,
                        )
                        val relocatedOldKeys = HashSet<String>()
                        for (reloc in relocations) {
                            val old = reloc.oldRow
                            val nv = reloc.newVideo
                            playbackStateDao.upsert(
                                old.copy(
                                    mediaKey = nv.mediaKey,
                                    uri = nv.uri.toString(),
                                    folderPath = nv.folderPath,
                                    volumeName = nv.volumeName,
                                    sizeBytes = nv.sizeBytes,
                                    durationMs = nv.durationMs.takeIf { it > 0L } ?: old.durationMs,
                                )
                            )
                            bookmarkDao.rekeyMediaKey(old.mediaKey, nv.mediaKey)
                            playlistDao.rekeyMediaKey(old.mediaKey, nv.mediaKey, nv.uri.toString())
                            watchLogDao.getByKey(old.mediaKey)?.let { wl ->
                                watchLogDao.upsert(wl.copy(mediaKey = nv.mediaKey, uri = nv.uri.toString()))
                                watchLogDao.deleteByKey(old.mediaKey)
                            }
                            relocatedOldKeys.add(old.mediaKey)
                        }
                        val keysToDelete = (missingKeys + relocatedOldKeys).distinct()
                        keysToDelete.chunked(900).forEach { batch ->
                            playbackStateDao.deleteByKeys(batch)
                        }
                    }
                }
                isRefreshingFlow.value = false
                list
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(15_000L), null)

    private var cachedTreeSignature: Long = Long.MIN_VALUE
    private var cachedDirectoryTree: DirectoryTreeNode = DirectoryTreeNode("", "Storage", emptyList(), emptyList(), 0, 0L, 0, emptyList())

    private val mergedCore = combine(
        rawVideosFlow,
        playbackStateDao.observeAll(),
        hiddenFolderDao.observeByType("VIDEO"),
        prefsRepo.preferencesFlow,
        thumbnailManager.observeCustomThumbnailMap(),
    ) { rawVideos, states, hidden, prefs, customThumbs ->
        val stateMap = states.associateBy { it.mediaKey }
        val hiddenSet = hidden.map { it.folderPath }.toSet()
        val visible = rawVideos.orEmpty().map { v ->
            val st = stateMap[v.mediaKey]
            val customThumb = customThumbs[v.mediaKey]
            if (st != null) v.copy(
                positionMs = st.positionMs,
                lastPlayedAt = st.lastPlayedAt,
                isWatched = st.isWatched,
                isFavorite = st.isFavorite,
                dismissedFromContinueWatching = st.dismissedFromContinueWatching,
                customThumbnailPath = customThumb,
                playCount = st.playCount,
                customTitle = st.customTitle,
                externalSubtitleUri = st.externalSubtitleUri,
            ) else v.copy(customThumbnailPath = customThumb)
        }.filterNot { it.folderPath in hiddenSet }
        QuadCore(rawVideos == null, visible, prefs, customThumbs)
    }.flowOn(Dispatchers.Default)

    private data class QuadCore(
        val loading: Boolean,
        val visible: List<VideoItem>,
        val prefs: UserPreferences,
        val customThumbs: Map<String, String>,
    )

    private data class UiFlags(
        val hasPerm: Boolean,
        val isPartial: Boolean,
        val isRefreshing: Boolean,
        val selectedKeys: Set<String>,
    )

    val uiState: StateFlow<LibraryUiState> = combine(
        mergedCore,
        watchLogDao.observeAll(),
        playlistDao.observePlaylistsByType("VIDEO"),
        combine(searchQueryFlow, searchHistoryDao.observeRecent()) { q, r -> q to r },
        combine(hasPermissionFlow, isPartialVideoAccessFlow, isRefreshingFlow, selectedKeysFlow) { p, partial, r, s ->
            UiFlags(p, partial, r, s)
        },
    ) { core, watchLog, playlists, searchPair, flags ->
        val (loadingRaw, visible, prefs, customThumbs) = core
        val (query, recent) = searchPair

        val continueWatching = visible
            .filter { it.isInProgress && !it.dismissedFromContinueWatching && it.lastPlayedAt > 0L }
            .sortedByDescending { it.lastPlayedAt }
            .take(15)
        val lastPlayed = continueWatching.firstOrNull() ?: visible.filter { it.lastPlayedAt > 0L }.maxByOrNull { it.lastPlayedAt }

        val folders = visible.groupBy { it.folderPath }.map { (path, items) ->
            val newest = items.sortedByDescending { it.dateModifiedSec }
            FolderItem(
                bucketId = newest.first().bucketId,
                name = newest.first().folderName,
                path = path,
                relativePath = path,
                videoCount = items.size,
                totalSizeBytes = items.sumOf { it.sizeBytes },
                latestModifiedSec = items.maxOf { it.dateModifiedSec },
                unwatchedCount = items.count { !it.isWatched },
                previewUris = newest.take(4).map { it.uri },
                customThumbnailPath = customThumbs["folder:$path"],
            )
        }.let { LibrarySorter.sortFolders(it, prefs.folderSortField, prefs.folderSortDirection) }

        var treeSig = visible.size.toLong()
        for (v in visible) {
            treeSig = treeSig * 31L + v.mediaKey.hashCode() + (if (v.isWatched) 1L else 0L) + v.folderPath.hashCode()
        }
        val directoryTree = if (treeSig == cachedTreeSignature) {
            cachedDirectoryTree
        } else {
            LibrarySorter.buildDirectoryTree(visible).also {
                cachedTreeSignature = treeSig
                cachedDirectoryTree = it
            }
        }

        LibraryUiState(
            isLoading = flags.hasPerm && loadingRaw,
            isRefreshing = flags.isRefreshing,
            hasPermission = flags.hasPerm,
            isPartialVideoAccess = flags.isPartial,
            preferences = prefs,
            continueWatching = continueWatching,
            newDownloads = DownloadedLibraryHelper.selectNewDownloads(visible),
            lastPlayedVideo = lastPlayed,
            folders = folders,
            directoryTree = directoryTree,
            allVideos = visible,
            filteredVideos = LibrarySorter.applyFilterAndSort(visible, prefs.activeFilter, prefs.videoSort, query),
            webSeries = LibrarySorter.groupWebSeries(visible),
            standaloneMovies = visible.filterNot { it.isSeriesEpisode },
            watchLog = watchLog,
            playlists = playlists,
            searchQuery = query,
            recentSearches = recent.map { it.query },
            selectedMediaKeys = flags.selectedKeys.intersect(visible.map { it.mediaKey }.toSet()),
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(15_000L), LibraryUiState())

    fun onPermissionChanged(granted: Boolean, isPartial: Boolean = false) {
        val changed = hasPermissionFlow.value != granted || isPartialVideoAccessFlow.value != isPartial
        hasPermissionFlow.value = granted
        isPartialVideoAccessFlow.value = isPartial
        if (changed && granted) refresh()
    }

    suspend fun resolveExternalVideoMatch(uri: String, displayName: String, sizeBytes: Long): VideoItem? {
        uiState.value.allVideos.firstOrNull { it.mediaKey == uri || it.uri.toString() == uri }?.let { return it }
        if (displayName.isNotBlank()) {
            val cachedMatches = uiState.value.allVideos.filter { it.displayName.equals(displayName, ignoreCase = true) }
            if (sizeBytes > 0L) {
                val exact = cachedMatches.filter { it.sizeBytes == sizeBytes }
                if (exact.size == 1) return exact.first()
            }
            if (cachedMatches.size == 1) return cachedMatches.first()
        }
        return runCatching { mediaStoreRepository.findMatchingVideo(uri, displayName, sizeBytes) }.getOrNull()
    }

    fun cancelVaultTransfer() { stealthVaultManager.cancelActiveTransfer() }

    suspend fun getLatestResumableVideo(): com.pranavplayer.app.core.database.VideoPlaybackStateEntity? =
        runCatching { playbackStateDao.getLatestPlayed() }.getOrNull()

    fun refresh() {
        isRefreshingFlow.value = true
        refreshTrigger.value = System.currentTimeMillis()
    }

    fun setSearchQuery(q: String) { searchQueryFlow.value = q }
    fun commitSearchQuery(q: String) {
        val t = q.trim()
        if (t.length >= 2) viewModelScope.launch { searchHistoryDao.upsert(RecentSearchEntity(t, System.currentTimeMillis())) }
    }
    fun removeRecentSearch(q: String) { viewModelScope.launch { searchHistoryDao.delete(q) } }

    fun toggleFolderViewMode() = viewModelScope.launch {
        prefsRepo.setFolderViewMode(if (uiState.value.preferences.folderViewMode == FolderViewMode.FLAT) FolderViewMode.TREE else FolderViewMode.FLAT)
    }

    fun cycleVideoLayoutMode() = viewModelScope.launch {
        val modes = VideoLayoutMode.entries
        prefsRepo.setVideoLayoutMode(modes[(modes.indexOf(uiState.value.preferences.videoLayoutMode) + 1) % modes.size])
    }

    fun updateVideoSort(spec: SortSpec, folderPathOverride: String? = null, useFolderOverride: Boolean = false) = viewModelScope.launch {
        if (folderPathOverride != null && useFolderOverride) prefsRepo.setFolderSortOverride(folderPathOverride, spec)
        else {
            if (folderPathOverride != null) prefsRepo.setFolderSortOverride(folderPathOverride, null)
            prefsRepo.setGlobalVideoSort(spec)
        }
    }

    fun updateFolderSort(field: FolderSortField, dir: SortDirection) = viewModelScope.launch { prefsRepo.setFolderSort(field, dir) }
    fun updateFilter(filter: VideoFilter) = viewModelScope.launch { prefsRepo.setActiveFilter(filter) }

    fun hideFolder(folder: FolderItem) = viewModelScope.launch {
        hiddenFolderDao.hide(HiddenFolderEntity(folder.path, folder.name, mediaType = "VIDEO"))
        _events.emit(LibraryEvent.Snackbar("Hidden \"${folder.name}\". Manage in Settings."))
    }

    fun hideFolderToVault(folder: FolderItem) {
        val folderVideos = uiState.value.allVideos.filter { it.folderPath == folder.path }
        hideVideosToVault(folderVideos)
    }

    fun dismissContinueWatching(video: VideoItem) = viewModelScope.launch {
        ensureStateRow(video)
        playbackStateDao.dismissContinueWatching(video.mediaKey)
    }

    fun toggleWatched(video: VideoItem) = viewModelScope.launch {
        ensureStateRow(video)
        val nowWatched = !video.isWatched
        playbackStateDao.setWatched(video.mediaKey, nowWatched)
        if (nowWatched) {
            watchLogDao.upsert(
                WatchLogEntity(
                    mediaKey = video.mediaKey,
                    uri = video.uri.toString(),
                    cleanTitle = video.cleanTitle,
                    displayTitle = video.cinemaTitle,
                    showName = video.showName,
                    season = video.season,
                    episode = video.episode,
                    year = video.year,
                    isSeries = video.showName != null || video.season != null || video.episode != null,
                    durationMs = video.durationMs,
                    positionMs = video.durationMs,
                    completionPercent = 100,
                    isCompleted = true,
                    watchedAt = System.currentTimeMillis(),
                )
            )
        }
    }

    fun toggleFavorite(video: VideoItem) = viewModelScope.launch {
        ensureStateRow(video)
        playbackStateDao.setFavorite(video.mediaKey, !video.isFavorite)
        _events.emit(LibraryEvent.Snackbar(if (!video.isFavorite) "Added to Favorites" else "Removed from Favorites"))
    }

    fun removeWatchLogEntry(mediaKey: String) = viewModelScope.launch { watchLogDao.deleteByKey(mediaKey) }
    fun clearWatchLog() = viewModelScope.launch { watchLogDao.clearAll() }

    fun toggleSelection(mediaKey: String) {
        val cur = selectedKeysFlow.value
        selectedKeysFlow.value = if (mediaKey in cur) cur - mediaKey else cur + mediaKey
    }
    fun selectAll(videos: List<VideoItem>) { selectedKeysFlow.value = videos.map { it.mediaKey }.toSet() }
    fun clearSelection() { selectedKeysFlow.value = emptySet() }
    fun selectedVideos(): List<VideoItem> = uiState.value.allVideos.filter { it.mediaKey in selectedKeysFlow.value }

    fun markSelectedWatched(watched: Boolean) = viewModelScope.launch {
        val items = selectedVideos()
        items.forEach { ensureStateRow(it); playbackStateDao.setWatched(it.mediaKey, watched) }
        clearSelection()
        _events.emit(LibraryEvent.Snackbar("Updated ${items.size} video(s)"))
    }

    fun shareVideos(videos: List<VideoItem>) = viewModelScope.launch {
        if (videos.isNotEmpty()) {
            _events.emit(LibraryEvent.ShareVideos(videos.map { it.uri }))
            clearSelection()
        }
    }

    fun addVideosToPlaylist(playlistId: Long, videos: List<VideoItem>) = viewModelScope.launch {
        if (videos.isEmpty()) return@launch
        var order = playlistDao.maxSortOrder(playlistId) + 1
        videos.forEach { v ->
            playlistDao.insertItem(PlaylistItemEntity(playlistId = playlistId, mediaKey = v.mediaKey, uri = v.uri.toString(), displayName = v.cinemaTitle, durationMs = v.durationMs, sortOrder = order++))
        }
        playlistDao.touchPlaylist(playlistId)
        clearSelection()
        _events.emit(LibraryEvent.Snackbar("Added ${videos.size} video(s) to playlist"))
    }

    fun createPlaylistAndAdd(name: String, videos: List<VideoItem>) = viewModelScope.launch {
        val id = playlistDao.insertPlaylist(PlaylistEntity(name = name, mediaType = "VIDEO"))
        addVideosToPlaylist(id, videos)
    }

    fun renameVideo(video: VideoItem, newName: String) = viewModelScope.launch {
        when (val res = mediaStoreRepository.requestRename(video.uri, video.displayName, newName)) {
            is ScopedStorageActionResult.Success -> { refresh(); _events.emit(LibraryEvent.Snackbar("Video renamed")) }
            is ScopedStorageActionResult.NeedsUserPermission -> {
                val finalName = MediaStoreRepository.ensurePreservedExtension(video.displayName, newName)
                _events.emit(LibraryEvent.LaunchIntentSender(res.intentSender, video.uri, finalName))
            }
            is ScopedStorageActionResult.Error -> _events.emit(LibraryEvent.Snackbar(res.message))
        }
    }

    fun onRenamePermissionGranted(uri: Uri, newName: String) = viewModelScope.launch {
        when (val res = mediaStoreRepository.executeConfirmedRename(uri, newName)) {
            is ScopedStorageActionResult.Success -> { refresh(); _events.emit(LibraryEvent.Snackbar("Video renamed")) }
            is ScopedStorageActionResult.Error -> _events.emit(LibraryEvent.Snackbar(res.message))
            else -> Unit
        }
    }

    /** Phase 3: Saves a user-edited display title without touching the filename on disk (pass null/blank to reset). */
    fun updateCustomTitle(video: VideoItem, newTitle: String?) = viewModelScope.launch(Dispatchers.IO) {
        ensureStateRow(video)
        val cleaned = newTitle?.trim()?.takeIf { it.isNotBlank() }
        playbackStateDao.updateCustomTitle(video.mediaKey, cleaned)
        _events.emit(LibraryEvent.Snackbar(if (cleaned != null) "Title updated to \"$cleaned\"" else "Title reset to auto-cleaned name"))
    }

    /** Phase 3: Permanently pairs an external subtitle file with a movie (remembered across restarts). */
    fun attachSubtitleToVideo(video: VideoItem, subtitleUri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                subtitleUri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        ensureStateRow(video)
        playbackStateDao.updateExternalSubtitleUri(video.mediaKey, subtitleUri.toString())
        val subName = subtitleUri.lastPathSegment?.substringAfterLast('/') ?: "subtitle"
        _events.emit(LibraryEvent.Snackbar("Attached \"$subName\" to ${video.effectiveTitle(true)}"))
    }

    fun clearAttachedSubtitle(video: VideoItem) = viewModelScope.launch(Dispatchers.IO) {
        playbackStateDao.clearExternalSubtitleUri(video.mediaKey)
        _events.emit(LibraryEvent.Snackbar("Removed attached subtitle"))
    }

    /** Phase 3: Moves a downloaded movie into the public Movies/ folder. */
    fun moveVideoToMovies(video: VideoItem) = viewModelScope.launch {
        if (video.isInMovies) {
            _events.emit(LibraryEvent.Snackbar("Already in Movies folder"))
            return@launch
        }
        when (val res = mediaStoreRepository.requestMoveToMovies(video.uri)) {
            is ScopedStorageActionResult.Success -> {
                playbackStateDao.updateFolderPath(video.mediaKey, "Movies")
                refresh()
                _events.emit(LibraryEvent.Snackbar("Moved to Movies"))
            }
            is ScopedStorageActionResult.NeedsUserPermission -> {
                _events.emit(
                    LibraryEvent.LaunchIntentSender(
                        intentSender = res.intentSender,
                        pendingMoveToMoviesUri = video.uri,
                        pendingMoveToMoviesKey = video.mediaKey,
                    )
                )
            }
            is ScopedStorageActionResult.Error -> _events.emit(LibraryEvent.Snackbar(res.message))
        }
    }

    fun moveVideoToMoviesByKey(uriStr: String, mediaKey: String) = viewModelScope.launch {
        val uri = Uri.parse(uriStr)
        when (val res = mediaStoreRepository.requestMoveToMovies(uri)) {
            is ScopedStorageActionResult.Success -> {
                if (mediaKey.isNotBlank()) playbackStateDao.updateFolderPath(mediaKey, "Movies")
                refresh()
                _events.emit(LibraryEvent.Snackbar("Moved to Movies"))
            }
            is ScopedStorageActionResult.NeedsUserPermission -> {
                _events.emit(
                    LibraryEvent.LaunchIntentSender(
                        intentSender = res.intentSender,
                        pendingMoveToMoviesUri = uri,
                        pendingMoveToMoviesKey = mediaKey,
                    )
                )
            }
            is ScopedStorageActionResult.Error -> _events.emit(LibraryEvent.Snackbar(res.message))
        }
    }

    fun onMoveToMoviesPermissionGranted(uri: Uri, mediaKey: String) = viewModelScope.launch {
        when (val res = mediaStoreRepository.executeConfirmedMoveToMovies(uri)) {
            is ScopedStorageActionResult.Success -> {
                if (mediaKey.isNotBlank()) playbackStateDao.updateFolderPath(mediaKey, "Movies")
                refresh()
                _events.emit(LibraryEvent.Snackbar("Moved to Movies"))
            }
            is ScopedStorageActionResult.Error -> _events.emit(LibraryEvent.Snackbar(res.message))
            else -> Unit
        }
    }

    fun deleteVideoByKey(uriStr: String, mediaKey: String) = viewModelScope.launch {
        val live = uiState.value.allVideos.firstOrNull { it.mediaKey == mediaKey }
        if (live != null) {
            deleteVideos(listOf(live))
            return@launch
        }
        val uri = Uri.parse(uriStr)
        when (val res = mediaStoreRepository.requestDelete(listOf(uri))) {
            is ScopedStorageActionResult.Success -> {
                if (mediaKey.isNotBlank()) purgeVideoReferences(mediaKey)
                refresh()
                _events.emit(LibraryEvent.Snackbar("Deleted video"))
            }
            is ScopedStorageActionResult.NeedsUserPermission -> {
                _events.emit(LibraryEvent.LaunchIntentSender(res.intentSender))
            }
            is ScopedStorageActionResult.Error -> _events.emit(LibraryEvent.Snackbar(res.message))
        }
    }

    /** Phase 3: Offline Storage Cleaner duplicate scan using Rust 64-bit head/tail hasher. */
    fun scanDuplicatesForCleaner() = viewModelScope.launch(Dispatchers.IO) {
        if (_isScanningDuplicates.value) return@launch
        _isScanningDuplicates.value = true
        try {
            val videos = uiState.value.allVideos.ifEmpty { mediaStoreRepository.queryAllVideos() }
            val bySize = videos.filter { it.sizeBytes >= 65_536L }.groupBy { it.sizeBytes }.filterValues { it.size >= 2 }
            val byHash = linkedMapOf<String, MutableList<VideoItem>>()
            for ((_, candidates) in bySize) {
                for (v in candidates) {
                    val hash = runCatching {
                        appContext.contentResolver.openFileDescriptor(v.uri, "r")?.use { pfd ->
                            FileInputStream(pfd.fileDescriptor).use { fis ->
                                RustMediaUtils.hashFileInputStream(fis)
                            }
                        }
                    }.getOrNull() ?: continue
                    byHash.getOrPut(hash) { mutableListOf() }.add(v)
                }
            }
            val groups = byHash.filterValues { it.size >= 2 }.map { (h, list) ->
                CleanerDuplicateGroup(
                    hash = h,
                    sizeBytes = list.first().sizeBytes,
                    videos = list.sortedByDescending { it.dateAddedSec },
                )
            }.sortedByDescending { it.reclaimableBytes }
            _duplicateGroups.value = groups
        } finally {
            _isScanningDuplicates.value = false
        }
    }

    fun deleteVideos(videos: List<VideoItem>) = viewModelScope.launch {
        if (videos.isEmpty()) return@launch
        when (val res = mediaStoreRepository.requestDelete(videos.map { it.uri })) {
            is ScopedStorageActionResult.Success -> {
                videos.forEach { playbackStateDao.deleteByKey(it.mediaKey) }
                clearSelection()
                refresh()
                _events.emit(LibraryEvent.Snackbar("Deleted ${videos.size} video(s)"))
            }
            is ScopedStorageActionResult.NeedsUserPermission -> {
                clearSelection()
                _events.emit(LibraryEvent.LaunchIntentSender(res.intentSender))
            }
            is ScopedStorageActionResult.Error -> _events.emit(LibraryEvent.Snackbar(res.message))
        }
    }

    private val pendingVaultMoves = mutableListOf<Pair<VideoItem, VaultItemEntity>>()

    private fun hasFullVideoAccess(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(appContext, perm) == PackageManager.PERMISSION_GRANTED
    }

    private suspend fun purgeVideoReferences(mediaKey: String) {
        playbackStateDao.deleteByKey(mediaKey)
        watchLogDao.deleteByKey(mediaKey)
        bookmarkDao.deleteByMediaKey(mediaKey)
        playlistDao.deleteByMediaKey(mediaKey)
    }

    fun hideVideosToVault(videos: List<VideoItem>) = viewModelScope.launch(Dispatchers.IO) {
        if (videos.isEmpty()) return@launch
        val totalBytes = videos.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        if (!stealthVaultManager.hasEnoughFreeSpaceFor(totalBytes)) {
            val needed = com.pranavplayer.app.core.media.FormatUtils.formatFileSize(
                totalBytes + com.pranavplayer.app.core.media.VaultSpaceChecker.SAFETY_HEADROOM_BYTES
            )
            val avail = com.pranavplayer.app.core.media.FormatUtils.formatFileSize(stealthVaultManager.availableVaultSpaceBytes())
            _events.emit(LibraryEvent.Snackbar("Not enough free space to move to Vault (need $needed, available $avail)"))
            return@launch
        }
        stealthVaultManager.beginTransferBatch(videos.size, totalBytes, videos.first().displayName)
        val staged = mutableListOf<Pair<VideoItem, VaultItemEntity>>()
        var copiedBefore = 0L
        var errorMessage: String? = null
        try {
            videos.forEachIndexed { idx, v ->
                if (stealthVaultManager.isTransferCancelled()) return@forEachIndexed
                val res = stealthVaultManager.hideVideo(v, batchBaseBytes = copiedBefore, completedItemsBefore = idx)
                res.onSuccess { entity ->
                    staged.add(v to entity)
                    copiedBefore += v.sizeBytes.coerceAtLeast(0L)
                }.onFailure { err ->
                    errorMessage = err.message
                }
            }
        } finally {
            val cancelled = stealthVaultManager.isTransferCancelled()
            stealthVaultManager.endTransferBatch()
            if (cancelled) {
                staged.forEach { (_, entity) -> stealthVaultManager.deletePermanently(entity) }
                _events.emit(LibraryEvent.Snackbar("Move to Vault cancelled — original files kept"))
                return@launch
            }
        }
        if (staged.isEmpty()) {
            _events.emit(LibraryEvent.Snackbar(errorMessage ?: "Could not move selected video(s) to Vault"))
            return@launch
        }
        clearSelection()
        when (val del = mediaStoreRepository.requestDelete(staged.map { it.first.uri })) {
            is ScopedStorageActionResult.NeedsUserPermission -> {
                synchronized(pendingVaultMoves) {
                    pendingVaultMoves.clear()
                    pendingVaultMoves.addAll(staged)
                }
                _events.emit(LibraryEvent.Snackbar("Confirm removing public copy to finish moving to Vault."))
                _events.emit(LibraryEvent.LaunchIntentSender(del.intentSender))
            }
            is ScopedStorageActionResult.Success -> {
                staged.forEach { (v, _) -> purgeVideoReferences(v.mediaKey) }
                refresh()
                _events.emit(LibraryEvent.Snackbar("Moved ${staged.size} video(s) to Stealth Vault"))
            }
            is ScopedStorageActionResult.Error -> {
                staged.forEach { (_, entity) -> stealthVaultManager.deletePermanently(entity) }
                _events.emit(LibraryEvent.Snackbar("Move to Vault cancelled (${del.message})"))
            }
        }
    }

    fun onPendingVaultDeleteResult(approved: Boolean) = viewModelScope.launch(Dispatchers.IO) {
        val staged = synchronized(pendingVaultMoves) {
            val copy = pendingVaultMoves.toList()
            pendingVaultMoves.clear()
            copy
        }
        if (staged.isEmpty()) return@launch
        if (approved) {
            staged.forEach { (v, _) -> purgeVideoReferences(v.mediaKey) }
            refresh()
            _events.emit(LibraryEvent.Snackbar("Moved ${staged.size} video(s) to Stealth Vault"))
        } else {
            // User refused delete prompt: remove Vault copy and preserve existing public video & history!
            staged.forEach { (_, entity) -> stealthVaultManager.deletePermanently(entity) }
            _events.emit(LibraryEvent.Snackbar("Move to Vault cancelled — original files kept"))
        }
    }

    fun loadMediaInfo(video: VideoItem) = viewModelScope.launch {
        _mediaInfoState.value = MediaInfoDialogState(isLoading = true, info = null)
        _mediaInfoState.value = MediaInfoDialogState(isLoading = false, info = mediaInfoExtractor.extract(video))
    }

    fun clearMediaInfo() { _mediaInfoState.value = MediaInfoDialogState() }

    fun setCustomThumbnailFromGallery(targetKey: String, targetType: String, imageUri: Uri) = viewModelScope.launch {
        val res = thumbnailManager.saveCustomThumbnailFromGallery(targetKey, targetType, imageUri)
        _events.emit(LibraryEvent.Snackbar(if (res.isSuccess) "Custom thumbnail updated" else "Failed to save thumbnail"))
    }

    fun resetCustomThumbnail(targetKey: String) = viewModelScope.launch {
        thumbnailManager.resetCustomThumbnail(targetKey)
        _events.emit(LibraryEvent.Snackbar("Reset to auto thumbnail"))
    }

    fun setOnboardingCompleted(done: Boolean) = viewModelScope.launch {
        prefsRepo.setOnboardingCompleted(done)
    }

    private suspend fun ensureStateRow(video: VideoItem) {
        if (playbackStateDao.getByKey(video.mediaKey) == null) {
            playbackStateDao.upsert(
                VideoPlaybackStateEntity(
                    mediaKey = video.mediaKey,
                    uri = video.uri.toString(),
                    displayName = video.displayName,
                    cleanTitle = video.cleanTitle,
                    showName = video.showName,
                    season = video.season,
                    episode = video.episode,
                    year = video.year,
                    folderPath = video.folderPath,
                    volumeName = video.volumeName,
                    durationMs = video.durationMs,
                    positionMs = video.positionMs,
                    lastPlayedAt = video.lastPlayedAt,
                    isWatched = video.isWatched,
                    isFavorite = video.isFavorite,
                    width = video.width,
                    height = video.height,
                    sizeBytes = video.sizeBytes,
                )
            )
        }
    }
}
