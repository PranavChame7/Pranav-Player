package com.pranavplayer.app.feature.vault

import android.app.Activity
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import com.pranavplayer.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pranavplayer.app.core.database.VaultItemEntity
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.StealthVaultManager
import com.pranavplayer.app.core.ui.components.EmptyStateView
import com.pranavplayer.app.core.ui.components.PranavGlowButton
import com.pranavplayer.app.core.ui.motion.PranavHaptics
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class VaultUiState(
    val items: List<VaultItemEntity> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
)

@HiltViewModel
class StealthVaultViewModel @Inject constructor(
    private val vaultManager: StealthVaultManager,
    private val prefsRepo: UserPreferencesRepository,
) : ViewModel() {

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val uiState: StateFlow<VaultUiState> = combine(
        vaultManager.observeAll(),
        prefsRepo.preferencesFlow,
    ) { items, prefs -> VaultUiState(items, prefs) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), VaultUiState())

    suspend fun savePin(pin: String) {
        prefsRepo.setVaultPin(pin)
        _messages.emit("Vault PIN saved")
    }

    suspend fun verifyAndUpgradePin(pin: String): Boolean = prefsRepo.verifyAndUpgradeVaultPin(pin, uiState.value.preferences)
    fun uriFor(item: VaultItemEntity): Uri = vaultManager.uriForVaultItem(item)

    fun migrateLegacyFilesIfNeeded() = viewModelScope.launch {
        val migrated = runCatching { vaultManager.migrateLegacyVaultFiles() }.getOrDefault(0)
        if (migrated > 0) {
            _messages.emit("Encrypted $migrated existing Vault file(s) with Keystore protection")
        }
    }

    fun exportItem(item: VaultItemEntity, destUri: Uri) = viewModelScope.launch {
        val res = vaultManager.exportVaultItem(item, destUri)
        _messages.emit(
            res.fold(
                onSuccess = { "Exported \"${item.originalDisplayName}\"" },
                onFailure = { "Export failed: ${it.message}" },
            )
        )
    }

    fun exportAllToFolder(treeUri: Uri) = viewModelScope.launch {
        val res = vaultManager.exportAllToFolder(treeUri)
        _messages.emit(
            res.fold(
                onSuccess = { count -> "Exported $count Vault file(s) safely" },
                onFailure = { "Export all failed: ${it.message}" },
            )
        )
    }

    fun unhideItem(item: VaultItemEntity) = viewModelScope.launch {
        val r = vaultManager.unhideAndRestore(item)
        _messages.emit(if (r.isSuccess) "Restored \"${item.originalDisplayName}\"" else "Restore failed: ${r.exceptionOrNull()?.message}")
    }

    fun unhideFolderGroup(group: String) = viewModelScope.launch {
        val count = vaultManager.unhideFolderGroup(group)
        _messages.emit("Restored $count item(s) from \"$group\"")
    }

    fun deleteItem(item: VaultItemEntity) = viewModelScope.launch {
        vaultManager.deletePermanently(item)
        _messages.emit("Permanently deleted from Vault")
    }
}

private enum class VaultTab(val label: String) { VIDEOS("Videos"), FOLDERS("Folders"), MUSIC("Music") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StealthVaultScreen(
    onBack: () -> Unit,
    onPlayVaultVideo: (uri: Uri, title: String) -> Unit,
    onPlayVaultAudio: (uri: Uri, title: String) -> Unit,
    viewModel: StealthVaultViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val fragmentActivity = context as? FragmentActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbar = remember { SnackbarHostState() }

    var isUnlocked by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(VaultTab.VIDEOS) }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var isPinWorking by remember { mutableStateOf(false) }
    var pendingExportItem by remember { mutableStateOf<VaultItemEntity?>(null) }
    val hostView = LocalView.current
    val scope = rememberCoroutineScope()

