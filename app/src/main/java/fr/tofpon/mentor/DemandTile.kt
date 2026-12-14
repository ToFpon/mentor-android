package fr.tofpon.mentor

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService

/** Only System UI can bind this service. The private panel may start a turn on a tile tap. */
class DemandTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = android.service.quicksettings.Tile.STATE_INACTIVE
            updateTile()
        }
    }

    @Suppress("DEPRECATION")
    override fun onClick() {
        super.onClick()
        val target = Intent(this, TilePanel::class.java).setAction(Intent.ACTION_ASSIST)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, target, PendingIntent.FLAG_IMMUTABLE))
        } else startActivityAndCollapse(target)
    }
}

class TilePanel : AssistantPanel()

internal val Command.lockSafe: Boolean
    get() = this is Command.Alarm || this is Command.Timer || this is Command.Torch
