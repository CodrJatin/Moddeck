package dev.toolkit.core.tile

import android.content.Context
import android.service.quicksettings.TileService
import androidx.core.content.edit

/**
 * Whether each of Moddeck's tiles is in Quick Settings. Android doesn't say, so the tile
 * services note when they're added or removed, and so do the app's own "Add tile" requests.
 */
object TileState {
    private fun prefs(context: Context) = context.getSharedPreferences("tiles", Context.MODE_PRIVATE)

    fun isAdded(context: Context, tile: Class<out TileService>): Boolean =
        prefs(context).getBoolean(tile.name, false)

    fun setAdded(context: Context, tile: Class<out TileService>, added: Boolean) =
        prefs(context).edit { putBoolean(tile.name, added) }
}
