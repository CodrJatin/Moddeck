package dev.moddeck.features.developeroptions

import dev.moddeck.ui.theme.ToolHue
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import dev.moddeck.R
import dev.moddeck.core.Feature
import dev.moddeck.core.requirements.SecureSettingsPermission
import dev.moddeck.core.system.SecureSettings
import dev.moddeck.ui.SwitchRow

object DeveloperOptionsFeature : Feature() {
    private const val KEY = Settings.Global.DEVELOPMENT_SETTINGS_ENABLED
    private const val PREF_ALSO_DISABLE_ADB = "also_disable_adb"

    override val id = "developer_options"
    override val title = "Developer options"
    override val description =
        "A Quick Settings tile that shows or hides Developer options. " +
            "Useful for apps that won't run while it's on."
    override val icon = R.drawable.ic_tile_developer_options
    override val hue = ToolHue.Lime
    override val requirements = listOf(SecureSettingsPermission)
    override val switchKey = "developer_options"
    override val tiles = listOf(DeveloperOptionsTileService::class.java)
    override val hasSettings = true

    val settingUri get() = SecureSettings.globalUri(KEY)

    fun isOn(context: Context): Boolean = SecureSettings.getGlobalInt(context, KEY) == 1

    fun setOn(context: Context, on: Boolean): String? {
        if (!on && prefs(context).getBoolean(PREF_ALSO_DISABLE_ADB, false)) {
            SecureSettings.putGlobalInt(context, SecureSettings.ADB_WIFI_ENABLED, 0)
            SecureSettings.putGlobalInt(context, Settings.Global.ADB_ENABLED, 0)
        }
        return if (SecureSettings.putGlobalInt(context, KEY, if (on) 1 else 0)) {
            null
        } else {
            "Couldn't change Developer options"
        }
    }

    override fun status(context: Context) =
        if (isOn(context)) "Developer options are shown" else "Developer options are hidden"

    override fun systemSettingsIntent(context: Context) =
        Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)

    @Composable
    override fun SettingsContent(onChanged: () -> Unit) {
        val context = LocalContext.current
        var alsoDisableAdb by remember {
            mutableStateOf(prefs(context).getBoolean(PREF_ALSO_DISABLE_ADB, false))
        }
        SwitchRow(
            title = "Also turn off USB and wireless debugging",
            subtitle = "When hiding Developer options. Some apps check these as well.",
            checked = alsoDisableAdb,
            onCheckedChange = {
                alsoDisableAdb = it
                prefs(context).edit { putBoolean(PREF_ALSO_DISABLE_ADB, it) }
            },
        )
    }
}
