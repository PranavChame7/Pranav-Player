package com.pranavplayer.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pranavplayer.app.core.datastore.ThemeMode
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.core.media.PopupVideoService
import com.pranavplayer.app.core.media.PranavPlaybackService
import com.pranavplayer.app.core.ui.motion.LocalPranavMotionConfig
import com.pranavplayer.app.core.ui.motion.rememberPranavMotionConfig
import com.pranavplayer.app.core.ui.theme.PranavPlayerTheme
import com.pranavplayer.app.navigation.ExternalPlayRequest
import com.pranavplayer.app.navigation.PranavAppRoot
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import javax.inject.Inject

/** Pure JVM-testable helper for external VIEW intents (Chrome downloads, file managers). */
object ExternalMediaIntentHelper {
    private val supportedVideoExts = setOf(
        "mp4", "mkv", "avi", "mov", "webm", "m4v", "ts", "m2ts", "flv", "wmv", "asf", "rmvb", "rm", "3gp", "vob", "mpg", "mpeg",
    )
    private val supportedAudioExts = setOf(
        "mp3", "flac", "wav", "m4a", "aac", "ogg", "opus", "alac", "wma",
    )

    fun isSupportedVideoName(fileName: String): Boolean =
        fileName.substringAfterLast('.', "").trim().lowercase() in supportedVideoExts

    fun isSupportedAudioName(fileName: String): Boolean =
        fileName.substringAfterLast('.', "").trim().lowercase() in supportedAudioExts

    fun classifyIncomingMedia(mimeType: String?, resolvedDisplayName: String): Boolean? {
        val normMime = mimeType?.trim()?.lowercase().orEmpty()
        return when {
            normMime.startsWith("audio/") -> true
            normMime.startsWith("video/") || normMime == "application/x-matroska" -> false
            normMime == "application/octet-stream" || normMime.isBlank() || normMime == "*/*" -> when {
                isSupportedVideoName(resolvedDisplayName) -> false
                isSupportedAudioName(resolvedDisplayName) -> true
                else -> null
            }
            else -> when {
                isSupportedVideoName(resolvedDisplayName) -> false
                isSupportedAudioName(resolvedDisplayName) -> true
                else -> null
            }
        }
    }

    fun shouldConsumeLaunchIntent(
        hasSavedState: Boolean,
        alreadyConsumed: Boolean,
        intentFlags: Int,
    ): Boolean {
        if (hasSavedState || alreadyConsumed) return false
        return (intentFlags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0
    }
}

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var preferencesRepository: UserPreferencesRepository

    private val externalPlayRequest = mutableStateOf<ExternalPlayRequest?>(null)
    private val resumePopupRequest = mutableStateOf<Bundle?>(null)
    private val shortcutAction = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        preferHighRefreshRateIfSupported()
        if (
            ExternalMediaIntentHelper.shouldConsumeLaunchIntent(
                hasSavedState = savedInstanceState != null,
                alreadyConsumed = intent?.getBooleanExtra(EXTRA_INTENT_CONSUMED, false) == true,
                intentFlags = intent?.flags ?: 0,
            )
        ) {
            handleIncomingIntent(intent)
        }

