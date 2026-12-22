package com.dremarc.zafiro.system

import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.dremarc.zafiro.i18n.tr

/** Mosaico de Ajustes rápidos: un toque abre el panel de voz de Zafiro. No se puede probar con tests unitarios. */
class ZafiroTileService : TileService() {

    override fun onTileAdded() {
        super.onTileAdded()
        QuickAccess.setTileAdded(this, true)
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        QuickAccess.setTileAdded(this, false)
    }

    override fun onStartListening() {
        super.onStartListening()
        QuickAccess.setTileAdded(this, true)
        val tile = qsTile ?: return
        tile.state = Tile.STATE_INACTIVE
        tile.label = tr("Hablar con Zafiro")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = tr("Toca para hablar")
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        when (QuickAccess.tileLaunch(isLocked, isSecure)) {
            QuickAccess.TileLaunch.UNLOCK_THEN_OPEN -> unlockAndRun { openPanel() }
            QuickAccess.TileLaunch.OPEN -> openPanel()
        }
    }

    private fun openPanel() {
        val intent = AssistantEntry.openVoiceIntent(this)
        if (Build.VERSION.SDK_INT >= 34) {
            val pending = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
