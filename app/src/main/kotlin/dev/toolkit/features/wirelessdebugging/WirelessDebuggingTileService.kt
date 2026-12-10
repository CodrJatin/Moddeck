package dev.toolkit.features.wirelessdebugging

import dev.toolkit.core.tile.ToggleTileService

class WirelessDebuggingTileService : ToggleTileService() {
    override val feature = WirelessDebuggingFeature
    override val watchedUris get() = listOf(WirelessDebuggingFeature.settingUri)

    override fun isOn() = WirelessDebuggingFeature.isOn(this)
    override fun setOn(on: Boolean) = WirelessDebuggingFeature.setOn(this, on)

    override fun subtitle(on: Boolean): CharSequence =
        if (on) WirelessDebuggingFeature.address(this) ?: "On" else "Off"
}
