package com.ace.focuslock

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class FocusTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        try {
            val s = Store.of(this)
            val now = System.currentTimeMillis()
            if (s.activeSession(now) == null) {
                s.startSession(25, "Quick")
                Eggs.fire(s, "tile_tap")
            }
        } catch (t: Throwable) {
            // a tile tap that fails starts nothing
        }
        refresh()
    }

    private fun refresh() {
        try {
            val tile = qsTile ?: return
            val s = Store.of(this)
            val now = System.currentTimeMillis()
            val ses = s.activeSession(now)
            if (ses != null) {
                tile.label = "Focus " + countdownLabel(ses.endsAt - now)
                tile.state = Tile.STATE_ACTIVE
            } else {
                tile.label = "Focus 25 min"
                tile.state = if (s.masterOn) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE
            }
            tile.updateTile()
        } catch (t: Throwable) {
            // no tile host here
        }
    }
}
