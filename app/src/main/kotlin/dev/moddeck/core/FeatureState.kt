package dev.moddeck.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.edit
import dev.moddeck.FeatureRegistry

/** Which features the user has switched on, kept in sync with their manifest components. */
object FeatureState {
    private fun prefs(context: Context) =
        context.getSharedPreferences("features", Context.MODE_PRIVATE)

    fun isEnabled(context: Context, feature: Feature): Boolean =
        feature.isSupported() && prefs(context).getBoolean(feature.id, true)

    fun setEnabled(context: Context, feature: Feature, enabled: Boolean) {
        prefs(context).edit { putBoolean(feature.id, enabled) }
        applyComponents(context, feature)
    }

    /** Called on every app start so unsupported or disabled features stay hidden. */
    fun syncAll(context: Context) {
        FeatureRegistry.all.forEach { applyComponents(context, it) }
    }

    private fun applyComponents(context: Context, feature: Feature) {
        val target = if (isEnabled(context, feature)) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        val pm = context.packageManager
        feature.components.forEach { cls ->
            val component = ComponentName(context, cls)
            if (pm.getComponentEnabledSetting(component) != target) {
                pm.setComponentEnabledSetting(component, target, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
