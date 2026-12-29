package com.huanchengfly.tieba.post.services

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import com.huanchengfly.tieba.post.utils.TiebaUtil

class OKSignTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onStopListening() {
        super.onStopListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        runCatching {
            TiebaUtil.startSign(this)
        }.onFailure { t ->
            Log.e(TAG, "Failed to start sign from tile", t)
        }
    }

    companion object {
        private const val TAG = "OKSignTileService"
    }
}
