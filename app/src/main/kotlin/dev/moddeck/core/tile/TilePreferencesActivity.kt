package dev.moddeck.core.tile

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import dev.moddeck.FeatureRegistry
import dev.moddeck.core.pause.AccessibilityTileService
import dev.moddeck.ui.MainActivity

/**
 * Opened by the system when a Moddeck tile is long-pressed. Sends the user to the
 * system screen the tile's feature relates to (Accessibility settings for the pause tile),
 * or to the app if it has none.
 */
class TilePreferencesActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tile = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_COMPONENT_NAME)
        }
        val target = if (tile?.className == AccessibilityTileService::class.java.name) {
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        } else {
            tile?.let { FeatureRegistry.forComponent(it.className) }?.systemSettingsIntent(this)
        }
        val opened = target != null && runCatching { startActivity(target) }.isSuccess
        if (!opened) startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
