package com.pranavplayer.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.core.media.PopupVideoService
import com.pranavplayer.app.core.media.PranavPlaybackService
import com.pranavplayer.app.core.ui.motion.LocalPranavMotionConfig
import com.pranavplayer.app.core.ui.motion.PranavMotion
import com.pranavplayer.app.core.ui.motion.PranavMotionConfig
import com.pranavplayer.app.core.ui.theme.PranavPlayerTheme
import com.pranavplayer.app.navigation.ExternalPlayRequest
import com.pranavplayer.app.navigation.PranavAppRoot
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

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
        handleIncomingIntent(intent)

        setContent {
            val prefs by preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(initialValue = UserPreferences())
            val systemReduced = remember { PranavMotion.isSystemAnimatorDisabled(this@MainActivity) }
            val thermalWarm = remember { PranavMotion.isDeviceThermallyWarm(this@MainActivity) }
            val motionConfig = remember(prefs.visualEffectsMode, prefs.gyroParallaxEnabled, systemReduced, thermalWarm) {
                PranavMotionConfig(
                    mode = prefs.visualEffectsMode,
                    gyroParallaxEnabled = prefs.gyroParallaxEnabled,
                    systemReducedMotion = systemReduced,
                    thermalThrottled = thermalWarm,
                )
            }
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

    private fun handleIncomingIntent(intent: Intent?) {
        when (intent?.action) {
            PopupVideoService.ACTION_RESUME_FROM_POPUP -> resumePopupRequest.value = intent.extras
            ACTION_SHORTCUT_TOGGLE_MUSIC -> {
                com.pranavplayer.app.feature.widget.WidgetStateStore.dispatchPlaybackCommand(this, PranavPlaybackService.ACTION_TOGGLE_PLAY_PAUSE)
            }
            ACTION_SHORTCUT_RESUME_VIDEO,
            ACTION_SHORTCUT_WATCH_LOG,
            ACTION_SHORTCUT_STUDIO -> shortcutAction.value = intent.action
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return
                if (uri.scheme != "content" && uri.scheme != "file") return
                if (uri.scheme == "content" && (intent.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) != 0) {
                    runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                }
                val title = intent.getStringExtra(Intent.EXTRA_TITLE)
                    ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                    ?: uri.toString()
                externalPlayRequest.value = ExternalPlayRequest(uri = uri.toString(), title = title, isAudio = intent.type?.startsWith("audio/") == true)
            }
        }
    }

    companion object {
        const val ACTION_SHORTCUT_RESUME_VIDEO = "com.pranavplayer.action.SHORTCUT_RESUME_VIDEO"
        const val ACTION_SHORTCUT_TOGGLE_MUSIC = "com.pranavplayer.action.SHORTCUT_TOGGLE_MUSIC"
        const val ACTION_SHORTCUT_WATCH_LOG = "com.pranavplayer.action.SHORTCUT_WATCH_LOG"
        const val ACTION_SHORTCUT_STUDIO = "com.pranavplayer.action.SHORTCUT_STUDIO"
    }
}