        setContent {
            val prefs by preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(initialValue = UserPreferences())
            val isLight = prefs.themeMode == ThemeMode.LIGHT
            LaunchedEffect(isLight) {
                if (isLight) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                    )
                }
            }

            val motionConfig = rememberPranavMotionConfig(
                context = this@MainActivity,
                mode = prefs.visualEffectsMode,
                experimentalFeaturesEnabled = prefs.experimentalFeaturesEnabled,
            )

            CompositionLocalProvider(LocalPranavMotionConfig provides motionConfig) {
                PranavPlayerTheme(
                    themeMode = prefs.themeMode,
                    useDynamicColor = prefs.dynamicColor,
                    accentPreset = prefs.accentPreset,
                ) {
                    PranavAppRoot(
                        externalPlayRequest = externalPlayRequest.value,
                        resumePopupRequest = resumePopupRequest.value,
                        shortcutAction = shortcutAction.value,
                        onExternalRequestConsumed = { externalPlayRequest.value = null },
                        onPopupResumeConsumed = { resumePopupRequest.value = null },
                        onShortcutConsumed = { shortcutAction.value = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun preferHighRefreshRateIfSupported() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        runCatching {
            val currentDisplay = display ?: return
            val currentMode = currentDisplay.mode
            val bestMode = currentDisplay.supportedModes
                .filter { it.physicalWidth == currentMode.physicalWidth && it.physicalHeight == currentMode.physicalHeight }
                .maxByOrNull { it.refreshRate }
            if (bestMode != null && bestMode.refreshRate > currentMode.refreshRate && bestMode.refreshRate <= 125f) {
                window.attributes = window.attributes.apply {
                    preferredDisplayModeId = bestMode.modeId
                }
            }
        }
    }

    private fun queryOpenableMetadata(uri: Uri): Pair<String?, Long> {
        if (uri.scheme == "file") {
            val f = uri.path?.let(::File)
            return (f?.name to (f?.takeIf { it.exists() }?.length() ?: 0L))
        }
        var name: String? = null
        var size = 0L
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = c.getString(nameIdx)?.takeIf { it.isNotBlank() }
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx).coerceAtLeast(0L)
                }
            }
        }
        return name to size
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            PopupVideoService.ACTION_RESUME_FROM_POPUP -> {
                intent.putExtra(EXTRA_INTENT_CONSUMED, true)
                resumePopupRequest.value = intent.extras
            }
            ACTION_SHORTCUT_TOGGLE_MUSIC -> {
                intent.putExtra(EXTRA_INTENT_CONSUMED, true)
                com.pranavplayer.app.feature.widget.WidgetStateStore.dispatchPlaybackCommand(this, PranavPlaybackService.ACTION_TOGGLE_PLAY_PAUSE)
            }
            ACTION_SHORTCUT_RESUME_VIDEO,
            ACTION_SHORTCUT_WATCH_LOG,
            ACTION_SHORTCUT_STUDIO -> {
                intent.putExtra(EXTRA_INTENT_CONSUMED, true)
                shortcutAction.value = intent.action
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return
                if (uri.scheme != "content" && uri.scheme != "file") return
                if (uri.scheme == "content" && (intent.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) != 0) {
                    runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                }
                val (openableName, openableSize) = queryOpenableMetadata(uri)
                val resolvedDisplayName = openableName
                    ?: intent.getStringExtra(Intent.EXTRA_TITLE)?.takeIf { it.isNotBlank() }
                    ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                    ?: "Video"
                val isAudio = ExternalMediaIntentHelper.classifyIncomingMedia(intent.type, resolvedDisplayName) ?: return
                intent.putExtra(EXTRA_INTENT_CONSUMED, true)
                externalPlayRequest.value = ExternalPlayRequest(
                    uri = uri.toString(),
                    title = resolvedDisplayName.substringBeforeLast('.').ifBlank { resolvedDisplayName },
                    displayName = resolvedDisplayName,
                    sizeBytes = openableSize,
                    isAudio = isAudio,
                    mimeType = intent.type.orEmpty(),
                )
            }
        }
    }

    companion object {
        private const val EXTRA_INTENT_CONSUMED = "com.pranavplayer.extra.INTENT_CONSUMED"
        const val ACTION_SHORTCUT_RESUME_VIDEO = "com.pranavplayer.action.SHORTCUT_RESUME_VIDEO"
        const val ACTION_SHORTCUT_TOGGLE_MUSIC = "com.pranavplayer.action.SHORTCUT_TOGGLE_MUSIC"
        const val ACTION_SHORTCUT_WATCH_LOG = "com.pranavplayer.action.SHORTCUT_WATCH_LOG"
        const val ACTION_SHORTCUT_STUDIO = "com.pranavplayer.action.SHORTCUT_STUDIO"
    }
}
