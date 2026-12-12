package dev.toolkit.core.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import dev.toolkit.core.Feature
import dev.toolkit.ui.MainActivity

/**
 * Base class for on/off Quick Settings tiles.
 *
 * Subclasses say how to read and change the state; this class keeps the tile in sync
 * while the shade is open, asks for an unlock first when needed, and sends the user to
 * the app when the feature's setup isn't finished.
 */
abstract class ToggleTileService : TileService() {
    protected abstract val feature: Feature

    protected abstract fun isOn(): Boolean

    /** Changes the state. Returns null on success, or a short message to show the user. */
    protected abstract fun setOn(on: Boolean): String?

    /** What a tap does: flips the state, unless the tile does something else (like the next DNS server). */
    protected open fun onTap(): String? = setOn(!isOn())

    /** Content URIs whose changes should refresh the tile (e.g. Settings.Global keys). */
    protected open val watchedUris: List<Uri> = emptyList()

    /** Second line of the tile. Defaults to On / Off. */
    protected open fun subtitle(on: Boolean): CharSequence? = null

    /** Ask for the device to be unlocked before toggling from the lock screen. */
    protected open val requiresUnlock: Boolean = true

    private val handler = Handler(Looper.getMainLooper())
    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = refresh()
    }
    private val delayedRefresh = Runnable { refresh() }

    override fun onTileAdded() {
        super.onTileAdded()
        TileState.setAdded(this, javaClass, true)
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        // Samsung queues a removal when the app is updated and delivers it while the tile, still
        // in Quick Settings, is listening. A tile that's listening hasn't really been removed.
        if (!listening) TileState.setAdded(this, javaClass, false)
    }

    private var listening = false

    override fun onStartListening() {
        // A tile that's listening is in Quick Settings, even if it was added before Moddeck tracked it.
        listening = true
        TileState.setAdded(this, javaClass, true)
        super.onStartListening()
        watchedUris.forEach { contentResolver.registerContentObserver(it, false, observer) }
        refresh()
    }

    override fun onStopListening() {
        listening = false
        contentResolver.unregisterContentObserver(observer)
        handler.removeCallbacks(delayedRefresh)
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val missing = feature.missingRequirements(this)
        if (missing.isNotEmpty()) {
            Toast.makeText(this, "Finish setup in Moddeck first", Toast.LENGTH_SHORT).show()
            openActivity(Intent(this, MainActivity::class.java))
            return
        }
        if (requiresUnlock && isLocked) unlockAndRun { toggle() } else toggle()
    }

    private fun toggle() {
        onTap()?.let { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() }
        refresh()
        // Some system state (like the ADB port) settles a moment after the switch.
        handler.removeCallbacks(delayedRefresh)
        handler.postDelayed(delayedRefresh, 1_500)
    }

    protected fun refresh() {
        val tile = qsTile ?: return
        val on = isOn()
        val ready = feature.missingRequirements(this).isEmpty()
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = when {
            !ready -> "Tap to set up"
            else -> subtitle(on) ?: if (on) "On" else "Off"
        }
        tile.updateTile()
    }

    // The Intent overload is the only option before Android 14; it is behind a version check.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    protected fun openActivity(intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
