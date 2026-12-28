package com.pranavplayer.app.feature.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.pranavplayer.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pranavplayer.app.core.database.HiddenFolderDao
import com.pranavplayer.app.core.database.HiddenFolderEntity
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.core.media.ExternalDocEntry
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.SafFolderScanner
import com.pranavplayer.app.core.media.StorageDriveInfo
import com.pranavplayer.app.core.media.StorageVolumeBrowser
import com.pranavplayer.app.core.ui.components.EmptyStateView
import com.pranavplayer.app.core.ui.components.MetadataPill
import com.pranavplayer.app.core.ui.motion.pressCardScale
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.PranavSpace
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@Immutable
data class StorageBrowserUiState(
    val drives: List<StorageDriveInfo> = emptyList(),
    val grantedFolderUris: List<String> = emptyList(),
    val hiddenFolders: List<HiddenFolderEntity> = emptyList(),
    val status: String? = null,
)

@HiltViewModel
class ExternalStorageBrowserViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefsRepo: UserPreferencesRepository,
    private val hiddenFolderDao: HiddenFolderDao,
) : ViewModel() {

    private val drivesFlow = MutableStateFlow(StorageVolumeBrowser.listStorageDrives(context))
    private val statusFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<StorageBrowserUiState> = combine(
        drivesFlow,
        prefsRepo.preferencesFlow,
        hiddenFolderDao.observeAll(),
        statusFlow,
    ) { drives, prefs, hidden, status ->
        StorageBrowserUiState(drives, prefs.externalStorageFolderUris, hidden, status)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), StorageBrowserUiState())

    fun refreshDrives() {
        drivesFlow.value = StorageVolumeBrowser.listStorageDrives(context)
    }

    fun addExternalFolder(treeUri: Uri) = viewModelScope.launch {
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        prefsRepo.addExternalStorageFolderUri(treeUri.toString())
        statusFlow.value = "Added folder: ${SafFolderScanner.friendlyFolderLabel(context, treeUri.toString())}"
    }

    fun removeExternalFolder(uriStr: String) = viewModelScope.launch {
        prefsRepo.removeExternalStorageFolderUri(uriStr)
        statusFlow.value = "Removed mounted folder"
    }

    fun unhideFolder(folderPath: String) = viewModelScope.launch {
        hiddenFolderDao.unhide(folderPath)
        statusFlow.value = "Folder restored to library"
    }

    fun consumeStatus() { statusFlow.value = null }

    suspend fun loadEntries(uri: Uri, isTreeRoot: Boolean): List<ExternalDocEntry> = withContext(Dispatchers.IO) {
        StorageVolumeBrowser.listTreeChildren(context, uri, isTreeRoot)
    }
}

