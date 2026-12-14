package dev.moddeck.core.pause

import android.content.Intent
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import dev.moddeck.core.tile.TileState
import dev.moddeck.core.tile.openAndCollapse

/**
 * "Accessibility permission": active while Moddeck's accessibility services are on; a tap
 * pauses or resumes them all ([AccessibilityPause]). Belongs to no tool, so it's always there.
 */
class AccessibilityTileService : TileService() {
    private val handler = Handler(Looper.getMainLooper())
    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = refresh()
    }
    private var listening = false

    override fun onTileAdded() {
        super.onTileAdded()
        TileState.setAdded(this, javaClass, true)
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        // See ToggleTileService: Samsung delivers stale removals to tiles that are still there.
        if (!listening) TileState.setAdded(this, javaClass, false)
    }

    override fun onStartListening() {
        listening = true
        TileState.setAdded(this, javaClass, true)
        super.onStartListening()
        contentResolver.registerContentObserver(AccessibilityPause.settingUri, false, observer)
        refresh()
    }

    override fun onStopListening() {
        listening = false
        contentResolver.unregisterContentObserver(observer)
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        when {
            // Turning them on lets Moddeck read the screen again, so it waits for an unlock.
            AccessibilityPause.isPaused(this) -> if (isLocked) unlockAndRun { turnOn() } else turnOn()
            AccessibilityPause.running(this).isNotEmpty() -> turnOff()
            else -> Toast.makeText(this, "No Moddeck services are set up", Toast.LENGTH_SHORT).show()
        }
    }

    private fun turnOff() {
        if (!AccessibilityPause.pause(this)) {
            Toast.makeText(this, "Couldn't turn them off. Use Accessibility settings.", Toast.LENGTH_SHORT).show()
        }
        refresh()
    }

    private fun turnOn() {
        if (!AccessibilityPause.resume(this)) {
            Toast.makeText(this, "Turn Moddeck's services back on here", Toast.LENGTH_LONG).show()
            openAndCollapse(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val running = AccessibilityPause.running(this)
        val paused = AccessibilityPause.isPaused(this)
        tile.state = when {
            running.isNotEmpty() -> Tile.STATE_ACTIVE
            paused -> Tile.STATE_INACTIVE
            else -> Tile.STATE_UNAVAILABLE
        }
        tile.subtitle = when {
            running.isNotEmpty() -> "On"
            paused -> "Off"
            else -> "Not set up"
        }
        tile.updateTile()
    }
}
