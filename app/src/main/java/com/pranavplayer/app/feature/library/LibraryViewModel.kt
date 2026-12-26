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
import android.os.Environment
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
import com.pranavplayer.app.core.media.DetailedMediaInfo
import com.pranavplayer.app.core.media.DirectoryTreeNode
import com.pranavplayer.app.core.media.FolderItem
import com.pranavplayer.app.core.media.MediaInfoExtractor
import com.pranavplayer.app.core.media.MediaStoreRepository
import com.pranavplayer.app.core.media.ScopedStorageActionResult
import com.pranavplayer.app.core.media.StealthVaultManager
import com.pranavplayer.app.core.media.ActiveMediaEngine
import com.pranavplayer.app.core.media.RuntimeEngineCoordinator
import com.pranavplayer.app.core.media.ThumbnailManager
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

sealed interface LibraryEvent {
    data class Snackbar(val message: String) : LibraryEvent
    data class LaunchIntentSender(val intentSender: IntentSender, val pendingRenameUri: Uri? = null, val pendingRenameName: String? = null) : LibraryEvent
    data class ShareVideos(val uris: List<Uri>) : LibraryEvent
}

@Immutable
data class MediaInfoDialogState(
    val isLoading: Boolean = false,
    val info: DetailedMediaInfo? = null,
)

@Immutable
data class LibraryUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val hasPermission: Boolean = false,
    val preferences: UserPreferences = UserPreferences(),
    val continueWatching: List<VideoItem> = emptyList(),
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

    fun orderedSiblingsFor(mediaKey: String): List<VideoItem> {
        val current = allVideos.firstOrNull { it.mediaKey == mediaKey } ?: return emptyList()
        if (current.isSeriesEpisode) {
            val grp = seriesByName(current.showName ?: current.cleanTitle)
            if (grp != null) return grp.episodes
        }
        return videosInFolder(current.folderPath)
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
    private val engineCoordinator: RuntimeEngineCoordinator,
) : ViewModel() {

    private val hasPermissionFlow = MutableStateFlow(false)
    private val refreshTrigger = MutableStateFlow(0L)
    private val isRefreshingFlow = MutableStateFlow(false)
    private val searchQueryFlow = MutableStateFlow("")
    private val selectedKeysFlow = MutableStateFlow<Set<String>>(emptySet())

    private val _mediaInfoState = MutableStateFlow(MediaInfoDialogState())
    val mediaInfoState: StateFlow<MediaInfoDialogState> = _mediaInfoState.asStateFlow()

    private val _events = MutableSharedFlow<LibraryEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<LibraryEvent> = _events.asSharedFlow()

    private val rawVideosFlow: StateFlow<List<VideoItem>?> = combine(
        hasPermissionFlow,
        refreshTrigger,
        engineCoordinator.activeEngine,
    ) { g, _, engine -> g to (engine == ActiveMediaEngine.MUSIC) }
        .flatMapLatest { (granted, pausedForMusic) ->
            when {
                !granted -> flowOf(null)
                pausedForMusic && lastLoadedVideos != null -> flowOf(lastLoadedVideos) // Pause only after initial load
                else -> mediaStoreRepository.observeVideoChanges().debounce(150L).mapLatest {
                    val list = mediaStoreRepository.queryAllVideos()
                    lastLoadedVideos = list
                    if (list.isNotEmpty() && hasFullVideoAccess()) {
                        runCatching {
                            val presentKeys = list.map { it.mediaKey }.toHashSet()
                            val storedKeys = playbackStateDao.getAllMediaStoreKeys()
                            // Never prune entries belonging to an unmounted SD/USB volume; batch deletes in chunks of 900
                            val allStored = playbackStateDao.getAllOnce().associateBy { it.mediaKey }
                            val missing = storedKeys.filter { key ->
                                if (key in presentKeys) return@filter false
                                val fp = allStored[key]?.folderPath.orEmpty()
                                !fp.startsWith("SD(")
                            }
                            missing.chunked(900).forEach { batch ->
                                playbackStateDao.deleteByKeys(batch)
                            }
                        }
                    }
                    isRefreshingFlow.value = false
                    list
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(15_000L), null)

    @Volatile
    private var lastLoadedVideos: List<VideoItem>? = null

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
            ) else v.copy(customThumbnailPath = customThumb)
        }.filterNot { it.folderPath in hiddenSet }
        QuadCore(rawVideos == null, visible, prefs, customThumbs)
    }

    private data class QuadCore(
        val loading: Boolean,
        val visible: List<VideoItem>,
        val prefs: UserPreferences,
        val customThumbs: Map<String, String>,
    )

    val uiState: StateFlow<LibraryUiState> = combine(
        mergedCore,
        watchLogDao.observeAll(),
        playlistDao.observePlaylistsByType("VIDEO"),
        combine(searchQueryFlow, searchHistoryDao.observeRecent()) { q, r -> q to r },
        combine(hasPermissionFlow, isRefreshingFlow, selectedKeysFlow) { p, r, s -> Triple(p, r, s) },
    ) { core, watchLog, playlists, searchPair, flags ->
        val (loadingRaw, visible, prefs, customThumbs) = core
        val (query, recent) = searchPair
        val (hasPerm, isRefreshing, selectedKeys) = flags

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

        LibraryUiState(
            isLoading = hasPerm && loadingRaw,
            isRefreshing = isRefreshing,
            hasPermission = hasPerm,
            preferences = prefs,
            continueWatching = continueWatching,
            lastPlayedVideo = lastPlayed,
            folders = folders,
            directoryTree = LibrarySorter.buildDirectoryTree(visible),
            allVideos = visible,
            filteredVideos = LibrarySorter.applyFilterAndSort(visible, prefs.activeFilter, prefs.videoSort, query),
            webSeries = LibrarySorter.groupWebSeries(visible),
            standaloneMovies = visible.filterNot { it.isSeriesEpisode },
            watchLog = watchLog,
            playlists = playlists,
            searchQuery = query,
            recentSearches = recent.map { it.query },
            selectedMediaKeys = selectedKeys.intersect(visible.map { it.mediaKey }.toSet()),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(15_000L), LibraryUiState())

    fun onPermissionChanged(granted: Boolean) {
        if (hasPermissionFlow.value != granted) {
            hasPermissionFlow.value = granted
            if (granted) refresh()
        }
    }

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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) return true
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
        val staged = mutableListOf<Pair<VideoItem, VaultItemEntity>>()
        videos.forEach { v ->
            stealthVaultManager.hideVideo(v).getOrNull()?.let { entity ->
                staged.add(v to entity)
            }
        }
        if (staged.isEmpty()) {
            _events.emit(LibraryEvent.Snackbar("Could not move selected video(s) to Vault"))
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