/**
 * Phase 5 (Item 1): SD Card & USB OTG Folder Browser + Hidden Folders Manager.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExternalStorageBrowserScreen(
    onBack: () -> Unit,
    onPlayVideoUri: (uri: String, title: String) -> Unit,
    onPlayAudioUri: (uri: String, title: String) -> Unit,
    viewModel: ExternalStorageBrowserViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = SD & USB Drives, 1 = Hidden Folders

    // Navigation stack of (label, uri, isTreeRoot) when browsing inside a granted SD/USB folder
    val browseStack = remember { mutableStateListOf<Triple<String, Uri, Boolean>>() }
    var activeEntries by remember { mutableStateOf<List<ExternalDocEntry>>(emptyList()) }

    val activeDir = browseStack.lastOrNull()
    LaunchedEffect(activeDir) {
        activeEntries = if (activeDir != null) {
            viewModel.loadEntries(activeDir.second, activeDir.third)
        } else emptyList()
    }

    LaunchedEffect(state.status) {
        state.status?.let { snackbar.showSnackbar(it); viewModel.consumeStatus() }
    }

    BackHandler(enabled = browseStack.isNotEmpty()) {
        browseStack.removeAt(browseStack.lastIndex)
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            viewModel.addExternalFolder(uri)
            val label = SafFolderScanner.friendlyFolderLabel(context, uri.toString())
            browseStack.clear()
            browseStack.add(Triple(label, uri, true))
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(activeDir?.first ?: stringResource(R.string.feature_sd_usb_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (activeDir != null) {
                            Text("Tap a video or audio file to play offline", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (browseStack.isNotEmpty()) browseStack.removeAt(browseStack.lastIndex)
                        else onBack()
                    }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                actions = {
                    if (activeTab == 0 && activeDir == null) {
                        TextButton(onClick = { folderPicker.launch(null) }) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Mount Folder")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (activeDir == null) {
                PrimaryTabRow(
                    selectedTabIndex = activeTab,
                    containerColor = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Tab(selected = activeTab == 0, onClick = { activeTab = 0; viewModel.refreshDrives() }, text = { Text("SD & USB Drives") })
                    Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Hidden (${state.hiddenFolders.size})") })
                }
            }

            when {
                activeDir != null -> {
                    if (activeEntries.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Rounded.Folder,
                            title = "No Playable Media Here",
                            subtitle = "This folder has no supported video or audio files.",
                            actionLabel = "Go Up",
                            onAction = { if (browseStack.isNotEmpty()) browseStack.removeAt(browseStack.lastIndex) },
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(activeEntries, key = { it.uri.toString() }) { entry ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressCardScale()
                                        .clip(PranavShapes.Card)
                                        .clickable {
                                            when {
                                                entry.isDirectory -> browseStack.add(Triple(entry.name, entry.uri, false))
                                                entry.isVideo -> onPlayVideoUri(entry.uri.toString(), entry.name)
                                                entry.isAudio -> onPlayAudioUri(entry.uri.toString(), entry.name)
                                            }
                                        },
                                    shape = PranavShapes.Card,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                                ) {
                                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = when {
                                                entry.isDirectory -> Icons.Rounded.Folder
                                                entry.isVideo -> Icons.Rounded.VideoLibrary
                                                else -> Icons.Rounded.MusicNote
                                            },
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp),
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(entry.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                if (entry.isDirectory) "Folder" else FormatUtils.formatFileSize(entry.sizeBytes),
                                                style = TabularLabelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                activeTab == 0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item(key = "drives_hdr") {
                            Text("Detected Storage Volumes", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        items(state.drives, key = { it.id }) { drive ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pressCardScale()
                                    .clip(PranavShapes.Card)
                                    .clickable { folderPicker.launch(null) },
                                shape = PranavShapes.Card,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                            ) {
                                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = when {
                                            drive.isPrimary -> Icons.Rounded.Storage
                                            drive.label.contains("USB", true) -> Icons.Rounded.Usb
                                            else -> Icons.Rounded.SdStorage
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(26.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(drive.label, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${if (drive.isRemovable) "Removable" else "Internal"} · ${drive.state}",
                                            style = TabularLabelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    MetadataPill(
                                        text = if (drive.isRemovable) "SD / USB" else "LOCAL",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }

                        item(key = "granted_hdr") {
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Mounted SD / USB Folders", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Button(onClick = { folderPicker.launch(null) }, shape = PranavShapes.Card, modifier = Modifier.heightIn(min = 40.dp)) {
                                    Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Browse Drive")
                                }
                            }
                        }

                        if (state.grantedFolderUris.isEmpty()) {
                            item(key = "no_mounted") {
                                Text(
                                    "Tap \"Browse Drive\" to select a folder on an SD card or USB OTG drive. Access stays offline via Android Storage Access Framework.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            items(state.grantedFolderUris, key = { it }) { uriStr ->
                                val label = remember(uriStr) { SafFolderScanner.friendlyFolderLabel(context, uriStr) }
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressCardScale()
                                        .clip(PranavShapes.Card)
                                        .clickable { browseStack.add(Triple(label, Uri.parse(uriStr), true)) },
                                    shape = PranavShapes.Card,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                                ) {
                                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("Tap to browse videos & audio", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(onClick = { viewModel.removeExternalFolder(uriStr) }, modifier = Modifier.size(PranavSpace.MinTouchTarget)) {
                                            Icon(Icons.Rounded.DeleteOutline, "Remove folder")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    if (state.hiddenFolders.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Rounded.FolderOff,
                            title = "No Hidden Folders",
                            subtitle = "Hide any video or music folder from its 3-dot menu to keep it out of your library.",
                            actionLabel = "Back",
                            onAction = onBack,
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(state.hiddenFolders, key = { it.folderPath }) { folder ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = PranavShapes.Card,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                                ) {
                                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.FolderOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("${folder.displayName} (${folder.mediaType})", style = MaterialTheme.typography.titleMedium)
                                            Text(folder.folderPath, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                        TextButton(onClick = { viewModel.unhideFolder(folder.folderPath) }) {
                                            Icon(Icons.Rounded.Visibility, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Unhide")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
