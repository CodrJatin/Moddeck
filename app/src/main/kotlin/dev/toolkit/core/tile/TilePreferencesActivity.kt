package dev.toolkit.core.tile

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import dev.toolkit.FeatureRegistry
import dev.toolkit.ui.MainActivity

/**
 * Opened by the system when a Toolkit tile is long-pressed. Sends the user to the
 * system screen the tile's feature relates to, or to the app if it has none.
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
        val feature = tile?.let { FeatureRegistry.forComponent(it.className) }
        val target = feature?.systemSettingsIntent(this)
        val opened = target != null && runCatching { startActivity(target) }.isSuccess
        if (!opened) startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
