package com.pranavplayer.app.feature.widget

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.pranavplayer.app.core.media.PranavPlaybackService

/**
 * Android 12–16 / HyperOS Control Center Quick Settings Tile:
 * Dispatches Play/Pause safely via Media3 SessionToken (zero BackgroundServiceStartNotAllowedException).
 */
class PranavQuickSettingsTile : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        WidgetStateStore.dispatchPlaybackCommand(this, PranavPlaybackService.ACTION_TOGGLE_PLAY_PAUSE)
        refreshTile()
    }

    private fun refreshTile() {
        val snap = WidgetStateStore.read(this)
        qsTile?.apply {
            state = if (snap.isPlaying) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = if (snap.isPlaying) "Pause Music" else "Pranav Music"
            updateTile()
        }
    }
}
