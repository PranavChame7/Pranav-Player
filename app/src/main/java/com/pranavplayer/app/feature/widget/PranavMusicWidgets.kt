package com.pranavplayer.app.feature.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.pranavplayer.app.MainActivity
import com.pranavplayer.app.core.media.PranavPlaybackService

data class WidgetPlaybackSnapshot(
    val title: String = "Pranav Player",
    val artist: String = "100% Offline Music",
    val isPlaying: Boolean = false,
)

object WidgetStateStore {
    private const val PREFS = "pranav_widget_state"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_PLAYING = "is_playing"

    fun read(context: Context): WidgetPlaybackSnapshot {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return WidgetPlaybackSnapshot(
            title = sp.getString(KEY_TITLE, "Pranav Player") ?: "Pranav Player",
            artist = sp.getString(KEY_ARTIST, "100% Offline Music") ?: "100% Offline Music",
            isPlaying = sp.getBoolean(KEY_PLAYING, false),
        )
    }

    suspend fun update(context: Context, title: String, artist: String, isPlaying: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TITLE, title)
            .putString(KEY_ARTIST, artist)
            .putBoolean(KEY_PLAYING, isPlaying)
            .apply()
        runCatching { CompactMusicWidget().updateAll(context) }
        runCatching { DeckMusicWidget().updateAll(context) }
    }

    /**
     * Android 12–16 safe playback command dispatch using Media3 SessionToken + MediaController.
     * Avoids `BackgroundServiceStartNotAllowedException` when tapped from Home Screen Widgets
     * or Quick Settings Tile while the app is closed.
     */
    fun dispatchPlaybackCommand(context: Context, command: String) {
        val appCtx = context.applicationContext
        val token = SessionToken(appCtx, ComponentName(appCtx, PranavPlaybackService::class.java))
        val future = MediaController.Builder(appCtx, token).buildAsync()
        future.addListener({
            runCatching {
                val ctrl = future.get()
                when (command) {
                    PranavPlaybackService.ACTION_TOGGLE_PLAY_PAUSE -> {
                        if (ctrl.isPlaying) {
                            ctrl.pause()
                        } else if (ctrl.mediaItemCount > 0) {
                            ctrl.play()
                        } else {
                            // Phase 3.4: Restore last saved music queue directly in service when empty!
                            ctrl.sendCustomCommand(SessionCommand(PranavPlaybackService.COMMAND_RESTORE_AND_PLAY, Bundle.EMPTY), Bundle.EMPTY)
                        }
                    }
                    PranavPlaybackService.ACTION_NEXT_TRACK -> if (ctrl.hasNextMediaItem()) ctrl.seekToNextMediaItem()
                    PranavPlaybackService.ACTION_PREV_TRACK -> if (ctrl.hasPreviousMediaItem()) ctrl.seekToPreviousMediaItem()
                }
            }
            runCatching { MediaController.releaseFuture(future) }
        }, ContextCompat.getMainExecutor(appCtx))
    }
}

class TogglePlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetStateStore.dispatchPlaybackCommand(context, PranavPlaybackService.ACTION_TOGGLE_PLAY_PAUSE)
    }
}

class NextTrackAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetStateStore.dispatchPlaybackCommand(context, PranavPlaybackService.ACTION_NEXT_TRACK)
    }
}

class PrevTrackAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetStateStore.dispatchPlaybackCommand(context, PranavPlaybackService.ACTION_PREV_TRACK)
    }
}

class CompactMusicWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetStateStore.read(context)
        provideContent { CompactWidgetContent(snap) }
    }
}

class DeckMusicWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetStateStore.read(context)
        provideContent { DeckWidgetContent(snap) }
    }
}

@Composable
private fun CompactWidgetContent(snap: WidgetPlaybackSnapshot) {
    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(Color(0xFF0E121B)))
            .cornerRadius(20.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = snap.title,
                maxLines = 1,
                style = TextStyle(color = ColorProvider(Color(0xFFF8FAFC)), fontSize = 14.sp, fontWeight = FontWeight.Bold),
            )
            Text(
                text = snap.artist,
                maxLines = 1,
                style = TextStyle(color = ColorProvider(Color(0xFF94A3B8)), fontSize = 12.sp),
            )
        }
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = if (snap.isPlaying) "Pause" else "Play",
            modifier = GlanceModifier
                .background(ColorProvider(Color(0xFFFF7A00)))
                .cornerRadius(12.dp)
                .clickable(actionRunCallback<TogglePlayPauseAction>())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            style = TextStyle(color = ColorProvider(Color(0xFF120800)), fontSize = 12.sp, fontWeight = FontWeight.Bold),
        )
    }
}

@Composable
private fun DeckWidgetContent(snap: WidgetPlaybackSnapshot) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(Color(0xFF0E121B)))
            .cornerRadius(22.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "PRANAV PLAYER · OFFLINE",
            style = TextStyle(color = ColorProvider(Color(0xFFFF7A00)), fontSize = 10.sp, fontWeight = FontWeight.Bold),
        )
        Spacer(GlanceModifier.height(4.dp))
        Text(
            text = snap.title,
            maxLines = 1,
            style = TextStyle(color = ColorProvider(Color(0xFFF8FAFC)), fontSize = 16.sp, fontWeight = FontWeight.Bold),
        )
        Text(
            text = snap.artist,
            maxLines = 1,
            style = TextStyle(color = ColorProvider(Color(0xFF94A3B8)), fontSize = 12.sp),
        )
        Spacer(GlanceModifier.height(10.dp))
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Prev",
                modifier = GlanceModifier
                    .background(ColorProvider(Color(0xFF1E293B)))
                    .cornerRadius(12.dp)
                    .clickable(actionRunCallback<PrevTrackAction>())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                style = TextStyle(color = ColorProvider(Color(0xFFF8FAFC)), fontSize = 12.sp),
            )
            Spacer(GlanceModifier.width(8.dp))
            Text(
                text = if (snap.isPlaying) "Pause" else "Play",
                modifier = GlanceModifier
                    .background(ColorProvider(Color(0xFFFF7A00)))
                    .cornerRadius(12.dp)
                    .clickable(actionRunCallback<TogglePlayPauseAction>())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                style = TextStyle(color = ColorProvider(Color(0xFF120800)), fontSize = 12.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(GlanceModifier.width(8.dp))
            Text(
                text = "Next",
                modifier = GlanceModifier
                    .background(ColorProvider(Color(0xFF1E293B)))
                    .cornerRadius(12.dp)
                    .clickable(actionRunCallback<NextTrackAction>())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                style = TextStyle(color = ColorProvider(Color(0xFFF8FAFC)), fontSize = 12.sp),
            )
        }
    }
}

class CompactMusicWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CompactMusicWidget()
}

class DeckMusicWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DeckMusicWidget()
}
