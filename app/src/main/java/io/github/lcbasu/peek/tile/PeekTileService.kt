package io.github.lcbasu.peek.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.lcbasu.peek.R
import io.github.lcbasu.peek.app.graph
import io.github.lcbasu.peek.ui.sheet.SheetActivity

/**
 * "Copied an address? Pull down Quick Settings and tap Peek." The tile opens the sheet, which reads
 * the clipboard once it has focus (Android only allows that to the focused app).
 */
class PeekTileService : TileService() {
    // Setup's "Quick Settings tile" row reads this, so it stays right after a restart or removal.
    override fun onTileAdded() {
        super.onTileAdded()
        graph.sessions.setTileAdded(true)
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        graph.sessions.setTileAdded(false)
    }

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            label = getString(R.string.tile_label)
            subtitle = getString(R.string.tile_subtitle)
            updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val intent =
            Intent(this, SheetActivity::class.java)
                .setAction(SheetActivity.ACTION_FROM_TILE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending =
                PendingIntent.getActivity(
                    this,
                    REQUEST_CODE,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private companion object {
        const val REQUEST_CODE = 1
    }
}
