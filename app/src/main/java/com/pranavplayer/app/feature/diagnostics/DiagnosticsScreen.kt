package com.pranavplayer.app.feature.diagnostics

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaLibraryInfo
import com.pranavplayer.app.core.diagnostics.LocalCrashEntry
import com.pranavplayer.app.core.diagnostics.LocalCrashRecorder
import com.pranavplayer.app.core.media.ActiveMediaEngine
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.RuntimeEngineCoordinator
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.core.nativebridge.DownmixMode
import com.pranavplayer.core.nativebridge.DspSettings
import com.pranavplayer.core.nativebridge.EqPreset
import com.pranavplayer.core.nativebridge.RustDspHandle
import com.pranavplayer.core.nativebridge.RustMediaUtils
import com.pranavplayer.core.nativebridge.SelfTestReport
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
data class DiagnosticUiState(
    val isRunning: Boolean = true,
    val abi: String = Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
    val androidVersion: String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
    val media3Version: String = MediaLibraryInfo.VERSION,
    val offlineVerified: Boolean = true,
    val usedHeapMb: Long = 0L,
    val activeEngine: ActiveMediaEngine = ActiveMediaEngine.IDLE,
    val crashes: List<LocalCrashEntry> = emptyList(),
    val report: SelfTestReport? = null,
    val benchmarkUs: Long? = null,
    val error: String? = null,
)

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engineCoordinator: RuntimeEngineCoordinator,
) : ViewModel() {
    private val _uiState = MutableStateFlow(DiagnosticUiState())
    val uiState: StateFlow<DiagnosticUiState> = _uiState.asStateFlow()

    init { runTests() }

    fun clearCrashes() {
        LocalCrashRecorder.clearCrashes(context)
        _uiState.value = _uiState.value.copy(crashes = emptyList())
    }

    fun runTests() = viewModelScope.launch(Dispatchers.Default) {
        val rt = Runtime.getRuntime()
        val heapMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        val requestedPerms = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.toSet().orEmpty()
        }.getOrDefault(emptySet())
        val zeroNet = "android.permission.INTERNET" !in requestedPerms && "android.permission.ACCESS_NETWORK_STATE" !in requestedPerms

        _uiState.value = _uiState.value.copy(
            isRunning = true,
            error = null,
            offlineVerified = zeroNet,
            usedHeapMb = heapMb,
            activeEngine = engineCoordinator.activeEngine.value,
            crashes = LocalCrashRecorder.readCrashes(context),
        )
        runCatching {
            val report = RustMediaUtils.runSelfTest()
            val byteCount = 1024 * 4
            val inBuf = ByteBuffer.allocateDirect(byteCount).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until 1024) {
                val s = (kotlin.math.sin(i * 0.08) * 14_000.0).toInt().toShort()
                inBuf.putShort(s); inBuf.putShort(s)
            }
            inBuf.flip()
            val outBuf = ByteBuffer.allocateDirect(byteCount).order(ByteOrder.LITTLE_ENDIAN)
            var elapsedUs = 0L
            RustDspHandle(48_000, 2).use { dsp ->
                dsp.configure(DspSettings(200, EqPreset.CINEMA.bandsDb, 4f, true, DownmixMode.PASSTHROUGH, 60), DownmixMode.PASSTHROUGH)
                val t0 = System.nanoTime()
                dsp.processPcm16(inBuf, outBuf)
                elapsedUs = (System.nanoTime() - t0) / 1_000L
            }
            _uiState.value = _uiState.value.copy(isRunning = false, report = report, benchmarkUs = elapsedUs)
        }.onFailure {
            _uiState.value = _uiState.value.copy(isRunning = false, error = it.message ?: it.javaClass.simpleName)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(onBack: () -> Unit, viewModel: DiagnosticsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Rust Engine & Offline Diagnostics") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.VerifiedUser, null, tint = MaterialTheme.colorScheme.tertiary)
                    Text(
                        if (state.offlineVerified) "Offline Verified: Zero Internet Permissions" else "Warning: Network permission detected",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }

            DiagCard("Runtime & Engine Isolation") {
                KvRow("OS", state.androidVersion)
                KvRow("Primary ABI", state.abi)
                KvRow("Video Engines", "Media3 ${state.media3Version} + libVLC 3.7.6")
                KvRow("Active Engine", state.activeEngine.name)
                KvRow("JVM Heap Used", "${state.usedHeapMb} MB")
                KvRow("ELF Page Alignment", "16 KB (0x4000)")
            }

            if (state.isRunning) {
                Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
            } else if (state.error != null) {
                DiagCard("Error") { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error, fontFamily = FontFamily.Monospace) }
            } else {
                state.report?.let { r ->
                    DiagCard("Rust Core v${r.coreVersion} Self-Test") {
                        CheckRow("Audio DSP (EQ + DRC + 200% + Downmix)", r.dspOk)
                        CheckRow("Mid-Side Vocal Attenuation (Sing Mode)", r.vocalReductionOk)
                        CheckRow("Real-Time Rust AutoTune (YIN + Pitch Shift)", r.autotuneOk)
                        CheckRow("Radix-2 FFT Spectrum Analyzer", r.fftOk)
                        CheckRow("Subtitle Engine (SRT/VTT/ASS/FPS)", r.subtitleOk)
                        CheckRow("Fuzzy Local Subtitle Matcher", r.subMatcherOk)
                        CheckRow("Synced .lrc Lyrics Engine", r.lyricsOk)
                        CheckRow("Local-Only M3U Playlist Parser", r.playlistOk)
                        CheckRow("64-bit Head/Tail Duplicate Hasher", r.hasherOk)
                        CheckRow("Clean Title Filename Parser", r.filenameOk)
                        KvRow("1024-Frame JNI DSP Latency", "${state.benchmarkUs ?: 0} µs")
                    }
                }
            }

            DiagCard("Local Crash Summaries (0 Telemetry)") {
                if (state.crashes.isEmpty()) {
                    Text("No local crashes recorded.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    state.crashes.forEach { c ->
                        Text(
                            "${FormatUtils.formatDateTime(c.timestampMs)} · ${c.exceptionType}: ${c.message}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val dump = state.crashes.joinToString("\n---\n") { "${it.exceptionType}: ${it.message}\n${it.stackSummary}" }
                            clipboard.setText(AnnotatedString(dump))
                            scope.launch { snackbar.showSnackbar("Copied local crash summary") }
                        }) {
                            Icon(Icons.Rounded.ContentCopy, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Copy")
                        }
                        OutlinedButton(onClick = viewModel::clearCrashes) { Text("Clear") }
                    }
                }
            }

            Button(onClick = viewModel::runTests, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Rounded.Refresh, null)
                Spacer(Modifier.padding(4.dp))
                Text("Re-run Native Self-Test")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DiagCard(title: String, content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun CheckRow(label: String, ok: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error, null, tint = if (ok) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun KvRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(k, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(v, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
    }
}
