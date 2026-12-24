package com.pranavplayer.app.feature.widget

import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.pranavplayer.app.core.media.PranavPlaybackService

/**
 * HyperOS / Android Control Center Quick Settings Tile:
 * 1-tap toggle for offline Music Play/Pause without opening the app.
 */
class PranavQuickSettingsTile : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        runCatching {
            startService(
                Intent(this, PranavPlaybackService::class.java)
                    .setAction(PranavPlaybackService.ACTION_TOGGLE_PLAY_PAUSE)
            )
        }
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