    val exportSingleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { destUri ->
        val item = pendingExportItem
        pendingExportItem = null
        if (destUri != null && item != null) {
            viewModel.exportItem(item, destUri)
        }
    }
    val exportAllLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) {
            viewModel.exportAllToFolder(treeUri)
        }
    }

    // Hardening: FLAG_SECURE blocks screenshots & blanks Recent Apps; auto-lock on background/screen off
    DisposableEffect(activity, lifecycleOwner) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                isUnlocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbar.showSnackbar(it) }
    }

    LaunchedEffect(isUnlocked) {
        if (isUnlocked) {
            viewModel.migrateLegacyFilesIfNeeded()
        }
    }

    val bioReady = remember(context) {
        BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun triggerBiometric() {
        val host = fragmentActivity ?: return
        val prompt = BiometricPrompt(
            host,
            ContextCompat.getMainExecutor(host),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { isUnlocked = true; err = null }
                override fun onAuthenticationError(code: Int, errStr: CharSequence) { err = errStr.toString() }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Hidden Vault")
                .setSubtitle("Use your fingerprint or Vault PIN")
                .setNegativeButtonText("Use PIN")
                .build()
        )
    }

    LaunchedEffect(state.preferences.hasVaultPin, state.preferences.vaultBiometricEnabled) {
        if (state.preferences.hasVaultPin && state.preferences.vaultBiometricEnabled && bioReady && !isUnlocked) {
            triggerBiometric()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.vault_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = {
                    if (isUnlocked && state.items.isNotEmpty()) {
                        TextButton(onClick = { exportAllLauncher.launch(null) }) {
                            Icon(Icons.Rounded.FileDownload, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Export All")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        when {
            !state.preferences.hasVaultPin -> {
                Column(Modifier.fillMaxSize().padding(padding).padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("Create Vault PIN", style = MaterialTheme.typography.titleLarge)
                    Text("Choose a 4–6 digit PIN (required alongside fingerprint unlock).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(pin, { if (it.length <= 6 && it.all(Char::isDigit)) pin = it }, label = { Text("Enter 4–6 digit PIN") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(confirmPin, { if (it.length <= 6 && it.all(Char::isDigit)) confirmPin = it }, label = { Text("Confirm PIN") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true, modifier = Modifier.fillMaxWidth())
                    err?.let { Spacer(Modifier.height(8.dp)); Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            if (isPinWorking) return@Button
                            when {
                                pin.length < 4 -> err = "PIN must be 4–6 digits."
                                pin != confirmPin -> err = "PINs do not match."
                                else -> {
                                    err = null
                                    isPinWorking = true
                                    scope.launch {
                                        try {
                                            viewModel.savePin(pin)
                                            isUnlocked = true
                                            pin = ""
                                            confirmPin = ""
                                        } finally {
                                            isPinWorking = false
                                        }
                                    }
                                }
                            }
                        },
                        enabled = !isPinWorking,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        if (isPinWorking) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Securing PIN…")
                        } else {
                            Text("Save PIN & Enter Vault")
                        }
                    }
                }
            }

            !isUnlocked -> {
                Column(Modifier.fillMaxSize().padding(padding).padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                        modifier = Modifier.size(80.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Vault Protected", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(pin, { if (it.length <= 6 && it.all(Char::isDigit)) pin = it }, label = { Text("Vault PIN") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true, modifier = Modifier.fillMaxWidth())
                    err?.let { Spacer(Modifier.height(8.dp)); Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    Spacer(Modifier.height(16.dp))
                    PranavGlowButton(
                        onClick = {
                            if (isPinWorking) return@PranavGlowButton
                            val remSec = ((state.preferences.vaultLockoutUntilMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                            if (remSec > 0L) {
                                PranavHaptics.reject(hostView)
                                err = "Too many attempts. Wait ${remSec}s."
                            } else {
                                isPinWorking = true
                                err = null
                                scope.launch {
                                    try {
                                        if (viewModel.verifyAndUpgradePin(pin)) {
                                            PranavHaptics.confirm(hostView)
                                            isUnlocked = true; pin = ""; err = null
                                        } else {
                                            PranavHaptics.reject(hostView)
                                            err = "Incorrect PIN."
                                        }
                                    } finally {
                                        isPinWorking = false
                                    }
                                }
                            }
                        },
                        enabled = !isPinWorking,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (isPinWorking) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Verifying…", fontWeight = FontWeight.SemiBold)
                        } else {
                            Text("Unlock with PIN", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (bioReady && state.preferences.vaultBiometricEnabled) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = ::triggerBiometric, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                            Icon(Icons.Rounded.Fingerprint, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Fingerprint Unlock")
                        }
                    }
                }
            }

            else -> {
                val videos = remember(state.items) { state.items.filter { it.mediaType == "VIDEO" } }
                val music = remember(state.items) { state.items.filter { it.mediaType == "AUDIO" } }
                val folderGroups = remember(state.items) { state.items.groupBy { it.vaultGroup } }

                Column(Modifier.fillMaxSize().padding(padding)) {
                    // Phase 2: Persistent Keystore encryption & uninstall data-loss warning + Export callout
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Encrypted On-Device Only (AES-256 + Keystore)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Text(
                                    stringResource(R.string.vault_uninstall_warning),
                                    style = TabularLabelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VaultTab.entries.forEach { t ->
                            FilterChip(selected = activeTab == t, onClick = { activeTab = t }, label = { Text(t.label) })
                        }
                    }

                    when (activeTab) {
                        VaultTab.VIDEOS -> {
                            if (videos.isEmpty()) EmptyStateView(Icons.Rounded.VideoLibrary, "No Hidden Videos", "Hide videos from any 3-dot menu or multi-select bar.")
                            else LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(videos, key = { it.id }) { item ->
                                    VaultItemRow(
                                        item = item,
                                        onPlay = { onPlayVaultVideo(viewModel.uriFor(item), item.originalDisplayName) },
                                        onExport = {
                                            pendingExportItem = item
                                            exportSingleLauncher.launch(item.originalDisplayName)
                                        },
                                        onUnhide = { viewModel.unhideItem(item) },
                                        onDelete = { viewModel.deleteItem(item) },
                                    )
                                }
                            }
                        }
                        VaultTab.FOLDERS -> {
                            if (folderGroups.isEmpty()) EmptyStateView(Icons.Rounded.Folder, "No Hidden Folders", "Move entire folders into the Vault from the Folders tab.")
                            else LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(folderGroups.entries.toList(), key = { it.key }) { (group, list) ->
                                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder)) {
                                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary)
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(group, style = MaterialTheme.typography.titleMedium)
                                                Text("${list.size} encrypted file(s)", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            OutlinedButton(onClick = { viewModel.unhideFolderGroup(group) }) { Text("Unhide All") }
                                        }
                                    }
                                }
                            }
                        }
                        VaultTab.MUSIC -> {
                            if (music.isEmpty()) EmptyStateView(Icons.Rounded.MusicNote, "No Hidden Audio", "Hide music tracks from the Music library menu.")
                            else LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(music, key = { it.id }) { item ->
                                    VaultItemRow(
                                        item = item,
                                        onPlay = { onPlayVaultAudio(viewModel.uriFor(item), item.originalDisplayName) },
                                        onExport = {
                                            pendingExportItem = item
                                            exportSingleLauncher.launch(item.originalDisplayName)
                                        },
                                        onUnhide = { viewModel.unhideItem(item) },
                                        onDelete = { viewModel.deleteItem(item) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultItemRow(
    item: VaultItemEntity,
    onPlay: () -> Unit,
    onExport: () -> Unit,
    onUnhide: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onPlay),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
    ) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                modifier = Modifier.size(width = 64.dp, height = 46.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (item.mediaType == "VIDEO") Icons.Rounded.VideoLibrary else Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Encrypted",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).size(12.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.originalDisplayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${FormatUtils.formatDuration(item.durationMs)} · ${FormatUtils.formatFileSize(item.sizeBytes)} · Encrypted", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onExport) { Icon(Icons.Rounded.FileDownload, "Export copy") }
            IconButton(onClick = onUnhide) { Icon(Icons.Rounded.LockOpen, "Unhide & Restore") }
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, "Delete permanently", tint = MaterialTheme.colorScheme.error) }
        }
    }
}
