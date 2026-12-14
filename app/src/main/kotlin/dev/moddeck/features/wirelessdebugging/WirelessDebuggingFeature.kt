package dev.moddeck.features.wirelessdebugging

import dev.moddeck.ui.theme.ToolHue
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import dev.moddeck.R
import dev.moddeck.core.Feature
import dev.moddeck.core.requirements.SecureSettingsPermission
import dev.moddeck.core.system.Network
import dev.moddeck.core.system.SecureSettings
import dev.moddeck.core.system.SystemProps

object WirelessDebuggingFeature : Feature() {
    private const val KEY = SecureSettings.ADB_WIFI_ENABLED

    override val id = "wireless_debugging"
    override val title = "Wireless debugging"
    override val description =
        "A Quick Settings tile that turns ADB over Wi-Fi on and off, " +
            "and shows the address to connect to."
    override val icon = R.drawable.ic_tile_wireless_debugging
    override val hue = ToolHue.Cyan
    override val minSdk = Build.VERSION_CODES.R
    override val requirements = listOf(SecureSettingsPermission)
    override val switchKey = "wireless_debugging"
    override val tiles = listOf(WirelessDebuggingTileService::class.java)

    val settingUri get() = SecureSettings.globalUri(KEY)

    fun isOn(context: Context): Boolean = SecureSettings.getGlobalInt(context, KEY) == 1

    fun setOn(context: Context, on: Boolean): String? {
        if (on) {
            if (Network.wifiIpv4(context) == null) return "Connect to Wi-Fi first"
            // Wireless debugging lives inside Developer options, so make sure they're visible.
            SecureSettings.putGlobalInt(context, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1)
        }
        return if (SecureSettings.putGlobalInt(context, KEY, if (on) 1 else 0)) {
            null
        } else {
            "Couldn't change wireless debugging"
        }
    }

    /** "ip:port" when the port is readable, otherwise just the IP. Null when not on Wi-Fi. */
    fun address(context: Context): String? {
        val ip = Network.wifiIpv4(context) ?: return null
        val port = SystemProps.get("service.adb.tls.port")?.toIntOrNull()?.takeIf { it > 0 }
        return if (port != null) "$ip:$port" else ip
    }

    override fun status(context: Context): String = when {
        isOn(context) -> address(context)?.let { "On · $it" } ?: "On"
        Network.wifiIpv4(context) == null -> "Off · not on Wi-Fi"
        else -> "Off"
    }

    override fun systemSettingsIntent(context: Context) =
        Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
}
